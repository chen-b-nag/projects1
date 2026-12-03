package com.chenbang.mall.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chenbang.mall.common.exception.BizException;
import com.chenbang.mall.dto.CartAddDTO;
import com.chenbang.mall.dto.CartUpdateDTO;
import com.chenbang.mall.entity.Cart;
import com.chenbang.mall.entity.Goods;
import com.chenbang.mall.entity.GoodsSku;
import com.chenbang.mall.mapper.CartMapper;
import com.chenbang.mall.mapper.GoodsMapper;
import com.chenbang.mall.mapper.GoodsSkuMapper;
import com.chenbang.mall.service.CartService;
import com.chenbang.mall.vo.CartItemVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CartServiceImpl implements CartService {

    private final CartMapper cartMapper;
    private final GoodsMapper goodsMapper;
    private final GoodsSkuMapper goodsSkuMapper;

    @Override
    public List<CartItemVO> list(Long userId) {
        List<Cart> carts = cartMapper.selectList(Wrappers.lambdaQuery(Cart.class)
                .eq(Cart::getUserId, userId)
                .orderByDesc(Cart::getId));
        if (carts.isEmpty()) {
            return List.of();
        }

        Set<Long> skuIds = carts.stream().map(Cart::getSkuId).collect(Collectors.toSet());
        Set<Long> goodsIds = carts.stream().map(Cart::getGoodsId).collect(Collectors.toSet());

        Map<Long, GoodsSku> skuMap = goodsSkuMapper.selectBatchIds(skuIds).stream()
                .collect(Collectors.toMap(GoodsSku::getId, sku -> sku));
        Map<Long, Goods> goodsMap = goodsMapper.selectBatchIds(goodsIds).stream()
                .collect(Collectors.toMap(Goods::getId, goods -> goods));

        return carts.stream()
                .filter(cart -> skuMap.containsKey(cart.getSkuId()) && goodsMap.containsKey(cart.getGoodsId()))
                .map(cart -> toVO(cart, goodsMap.get(cart.getGoodsId()), skuMap.get(cart.getSkuId())))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CartItemVO add(CartAddDTO dto) {
        GoodsSku sku = goodsSkuMapper.selectById(dto.getSkuId());
        if (sku == null) {
            throw new BizException(404, "SKU不存在");
        }
        Goods goods = goodsMapper.selectById(sku.getGoodsId());
        if (goods == null || !Integer.valueOf(1).equals(goods.getStatus())) {
            throw new BizException(409, "商品已下架");
        }

        Cart existing = cartMapper.selectOne(Wrappers.lambdaQuery(Cart.class)
                .eq(Cart::getUserId, dto.getUserId())
                .eq(Cart::getSkuId, sku.getId())
                .last("LIMIT 1"));

        int quantity = dto.getQuantity();
        if (existing != null) {
            quantity += existing.getQuantity();
        }
        if (quantity > 999) {
            throw new BizException(400, "单个商品数量不能超过999");
        }
        if (quantity > available(sku)) {
            throw new BizException(409, "库存不足：" + goods.getGoodsName());
        }

        if (existing != null) {
            existing.setQuantity(quantity);
            cartMapper.updateById(existing);
            return toVO(existing, goods, sku);
        }

        Cart cart = new Cart();
        cart.setUserId(dto.getUserId());
        cart.setGoodsId(goods.getId());
        cart.setSkuId(sku.getId());
        cart.setQuantity(quantity);
        cartMapper.insert(cart);
        return toVO(cart, goods, sku);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, CartUpdateDTO dto) {
        Cart cart = cartMapper.selectById(id);
        if (cart == null || !cart.getUserId().equals(dto.getUserId())) {
            throw new BizException(404, "购物车商品不存在");
        }

        GoodsSku sku = goodsSkuMapper.selectById(cart.getSkuId());
        if (sku == null) {
            throw new BizException(404, "SKU不存在");
        }
        if (dto.getQuantity() > available(sku)) {
            throw new BizException(409, "库存不足");
        }

        cart.setQuantity(dto.getQuantity());
        cartMapper.updateById(cart);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void remove(Long id, Long userId) {
        Cart cart = cartMapper.selectById(id);
        if (cart == null || !cart.getUserId().equals(userId)) {
            throw new BizException(404, "购物车商品不存在");
        }
        // 购物车使用物理删除，避免唯一键 (user_id, goods_id, sku_id) 与逻辑删除冲突
        cartMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clear(Long userId) {
        cartMapper.delete(Wrappers.lambdaQuery(Cart.class).eq(Cart::getUserId, userId));
    }

    private CartItemVO toVO(Cart cart, Goods goods, GoodsSku sku) {
        return new CartItemVO(
                cart.getId(),
                cart.getGoodsId(),
                cart.getSkuId(),
                goods.getGoodsName(),
                goods.getCoverImg(),
                sku.getSkuSpec(),
                sku.getPrice(),
                cart.getQuantity(),
                available(sku),
                sku.getPrice().multiply(BigDecimal.valueOf(cart.getQuantity())));
    }

    private int available(GoodsSku sku) {
        int stock = sku.getStock() == null ? 0 : sku.getStock();
        int locked = sku.getLockedStock() == null ? 0 : sku.getLockedStock();
        return Math.max(0, stock - locked);
    }
}
