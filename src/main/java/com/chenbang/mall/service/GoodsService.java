package com.chenbang.mall.service;

import com.chenbang.mall.dto.GoodsQueryDTO;
import com.chenbang.mall.vo.GoodsDetailVO;
import com.chenbang.mall.vo.GoodsListVO;
import com.chenbang.mall.vo.PageVO;

public interface GoodsService {

    PageVO<GoodsListVO> pageGoods(GoodsQueryDTO query);

    GoodsDetailVO getDetail(Long id);
}
