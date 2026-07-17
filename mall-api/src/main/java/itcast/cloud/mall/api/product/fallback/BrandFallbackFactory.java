package itcast.cloud.mall.api.product.fallback;

import itcast.cloud.mall.api.product.BrandFeignClient;
import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.common.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * 品牌服务 Feign 熔断降级工厂
 *
 * <p>
 * 降级策略：所有品牌查询接口返回空列表，不阻塞页面渲染
 * </p>
 *
 * @author Yjson
 * @date 2026/7/17
 */
@Slf4j
@Component
public class BrandFallbackFactory implements FallbackFactory<BrandFeignClient> {

    @Override
    public BrandFeignClient create(Throwable cause) {
        log.error("【熔断降级】品牌服务远程调用失败: {}", cause.getMessage(), cause);

        return new BrandFeignClient() {

            @Override
            public Result<List<BrandDTO>> listAll() {
                log.warn("【降级】获取所有品牌失败，返回空列表");
                return Result.success(Collections.emptyList());
            }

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