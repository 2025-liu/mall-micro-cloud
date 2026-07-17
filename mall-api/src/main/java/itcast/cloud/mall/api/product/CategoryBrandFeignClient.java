package itcast.cloud.mall.api.product;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import itcast.cloud.mall.api.interceptor.HeaderInterceptor;
import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.api.product.fallback.CategoryBrandFallbackFactory;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * 类目品牌关联查询 Feign 客户端
 *
 * <p>
 * 与 BrandFeignClient 的区别：BrandController 中的 /category/{level}/{categoryId} 和
 * CategoryBrandController 中的 /listBy{Level}Category/{categoryId} 实际都调用
 * ICategoryBrandService，路径不同但功能相同。此处按 CategoryBrandController 路由。
 * </p>
 *
 * @author Yjson
 * @date 2026/7/17
 */
@FeignClient(
        name = "mall-product-service",
        contextId = "category-brand-feign",
        configuration = HeaderInterceptor.class,
        fallbackFactory = CategoryBrandFallbackFactory.class
)
public interface CategoryBrandFeignClient {

    @Operation(
            summary = "按一级类目查询品牌",
            description = "根据一级类目ID查询关联的品牌列表",
            parameters = {
                    @Parameter(name = "categoryId", description = "一级类目ID", example = "2")
            }
    )
    @GetMapping("/product/categoryBrand/listByFirstCategory/{categoryId}")
    Result<List<BrandDTO>> listByFirstCategoryId(@PathVariable("categoryId") Integer categoryId);

    @Operation(
            summary = "按二级类目查询品牌",
            description = "根据二级类目ID查询关联的品牌列表",
            parameters = {
                    @Parameter(name = "categoryId", description = "二级类目ID", example = "13")
            }
    )
    @GetMapping("/product/categoryBrand/listBySecondCategory/{categoryId}")
    Result<List<BrandDTO>> listBySecondCategoryId(@PathVariable("categoryId") Integer categoryId);

    @Operation(
            summary = "按三级类目查询品牌",
            description = "根据三级类目ID查询关联的品牌列表",
            parameters = {
                    @Parameter(name = "categoryId", description = "三级类目ID", example = "61")
            }
    )
    @GetMapping("/product/categoryBrand/listByThirdCategory/{categoryId}")
    Result<List<BrandDTO>> listByThirdCategoryId(@PathVariable("categoryId") Integer categoryId);
}