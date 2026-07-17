package itcast.cloud.mall.services.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.user.dto.ShippingAddressDTO;
import itcast.cloud.mall.services.user.domain.entity.ShippingAddress;
import itcast.cloud.mall.services.user.service.IShippingAddressService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * <p>
 * 用户收货地址表 前端控制器
 * </p>
 *
 * @author Yjson
 * @since 2026-07-08
 */
@Tag(name = "用户收货地址模块")
@RestController
@RequestMapping("/user/shippingAddress")
public class ShippingAddressController {
    @Autowired
    private IShippingAddressService shippingAddressService;
    @Operation(summary = "获取用户收货地址")
    @SecurityRequirement(name = HttpHeaders.AUTHORIZATION)  // ← 加这一行
    @GetMapping("/{userId}")
    public List<ShippingAddressDTO> listById(@PathVariable String userId) {
        return shippingAddressService.listByUserId(userId);
    }
    @Operation(summary = "保存或修改用户收货地址")
    @SecurityRequirement(name = HttpHeaders.AUTHORIZATION)  // ← 加这一行
    @PostMapping("/saveOrUpdate")
    public boolean saveOrUpdate(@RequestBody ShippingAddress shippingAddress) {
        return shippingAddressService.saveOrUpdate(shippingAddress);
    }
}
