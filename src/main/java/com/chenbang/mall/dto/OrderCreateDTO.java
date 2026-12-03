package com.chenbang.mall.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class OrderCreateDTO {

    @NotNull(message = "用户id不能为空")
    private Long userId;

    /**
     * 客户端生成的幂等令牌，重复提交返回同一笔订单
     */
    @NotBlank(message = "幂等令牌不能为空")
    private String clientToken;

    @NotEmpty(message = "订单商品不能为空")
    @Valid
    private List<OrderItemDTO> items;

    @NotBlank(message = "收件人不能为空")
    private String receiverName;

    @NotBlank(message = "收件人手机号不能为空")
    private String receiverPhone;

    @NotBlank(message = "收货地址不能为空")
    private String receiverAddress;

    private String remark;
}
