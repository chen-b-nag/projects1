package com.chenbang.mall.controller;

import com.chenbang.mall.common.Result;
import com.chenbang.mall.dto.GoodsQueryDTO;
import com.chenbang.mall.service.GoodsService;
import com.chenbang.mall.vo.GoodsDetailVO;
import com.chenbang.mall.vo.GoodsListVO;
import com.chenbang.mall.vo.PageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/goods")
@RequiredArgsConstructor
public class GoodsController {

    private final GoodsService goodsService;

    /**
     * 商品列表：支持关键字、分类、价格区间、排序、分页
     */
    @GetMapping
    public Result<PageVO<GoodsListVO>> list(GoodsQueryDTO query) {
        return Result.ok(goodsService.pageGoods(query));
    }

    /**
     * 商品详情：包含分类名称与 SKU 列表
     */
    @GetMapping("/{id}")
    public Result<GoodsDetailVO> detail(@PathVariable Long id) {
        return Result.ok(goodsService.getDetail(id));
    }
}
