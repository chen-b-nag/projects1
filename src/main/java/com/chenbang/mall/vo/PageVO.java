package com.chenbang.mall.vo;

import java.util.List;

/**
 * 通用分页返回结构
 */
public record PageVO<T>(List<T> records, long total, long page, long size, long pages) {

    public static <T> PageVO<T> of(long total, long page, long size, long pages, List<T> records) {
        return new PageVO<>(records, total, page, size, pages);
    }
}
