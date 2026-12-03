package com.chenbang.mall.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 商品列表查询参数
 */
@Data
public class GoodsQueryDTO {

    /** 关键字，匹配商品名称或短标题 */
    private String keyword;

    /** 分类 id */
    private Long categoryId;

    /** 最低价 */
    private BigDecimal minPrice;

    /** 最高价 */
    private BigDecimal maxPrice;

    /** 排序：sales 销量 / price_asc 价格升序 / price_desc 价格降序 / new 最新 */
    private String sort = "default";

    private long page = 1;

    private long size = 10;
}
