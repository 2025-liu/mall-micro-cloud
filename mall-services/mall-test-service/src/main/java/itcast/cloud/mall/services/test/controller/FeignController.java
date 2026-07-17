package itcast.cloud.mall.services.test.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;
import itcast.cloud.mall.api.user.dto.ShippingAddressDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.test.service.IFeignService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.openfeign.SpringQueryMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Feign 调用")
@RestController
@RequestMapping("/feign")
public class FeignController {
    @Autowired
    private IFeignService feignService;

    @Operation(summary = "根据用户ID查询收货地址")
    @GetMapping("/listAddressByUserId/{userId}")
    public List<ShippingAddressDTO> listAddressByUserId(@PathVariable String userId) {
        return feignService.listAddressByUserId(userId);
    }

    @Operation(summary = "分页查询商品", description = "根据条件分页查询商品列表")
    @GetMapping("/product/product/page")
    public Result<Page<ProductDTO>> page(@SpringQueryMap ProductQueryDTO queryDTO){
        return feignService.page(queryDTO);
    }


    @Operation(
            summary = "获取商品详情",
            description = "根据SPU ID获取商品详情，包含属性和SKU列表",
            parameters = {
                    @Parameter(name = "spuId", description = "SPU ID", example = "1")
            }
    )
    @GetMapping("/product/product/detail/{spuId}")
    public Result<ProductDetailDTO> getBySpuId(@PathVariable("spuId") Long spuId){
        return feignService.getBySpuId(spuId);
    }
}