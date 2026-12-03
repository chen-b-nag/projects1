package com.chenbang.mall.vo;

import java.math.BigDecimal;

/**
 * 商品列表项
 */
public record GoodsListVO(
        Long id,
        Long categoryId,
        String goodsName,
        String goodsTitle,
        String coverImg,
        BigDecimal price,
        BigDecimal originalPrice,
        Integer sales
) {
}
