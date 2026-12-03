package com.chenbang.mall.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_goods_sku")
public class GoodsSku {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long goodsId;

    private String skuSpec;

    private Integer stock;

    private Integer lockedStock;

    private Integer version;

    private BigDecimal price;

    @TableLogic
    private Integer isDeleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
