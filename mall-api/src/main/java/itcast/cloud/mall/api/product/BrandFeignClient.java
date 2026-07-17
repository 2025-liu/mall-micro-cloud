package itcast.cloud.mall.api.product;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import itcast.cloud.mall.api.interceptor.HeaderInterceptor;
import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.api.product.fallback.BrandFallbackFactory;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * 品牌服务远程调用 Feign 客户端
 *
 * @author Yjson
 * @date 2026/7/17
 */
@FeignClient(
        name = "mall-product-service",
        contextId = "brand-feign",
        configuration = HeaderInterceptor.class,
        fallbackFactory = BrandFallbackFactory.class
)
public interface BrandFeignClient {

    @Operation(summary = "获取所有品牌")
    @GetMapping("/product/brand/listAll")
    Result<List<BrandDTO>> listAll();

    @Operation(
            summary = "获取一级类目的品牌",
            description = "根据一级分类ID获取其下所有品牌（聚合所有二三级分类的品牌）",
            parameters = {
                    @Parameter(name = "categoryId", description = "一级类目ID (如: 2=手机, 3=家用电器)", example = "2")
            }
    )
    @GetMapping("/product/brand/category/1/{categoryId}")
    Result<List<BrandDTO>> listByFirstCategoryId(@PathVariable("categoryId") Integer categoryId);

    @Operation(
            summary = "获取二级类目的品牌",
            description = "根据二级分类ID获取其下所有品牌（聚合所有三级分类的品牌）",
            parameters = {
                    @Parameter(name = "categoryId", description = "二级类目ID (如: 13=手机通讯, 16=大家电)", example = "13")
            }
    )
    @GetMapping("/product/brand/category/2/{categoryId}")
    Result<List<BrandDTO>> listBySecondCategoryId(@PathVariable("categoryId") Integer categoryId);

    @Operation(
            summary = "获取三级类目的品牌",
            description = "根据三级分类ID获取关联的品牌列表",
            parameters = {
                    @Parameter(name = "categoryId", description = "三级类目ID (如: 61=手机, 86=平板电视)", example = "61")
            }
    )
    @GetMapping("/product/brand/category/3/{categoryId}")
    Result<List<BrandDTO>> listByThirdCategoryId(@PathVariable("categoryId") Integer categoryId);
}