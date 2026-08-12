package itcast.cloud.mall.api.product.fallback;

import itcast.cloud.mall.api.product.SkuInfoFeignClient;
import itcast.cloud.mall.api.product.dto.DeductStockDTO;
import itcast.cloud.mall.api.es.dto.SkuInfoDTO;
import itcast.cloud.mall.common.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * SKU 库存服务 Feign 熔断降级工厂
 *
 * <p>
 * 降级策略：
 * - 扣减库存：返回失败 Result，告知调用方库存操作不可用
 * </p>
 *
 * @author Yjson
 * @date 2026/7/27 16:13
 */
@Slf4j
@Component
public class SkuInfoFallbackFactory implements FallbackFactory<SkuInfoFeignClient> {

    @Override
    public SkuInfoFeignClient create(Throwable cause) {
        log.error("【熔断降级】SKU库存服务远程调用失败: {}", cause.getMessage(), cause);

        return new SkuInfoFeignClient() {

            @Override
            public Result deductStock(DeductStockDTO deductStockDTO) {
                log.warn("【降级】扣减库存失败，库存服务不可用，请求体: {}", deductStockDTO);
                return Result.fail(500, "库存服务不可用，请稍后重试");
            }

            @Override
            public Result<List<SkuInfoDTO>> listAll() {
                log.warn("【降级】查询所有商品列表失败，查询服务不可用");
                return new Result<List<SkuInfoDTO>>() {};
            }
        };
    }
}
