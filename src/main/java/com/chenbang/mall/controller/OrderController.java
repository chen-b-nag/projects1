package com.chenbang.mall.controller;

import com.chenbang.mall.common.Result;
import com.chenbang.mall.dto.OrderCreateDTO;
import com.chenbang.mall.service.OrderService;
import com.chenbang.mall.vo.OrderVO;
import com.chenbang.mall.vo.PageVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Result<OrderVO> create(@Valid @RequestBody OrderCreateDTO dto) {
        return Result.ok(orderService.create(dto));
    }

    @GetMapping
    public Result<PageVO<OrderVO>> list(@RequestParam(defaultValue = "1") Long userId,
                                        @RequestParam(required = false) Integer status,
                                        @RequestParam(defaultValue = "1") int page,
                                        @RequestParam(defaultValue = "10") int size) {
        return Result.ok(orderService.pageByUser(userId, status, page, size));
    }

    @GetMapping("/{orderNo}")
    public Result<OrderVO> detail(@PathVariable String orderNo) {
        return Result.ok(orderService.detail(orderNo));
    }

    @PostMapping("/{orderNo}/pay")
    public Result<OrderVO> pay(@PathVariable String orderNo) {
        return Result.ok(orderService.pay(orderNo));
    }

    @PostMapping("/{orderNo}/cancel")
    public Result<OrderVO> cancel(@PathVariable String orderNo) {
        return Result.ok(orderService.cancel(orderNo));
    }

    @PostMapping("/{orderNo}/ship")
    public Result<OrderVO> ship(@PathVariable String orderNo) {
        return Result.ok(orderService.ship(orderNo));
    }

    @PostMapping("/{orderNo}/complete")
    public Result<OrderVO> complete(@PathVariable String orderNo) {
        return Result.ok(orderService.complete(orderNo));
    }
}
