package itcast.cloud.mall.api.product.fallback;

import itcast.cloud.mall.api.product.CategoryBrandFeignClient;
import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.common.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * 类目品牌关联查询 Feign 熔断降级工厂
 *
 * @author Yjson
 * @date 2026/7/17
 */
@Slf4j
@Component
public class CategoryBrandFallbackFactory implements FallbackFactory<CategoryBrandFeignClient> {

    @Override
    public CategoryBrandFeignClient create(Throwable cause) {
        log.error("【熔断降级】类目品牌关联查询失败: {}", cause.getMessage(), cause);

        return new CategoryBrandFeignClient() {

            @Override
            public Result<List<BrandDTO>> listByFirstCategoryId(Integer categoryId) {
                log.warn("【降级】按一级类目查品牌失败 categoryId={}", categoryId);
                return Result.success(Collections.emptyList());
            }

            @Override
            public Result<List<BrandDTO>> listBySecondCategoryId(Integer categoryId) {
                log.warn("【降级】按二级类目查品牌失败 categoryId={}", categoryId);
                return Result.success(Collections.emptyList());
            }

            @Override
            public Result<List<BrandDTO>> listByThirdCategoryId(Integer categoryId) {
                log.warn("【降级】按三级类目查品牌失败 categoryId={}", categoryId);
                return Result.success(Collections.emptyList());
            }
        };
    }
}