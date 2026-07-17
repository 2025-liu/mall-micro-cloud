package itcast.cloud.mall.api.product;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import itcast.cloud.mall.api.interceptor.HeaderInterceptor;
import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;
import itcast.cloud.mall.api.product.fallback.ProductFallbackFactory;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.cloud.openfeign.SpringQueryMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * 商品服务远程调用 Feign 客户端
 *
 * <p>
 * 路径映射说明：
 * - /product/product/** → ProductController (商品 CRUD)
 * - /product/category/** → CategoryController (类目)
 * - /product/brand/** → BrandController (品牌)
 * </p>
 *
 * @author Yjson
 * @date 2026/7/17
 */
@FeignClient(
        name = "mall-product-service",
        contextId = "product-feign",
        configuration = HeaderInterceptor.class,
        fallbackFactory = ProductFallbackFactory.class
)
public interface ProductFeignClient {

    // ==================== 商品 ====================

    @Operation(summary = "分页查询商品", description = "根据条件分页查询商品列表")
    @GetMapping("/product/product/page")
    Result<Page<ProductDTO>> page(@SpringQueryMap ProductQueryDTO queryDTO);

    @Operation(
            summary = "获取商品详情",
            description = "根据SPU ID获取商品详情，包含属性和SKU列表",
            parameters = {
                    @Parameter(name = "spuId", description = "SPU ID", example = "1")
            }
    )
    @GetMapping("/product/product/detail/{spuId}")
    Result<ProductDetailDTO> getBySpuId(@PathVariable("spuId") Long spuId);

    // ==================== 类目 ====================

    @Operation(summary = "获取所有分类", description = "获取所有分类（包含层级children）")
    @GetMapping("/product/category/listAll")
    Result<List<CategoryDTO>> listAllCategories();

    @Operation(summary = "获取一级类目")
    @GetMapping("/product/category/listLevelOne")
    Result<List<CategoryDTO>> listLevelOneCategories();

    @Operation(
            summary = "获取子级类目",
            parameters = {
                    @Parameter(name = "parentId", description = "父级类目ID", example = "2")
            }
    )
    @GetMapping("/product/category/listChildren/{parentId}")
    Result<List<CategoryDTO>> listChildrenCategories(@PathVariable("parentId") Integer parentId);
}
