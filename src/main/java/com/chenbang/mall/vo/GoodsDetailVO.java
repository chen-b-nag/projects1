package com.chenbang.mall.vo;

import java.math.BigDecimal;
import java.util.List;

/**
 * 商品详情
 */
public record GoodsDetailVO(
        Long id,
        Long categoryId,
        String categoryName,
        String goodsName,
        String goodsTitle,
        String goodsDesc,
        String coverImg,
        BigDecimal price,
        BigDecimal originalPrice,
        Integer sales,
        Integer status,
        List<SkuVO> skus
) {

    /**
     * SKU 信息，availableStock = stock - lockedStock
     */
    public record SkuVO(
            Long id,
            String skuSpec,
            BigDecimal price,
            Integer stock,
            Integer availableStock
    ) {
    }
}
