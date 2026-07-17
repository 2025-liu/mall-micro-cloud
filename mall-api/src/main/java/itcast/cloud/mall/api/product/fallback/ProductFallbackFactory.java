package itcast.cloud.mall.api.product.fallback;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.product.ProductFeignClient;
import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;
import itcast.cloud.mall.common.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 商品服务 Feign 熔断降级工厂
 *
 * <p>
 * 降级策略：
 * - 分页查询：返回空 Page
 * - 商品详情：返回 null data 的 Result
 * - 类目查询：返回空列表
 * </p>
 *
 * @author Yjson
 * @date 2026/7/17
 */
@Slf4j
@Component
public class ProductFallbackFactory implements FallbackFactory<ProductFeignClient> {

    @Override
    public ProductFeignClient create(Throwable cause) {
        log.error("【熔断降级】商品服务远程调用失败: {}", cause.getMessage(), cause);

        return new ProductFeignClient() {

            @Override
            public Result<Page<ProductDTO>> page(ProductQueryDTO queryDTO) {
                log.warn("【降级】分页查询商品失败，返回空分页");
                return Result.success(new Page<>());
            }

            @Override
            public Result<ProductDetailDTO> getBySpuId(Long spuId) {
                log.warn("【降级】获取商品详情失败 spuId={}", spuId);
                return Result.success(null);
            }

            @Override
            public Result<List<CategoryDTO>> listAllCategories() {
                log.warn("【降级】获取全部分类失败，返回空列表");
                return Result.success(Collections.emptyList());
            }

            @Override
            public Result<List<CategoryDTO>> listLevelOneCategories() {
                log.warn("【降级】获取一级类目失败，返回空列表");
                return Result.success(Collections.emptyList());
            }

            @Override
            public Result<List<CategoryDTO>> listChildrenCategories(Integer parentId) {
                log.warn("【降级】获取子级类目失败 parentId={}", parentId);
                return Result.success(Collections.emptyList());
            }
        };
    }
}