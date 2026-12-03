package com.chenbang.mall.service;

import com.chenbang.mall.dto.CartAddDTO;
import com.chenbang.mall.dto.CartUpdateDTO;
import com.chenbang.mall.vo.CartItemVO;

import java.util.List;

public interface CartService {

    List<CartItemVO> list(Long userId);

    CartItemVO add(CartAddDTO dto);

    void update(Long id, CartUpdateDTO dto);

    void remove(Long id, Long userId);

    void clear(Long userId);
}
