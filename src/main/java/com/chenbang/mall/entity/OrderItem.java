package com.chenbang.mall.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_order_item")
public class OrderItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long orderId;

    private String orderNo;

    private Long goodsId;

    private Long skuId;

    private String goodsName;

    private String coverImg;

    private String skuSpec;

    private BigDecimal price;

    private Integer quantity;

    private BigDecimal itemAmount;

    @TableLogic
    private Integer isDeleted;

    private LocalDateTime createTime;
}
