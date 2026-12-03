package com.chenbang.mall.enums;

import java.util.Map;
import java.util.Set;

/**
 * 订单状态机。
 * 状态流转只允许以下路径，任何其他流转都会被拒绝。
 * 0待支付 -> 1已支付 / 4已取消
 * 1已支付 -> 2已发货 / 5售后中
 * 2已发货 -> 3已完成 / 5售后中
 * 3已完成 -> 5售后中
 * 5售后中 -> 6售后完成
 */
public enum OrderStatus {

    PENDING_PAYMENT(0, "待支付"),
    PAID(1, "已支付"),
    SHIPPED(2, "已发货"),
    COMPLETED(3, "已完成"),
    CANCELLED(4, "已取消"),
    AFTER_SALE(5, "售后中"),
    AFTER_SALE_DONE(6, "售后完成");

    private static final Map<Integer, Set<Integer>> ALLOWED_TRANSITIONS = Map.of(
            0, Set.of(1, 4),
            1, Set.of(2, 5),
            2, Set.of(3, 5),
            3, Set.of(5),
            5, Set.of(6)
    );

    private final int code;
    private final String desc;

    OrderStatus(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    public static boolean canTransit(Integer from, Integer to) {
        if (from == null || to == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public static String descOf(Integer code) {
        for (OrderStatus status : values()) {
            if (Integer.valueOf(status.code).equals(code)) {
                return status.desc;
            }
        }
        return "未知状态";
    }
}
