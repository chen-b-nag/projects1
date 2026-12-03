package com.chenbang.mall.controller;

import com.chenbang.mall.common.Result;
import com.chenbang.mall.dto.CartAddDTO;
import com.chenbang.mall.dto.CartUpdateDTO;
import com.chenbang.mall.service.CartService;
import com.chenbang.mall.vo.CartItemVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

    @GetMapping
    public Result<List<CartItemVO>> list(@RequestParam Long userId) {
        return Result.ok(cartService.list(userId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Result<CartItemVO> add(@Valid @RequestBody CartAddDTO dto) {
        return Result.ok(cartService.add(dto));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody CartUpdateDTO dto) {
        cartService.update(id, dto);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> remove(@PathVariable Long id, @RequestParam Long userId) {
        cartService.remove(id, userId);
        return Result.ok();
    }

    @DeleteMapping
    public Result<Void> clear(@RequestParam Long userId) {
        cartService.clear(userId);
        return Result.ok();
    }
}
