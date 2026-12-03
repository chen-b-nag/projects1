package com.chenbang.mall.vo;

import java.math.BigDecimal;

public record CartItemVO(
        Long id,
        Long goodsId,
        Long skuId,
        String goodsName,
        String coverImg,
        String skuSpec,
        BigDecimal price,
        Integer quantity,
        Integer availableStock,
        BigDecimal subtotal
) {
}
