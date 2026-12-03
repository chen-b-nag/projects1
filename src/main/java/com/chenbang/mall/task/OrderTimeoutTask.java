package com.chenbang.mall.task;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chenbang.mall.entity.Order;
import com.chenbang.mall.enums.OrderStatus;
import com.chenbang.mall.mapper.OrderMapper;
import com.chenbang.mall.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 超时未支付自动关单任务。
 * 查询条件命中索引 idx_status_create (status, create_time)，避免全表扫描。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutTask {

    private final OrderMapper orderMapper;
    private final OrderService orderService;

    @Value("${mall.order.timeout-minutes:30}")
    private long timeoutMinutes;

    @Value("${mall.order.timeout-batch-size:200}")
    private int batchSize;

    @Scheduled(
            fixedDelayString = "${mall.order.timeout-scan-interval-ms:60000}",
            initialDelayString = "${mall.order.timeout-initial-delay-ms:30000}")
    public void closeTimeoutOrders() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(timeoutMinutes);
        List<Order> orders = orderMapper.selectList(Wrappers.lambdaQuery(Order.class)
                .eq(Order::getStatus, OrderStatus.PENDING_PAYMENT.getCode())
                .lt(Order::getCreateTime, cutoff)
                .orderByAsc(Order::getId)
                .last("LIMIT " + batchSize));

        if (orders.isEmpty()) {
            return;
        }

        int closed = 0;
        for (Order order : orders) {
            try {
                if (orderService.closeTimeoutOrder(order.getOrderNo())) {
                    closed++;
                }
            } catch (Exception e) {
                log.warn("超时关单失败 orderNo={}", order.getOrderNo(), e);
            }
        }
        if (closed > 0) {
            log.info("超时关单完成，本次关闭 {} 笔订单", closed);
        }
    }
}
