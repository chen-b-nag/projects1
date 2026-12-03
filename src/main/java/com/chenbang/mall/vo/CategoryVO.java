package com.chenbang.mall.vo;

public record CategoryVO(
        Long id,
        Long parentId,
        String name,
        Integer sort
) {
}
