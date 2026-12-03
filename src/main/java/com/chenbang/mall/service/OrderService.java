package com.chenbang.mall.service;

import com.chenbang.mall.dto.OrderCreateDTO;
import com.chenbang.mall.vo.OrderVO;
import com.chenbang.mall.vo.PageVO;

public interface OrderService {

    OrderVO create(OrderCreateDTO dto);

    OrderVO detail(String orderNo);

    PageVO<OrderVO> pageByUser(Long userId, Integer status, int page, int size);

    OrderVO pay(String orderNo);

    OrderVO cancel(String orderNo);

    OrderVO ship(String orderNo);

    OrderVO complete(String orderNo);

    /**
     * 超时未支付自动关单，返回是否真正关闭
     */
    boolean closeTimeoutOrder(String orderNo);
}
