package com.chenbang.mall.common;

import java.io.Serializable;

/**
 * 统一接口返回结构
 */
public record Result<T>(int code, String message, T data) implements Serializable {

    public static <T> Result<T> ok(T data) {
        return new Result<>(200, "success", data);
    }

    public static <T> Result<T> ok() {
        return new Result<>(200, "success", null);
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null);
    }
}
