package com.chenbang.mall.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderVO(
        String orderNo,
        Long userId,
        Integer status,
        String statusDesc,
        BigDecimal totalAmount,
        BigDecimal payAmount,
        BigDecimal freight,
        BigDecimal discountAmount,
        String receiverName,
        String receiverPhone,
        String receiverAddress,
        LocalDateTime payTime,
        LocalDateTime deliveryTime,
        LocalDateTime finishTime,
        LocalDateTime cancelTime,
        String remark,
        String logisticsCompany,
        String logisticsNo,
        LocalDateTime createTime,
        List<OrderItemVO> items
) {
}
