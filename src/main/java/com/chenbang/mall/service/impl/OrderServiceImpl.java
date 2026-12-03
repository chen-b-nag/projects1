package com.chenbang.mall.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chenbang.mall.cache.StockCacheService;
import com.chenbang.mall.common.exception.BizException;
import com.chenbang.mall.dto.OrderCreateDTO;
import com.chenbang.mall.dto.OrderItemDTO;
import com.chenbang.mall.entity.Goods;
import com.chenbang.mall.entity.GoodsSku;
import com.chenbang.mall.entity.Order;
import com.chenbang.mall.entity.OrderItem;
import com.chenbang.mall.entity.OrderStatusLog;
import com.chenbang.mall.enums.OrderStatus;
import com.chenbang.mall.mapper.GoodsMapper;
import com.chenbang.mall.mapper.GoodsSkuMapper;
import com.chenbang.mall.mapper.OrderItemMapper;
import com.chenbang.mall.mapper.OrderMapper;
import com.chenbang.mall.mapper.OrderStatusLogMapper;
import com.chenbang.mall.service.OrderService;
import com.chenbang.mall.vo.OrderItemVO;
import com.chenbang.mall.vo.OrderVO;
import com.chenbang.mall.vo.PageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private static final DateTimeFormatter ORDER_NO_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private static final int OPERATOR_USER = 0;
    private static final int OPERATOR_MERCHANT = 1;
    private static final int OPERATOR_SYSTEM = 2;

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final OrderStatusLogMapper statusLogMapper;
    private final GoodsMapper goodsMapper;
    private final GoodsSkuMapper goodsSkuMapper;
    private final StockCacheService stockCacheService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderVO create(OrderCreateDTO dto) {
        Order existing = orderMapper.selectOne(Wrappers.lambdaQuery(Order.class)
                .eq(Order::getUserId, dto.getUserId())
                .eq(Order::getClientToken, dto.getClientToken())
                .last("LIMIT 1"));
        if (existing != null) {
            return buildDetail(existing);
        }

        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (OrderItemDTO item : dto.getItems()) {
            int quantity = quantities.merge(item.getSkuId(), item.getQuantity(), Integer::sum);
            if (quantity > 999) {
                throw new BizException(400, "单个 SKU 购买数量不能超过 999");
            }
        }

        List<OrderLine> lines = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            GoodsSku sku = goodsSkuMapper.selectById(entry.getKey());
            if (sku == null) {
                throw new BizException(404, "SKU 不存在：" + entry.getKey());
            }
            Goods goods = goodsMapper.selectById(sku.getGoodsId());
            if (goods == null || !Integer.valueOf(1).equals(goods.getStatus())) {
                throw new BizException(409, "商品已下架：" + entry.getKey());
            }
            int quantity = entry.getValue();
            totalAmount = totalAmount.add(sku.getPrice().multiply(BigDecimal.valueOf(quantity)));
            lines.add(new OrderLine(goods, sku, quantity));
        }

        Order order = new Order();
        order.setOrderNo(generateOrderNo());
        order.setUserId(dto.getUserId());
        order.setClientToken(dto.getClientToken());
        order.setTotalAmount(totalAmount);
        order.setPayAmount(totalAmount);
        order.setFreight(BigDecimal.ZERO);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setStatus(OrderStatus.PENDING_PAYMENT.getCode());
        order.setReceiverName(dto.getReceiverName());
        order.setReceiverPhone(dto.getReceiverPhone());
        order.setReceiverAddress(dto.getReceiverAddress());
        order.setRemark(dto.getRemark());
        orderMapper.insert(order);

        List<OrderLine> deducted = new ArrayList<>();
        try {
            for (OrderLine line : lines) {
                int dbAvailable = Math.max(0,
                        nullToZero(line.sku().getStock()) - nullToZero(line.sku().getLockedStock()));

                // Redis Lua 原子预扣，挡住绝大部分并发请求，减少数据库行锁竞争
                if (!stockCacheService.tryDeduct(line.sku().getId(), line.quantity(), dbAvailable)) {
                    throw new BizException(409, "库存不足：" + line.goods().getGoodsName());
                }
                deducted.add(line);

                // 数据库原子预扣是最终兜底，防止 Redis 漂移导致超卖
                int locked = goodsSkuMapper.lockStock(line.sku().getId(), line.quantity());
                if (locked == 0) {
                    throw new BizException(409, "库存不足：" + line.goods().getGoodsName());
                }

                OrderItem orderItem = new OrderItem();
                orderItem.setOrderId(order.getId());
                orderItem.setOrderNo(order.getOrderNo());
                orderItem.setGoodsId(line.goods().getId());
                orderItem.setSkuId(line.sku().getId());
                orderItem.setGoodsName(line.goods().getGoodsName());
                orderItem.setCoverImg(line.goods().getCoverImg());
                orderItem.setSkuSpec(line.sku().getSkuSpec());
                orderItem.setPrice(line.sku().getPrice());
                orderItem.setQuantity(line.quantity());
                orderItem.setItemAmount(line.sku().getPrice().multiply(BigDecimal.valueOf(line.quantity())));
                orderItemMapper.insert(orderItem);
            }
        } catch (RuntimeException e) {
            // 失败时删除 Redis 库存键，下次请求按数据库最新可售库存重建
            for (OrderLine line : deducted) {
                stockCacheService.evict(line.sku().getId());
            }
            throw e;
        }

        writeLog(order, -1, OrderStatus.PENDING_PAYMENT.getCode(),
                OPERATOR_USER, order.getUserId(), "创建订单");

        return buildDetail(requireOrder(order.getOrderNo()));
    }

    @Override
    public OrderVO detail(String orderNo) {
        return buildDetail(requireOrder(orderNo));
    }

    @Override
    public PageVO<OrderVO> pageByUser(Long userId, Integer status, int page, int size) {
        long current = Math.max(page, 1);
        long pageSize = Math.min(Math.max(size, 1), 50);

        IPage<Order> pageResult = orderMapper.selectPage(new Page<>(current, pageSize),
                Wrappers.lambdaQuery(Order.class)
                        .eq(Order::getUserId, userId)
                        .eq(status != null, Order::getStatus, status)
                        .orderByDesc(Order::getCreateTime)
                        .orderByDesc(Order::getId));

        List<Order> orders = pageResult.getRecords();
        if (orders.isEmpty()) {
            return PageVO.of(pageResult.getTotal(), pageResult.getCurrent(),
                    pageResult.getSize(), pageResult.getPages(), List.of());
        }

        List<Long> orderIds = orders.stream().map(Order::getId).toList();
        List<OrderItem> allItems = orderItemMapper.selectList(Wrappers.lambdaQuery(OrderItem.class)
                .in(OrderItem::getOrderId, orderIds)
                .orderByAsc(OrderItem::getId));
        Map<Long, List<OrderItem>> itemMap = allItems.stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderId));

        List<OrderVO> records = orders.stream()
                .map(order -> buildDetail(order, itemMap.getOrDefault(order.getId(), List.of())))
                .toList();
        return PageVO.of(pageResult.getTotal(), pageResult.getCurrent(),
                pageResult.getSize(), pageResult.getPages(), records);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderVO pay(String orderNo) {
        Order order = requireOrder(orderNo);
        if (Integer.valueOf(OrderStatus.PAID.getCode()).equals(order.getStatus())) {
            return buildDetail(order);
        }
        ensureStatus(order, OrderStatus.PENDING_PAYMENT, "只有待支付订单可以支付");

        for (OrderItem item : listItems(order.getId())) {
            int rows = goodsSkuMapper.confirmSale(item.getSkuId(), item.getQuantity());
            if (rows == 0) {
                throw new BizException(500, "库存确认失败，请稍后重试");
            }
            goodsMapper.increaseSales(item.getGoodsId(), item.getQuantity());
        }

        transit(order, OrderStatus.PAID, OPERATOR_USER, order.getUserId(), "支付成功");
        return buildDetail(requireOrder(orderNo));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderVO cancel(String orderNo) {
        Order order = requireOrder(orderNo);
        if (Integer.valueOf(OrderStatus.CANCELLED.getCode()).equals(order.getStatus())) {
            return buildDetail(order);
        }
        ensureStatus(order, OrderStatus.PENDING_PAYMENT, "只有待支付订单可以取消");

        List<OrderItem> items = listItems(order.getId());
        for (OrderItem item : items) {
            int rows = goodsSkuMapper.releaseStock(item.getSkuId(), item.getQuantity());
            if (rows == 0) {
                throw new BizException(500, "库存释放失败，请稍后重试");
            }
        }

        transit(order, OrderStatus.CANCELLED, OPERATOR_USER, order.getUserId(), "用户取消订单");
        restoreStockCacheAfterCommit(items);
        return buildDetail(requireOrder(orderNo));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderVO ship(String orderNo) {
        Order order = requireOrder(orderNo);
        ensureStatus(order, OrderStatus.PAID, "只有已支付订单可以发货");
        transit(order, OrderStatus.SHIPPED, OPERATOR_MERCHANT, 0L, "商家发货");
        return buildDetail(requireOrder(orderNo));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderVO complete(String orderNo) {
        Order order = requireOrder(orderNo);
        ensureStatus(order, OrderStatus.SHIPPED, "只有已发货订单可以确认收货");
        transit(order, OrderStatus.COMPLETED, OPERATOR_USER, order.getUserId(), "确认收货");
        return buildDetail(requireOrder(orderNo));
    }

    /**
     * 超时未支付自动关单。
     * 先用带旧状态条件的 UPDATE 抢占关单权，成功后再释放库存；
     * 与用户支付并发时，只有一方能成功，另一方影响行数为 0。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean closeTimeoutOrder(String orderNo) {
        Order order = requireOrder(orderNo);
        if (!Integer.valueOf(OrderStatus.PENDING_PAYMENT.getCode()).equals(order.getStatus())) {
            return false;
        }

        LocalDateTime now = LocalDateTime.now();
        int rows = orderMapper.update(null, Wrappers.lambdaUpdate(Order.class)
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, OrderStatus.PENDING_PAYMENT.getCode())
                .set(Order::getStatus, OrderStatus.CANCELLED.getCode())
                .set(Order::getCancelTime, now)
                .set(Order::getCloseTime, now));
        if (rows == 0) {
            return false;
        }

        List<OrderItem> items = listItems(order.getId());
        for (OrderItem item : items) {
            int released = goodsSkuMapper.releaseStock(item.getSkuId(), item.getQuantity());
            if (released == 0) {
                throw new BizException(500, "超时关单释放库存失败：" + order.getOrderNo());
            }
        }

        writeLog(order, OrderStatus.PENDING_PAYMENT.getCode(), OrderStatus.CANCELLED.getCode(),
                OPERATOR_SYSTEM, 0L, "超时未支付自动关闭");
        restoreStockCacheAfterCommit(items);
        return true;
    }

    /**
     * 状态机流转：先校验合法路径，再用带旧状态条件的 UPDATE 做并发控制。
     * 影响行数为 0 说明订单状态已被其他请求改掉。
     */
    private void transit(Order order, OrderStatus target, int operatorType, Long operatorId, String remark) {
        if (!OrderStatus.canTransit(order.getStatus(), target.getCode())) {
            throw new BizException(409, "订单状态不允许该操作");
        }

        LambdaUpdateWrapper<Order> update = Wrappers.lambdaUpdate(Order.class)
                .eq(Order::getId, order.getId())
                .eq(Order::getStatus, order.getStatus())
                .set(Order::getStatus, target.getCode());

        LocalDateTime now = LocalDateTime.now();
        switch (target) {
            case PAID -> update.set(Order::getPayTime, now);
            case SHIPPED -> update.set(Order::getDeliveryTime, now);
            case COMPLETED -> update.set(Order::getFinishTime, now);
            case CANCELLED -> update.set(Order::getCancelTime, now);
            default -> {
            }
        }

        int rows = orderMapper.update(null, update);
        if (rows == 0) {
            throw new BizException(409, "订单状态已变更，请刷新后重试");
        }

        writeLog(order, order.getStatus(), target.getCode(), operatorType, operatorId, remark);
    }

    private void writeLog(Order order, int fromStatus, int toStatus,
                          int operatorType, Long operatorId, String remark) {
        OrderStatusLog log = new OrderStatusLog();
        log.setOrderId(order.getId());
        log.setOrderNo(order.getOrderNo());
        log.setFromStatus(fromStatus);
        log.setToStatus(toStatus);
        log.setOperatorType(operatorType);
        log.setOperatorId(operatorId);
        log.setRemark(remark);
        statusLogMapper.insert(log);
    }

    private Order requireOrder(String orderNo) {
        Order order = orderMapper.selectOne(Wrappers.lambdaQuery(Order.class)
                .eq(Order::getOrderNo, orderNo)
                .last("LIMIT 1"));
        if (order == null) {
            throw new BizException(404, "订单不存在");
        }
        return order;
    }

    private void ensureStatus(Order order, OrderStatus expected, String message) {
        if (!Integer.valueOf(expected.getCode()).equals(order.getStatus())) {
            throw new BizException(409, message);
        }
    }

    private List<OrderItem> listItems(Long orderId) {
        return orderItemMapper.selectList(Wrappers.lambdaQuery(OrderItem.class)
                .eq(OrderItem::getOrderId, orderId)
                .orderByAsc(OrderItem::getId));
    }

    private OrderVO buildDetail(Order order) {
        return buildDetail(order, listItems(order.getId()));
    }

    private OrderVO buildDetail(Order order, List<OrderItem> items) {
        List<OrderItemVO> itemVOs = items.stream()
                .map(item -> new OrderItemVO(
                        item.getGoodsId(),
                        item.getSkuId(),
                        item.getGoodsName(),
                        item.getSkuSpec(),
                        item.getCoverImg(),
                        item.getPrice(),
                        item.getQuantity(),
                        item.getItemAmount()))
                .toList();

        return new OrderVO(
                order.getOrderNo(),
                order.getUserId(),
                order.getStatus(),
                OrderStatus.descOf(order.getStatus()),
                order.getTotalAmount(),
                order.getPayAmount(),
                order.getFreight(),
                order.getDiscountAmount(),
                order.getReceiverName(),
                order.getReceiverPhone(),
                order.getReceiverAddress(),
                order.getPayTime(),
                order.getDeliveryTime(),
                order.getFinishTime(),
                order.getCancelTime(),
                order.getRemark(),
                order.getLogisticsCompany(),
                order.getLogisticsNo(),
                order.getCreateTime(),
                itemVOs);
    }

    /**
     * 事务提交后再回补 Redis 库存，避免数据库回滚但 Redis 已加回去的不一致
     */
    private void restoreStockCacheAfterCommit(List<OrderItem> items) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            items.forEach(item -> stockCacheService.restore(item.getSkuId(), item.getQuantity()));
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                items.forEach(item -> stockCacheService.restore(item.getSkuId(), item.getQuantity()));
            }
        });
    }

    private int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }

    private String generateOrderNo() {
        return LocalDateTime.now().format(ORDER_NO_FORMATTER)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private record OrderLine(Goods goods, GoodsSku sku, int quantity) {
    }
}
