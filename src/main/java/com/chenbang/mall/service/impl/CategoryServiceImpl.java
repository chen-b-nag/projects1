package com.chenbang.mall.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chenbang.mall.entity.Category;
import com.chenbang.mall.mapper.CategoryMapper;
import com.chenbang.mall.service.CategoryService;
import com.chenbang.mall.vo.CategoryVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategoryServiceImpl implements CategoryService {

    private final CategoryMapper categoryMapper;

    @Override
    public List<CategoryVO> listEnabled() {
        return categoryMapper.selectList(Wrappers.lambdaQuery(Category.class)
                        .eq(Category::getStatus, 1)
                        .orderByAsc(Category::getSort)
                        .orderByAsc(Category::getId))
                .stream()
                .map(category -> new CategoryVO(
                        category.getId(),
                        category.getParentId(),
                        category.getName(),
                        category.getSort()))
                .toList();
    }
}
