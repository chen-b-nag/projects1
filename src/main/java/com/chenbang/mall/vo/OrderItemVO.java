package com.chenbang.mall.vo;

import java.math.BigDecimal;

public record OrderItemVO(
        Long goodsId,
        Long skuId,
        String goodsName,
        String skuSpec,
        String coverImg,
        BigDecimal price,
        Integer quantity,
        BigDecimal itemAmount
) {
}
