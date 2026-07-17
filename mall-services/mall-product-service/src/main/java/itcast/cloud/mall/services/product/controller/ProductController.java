package itcast.cloud.mall.services.product.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.product.service.IProductService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 * 商品 前端控制器
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Tag(name = "商品模块", description = "商品查询接口")
@RestController
@RequestMapping("/product/product")
public class ProductController {

    @Autowired
    private IProductService productService;

    @Operation(summary = "分页查询商品", description = "根据条件分页查询商品列表")
    @GetMapping("/page")
    public Result<IPage<ProductDTO>> page(ProductQueryDTO queryDTO) {
        return Result.success(productService.page(queryDTO));
    }

    @Operation(
            summary = "获取商品详情",
            description = "根据SPU ID获取商品详情，包含属性和SKU列表",
            parameters = {
                    @Parameter(name = "spuId", description = "SPU ID", example = "1")
            }
    )
    @GetMapping("/detail/{spuId}")
    public Result<ProductDetailDTO> getBySpuId(@PathVariable Long spuId) {
        return Result.success(productService.getBySpuId(spuId));
    }
}
