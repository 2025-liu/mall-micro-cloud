package itcast.cloud.mall.services.cart.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.cart.dto.CartCreateDTO;
import itcast.cloud.mall.api.cart.dto.CartDTO;
import itcast.cloud.mall.api.cart.dto.CartQueryDTO;
import itcast.cloud.mall.api.cart.dto.CartUpdateDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.cart.domain.entity.Cart;
import itcast.cloud.mall.services.cart.service.ICartService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "购物车接口")
@RestController
@RequestMapping("/cart")
public class CartController {
    @Autowired
    private ICartService cartService;

    @Operation(summary = "添加购物车")
    @PostMapping("/add")
    public Result addToCar(@RequestBody CartCreateDTO cartCreateDTO) {
        cartService.addToCart(cartCreateDTO);
        return Result.success();
    }

    @Operation(summary = "批量添加购物车")
    @PostMapping("/addBatch")
    public Result addToCar(@RequestBody List<CartCreateDTO> cartCreateDTOs) {
        cartService.addToCart(cartCreateDTOs);
        return Result.success();
    }

    @Operation(summary = "更新购物车数量")
    @PutMapping("/updateQuantity")
    public Result updateQuantity(@RequestBody CartUpdateDTO cartUpdateDTO) {
        cartService.updateQuantity(cartUpdateDTO);
        return Result.success();
    }

    @Operation(summary = "获取购物车列表")
    @GetMapping("/page")
    public Page<CartDTO> page(CartQueryDTO cartQueryDTO) {
        return cartService.page(cartQueryDTO);
    }

    @Operation(summary = "获取用户购物车列表")
    @GetMapping("/list/{userId}")
    public Result<List<CartDTO>> list(@PathVariable String userId) {
        return Result.success( cartService.list(userId));
    }

    @Operation(summary = "删除购物车")
    @DeleteMapping("/delete/{id}")
    public Result removeCart(@PathVariable String id) {
        cartService.removeCart(id);
        return Result.success();
    }

    @Operation(summary = "批量删除购物车")
    @DeleteMapping("/deleteBatch")
    public Result removeCart(@RequestBody List<String> ids) {
        cartService.removeCart(ids);
        return Result.success();
    }
}