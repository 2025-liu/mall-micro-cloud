package itcast.cloud.mall.services.product.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.product.dto.DeductStockDTO;
import itcast.cloud.mall.api.es.dto.SkuInfoDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.service.ISkuInfoService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * <p>
 * 商品表 前端控制器
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Slf4j
@Tag(name = "SKU商品模块", description = "SKU商品增删改查接口")
@RestController
@RequestMapping("/skuInfo")
public class SkuInfoController {

    @Autowired
    private ISkuInfoService skuInfoService;


    @Operation(summary = "扣减库存")
    @SentinelResource(value = "/skuInfo/deductStock", fallback = "deductStockFallback")
    @PostMapping("/deductStock")
    public Result deductStock(@RequestBody DeductStockDTO deductMap) throws InterruptedException {
        skuInfoService.decreaseStock(deductMap);
        return Result.success();
    }

    // 降级方法（参数与原方法一致，多一个 Throwable）
    public Result deductStockFallback(DeductStockDTO deductMap, Throwable e) {
        log.warn("【Sentinel降级】扣减库存被熔断，参数: {}", deductMap);
        return Result.fail(500, "库存服务被熔断，请稍后重试");
    }

    @Operation(summary = "查询所有商品信息")
    @GetMapping( "/listAll")
    public Result<List<SkuInfoDTO>> listAll(){
        List<SkuInfo> skuInfos = skuInfoService.list();
        List<SkuInfoDTO> list = JsonUtils.toList(JsonUtils.toJson(skuInfos), SkuInfoDTO.class);
        return Result.success(list);
    }

}