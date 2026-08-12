package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.test.service.IProductService;
import itcast.cloud.mall.services.test.service.impl.ProductSentinelHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * @author Yjson
 * @date 2026/7/22 10:52
 */
@Slf4j
@RestController
@RequestMapping("/product2")
public class ProductController {

    @Autowired
    private IProductService productService;

    @PostMapping("/seckill")
    public Result<String> seckill() {
        productService.stockCheck("秒杀订单");
        return Result.success("秒杀成功");
    }

    @PostMapping("/order")
    public Result<String> order() {
        productService.stockCheck("普通订单");
        return Result.success("创建成功");
    }

    @GetMapping("/detail")
    @SentinelResource("productDetail")
    public Result<String> getProductDetail(
            @RequestParam Long productId,
            @RequestParam(defaultValue = "116") Long userId
    ) {
        log.info("商品详情查询，商品ID:{}，用户ID:{}", productId, userId);
        return Result.success("商品ID:" + productId + " 详情数据");
    }

    @GetMapping("/stockCheck")
    @SentinelResource(
            value = "productStockCheck",
            blockHandler = "stockCheckBlockHandler"  // ★ 指定兜底方法
    )
    public Result<String> stockCheck(@RequestParam Long productId) throws InterruptedException {
        // 模拟慢调用（测试熔断用）
        int time = (int) (Math.random() * 200) + 400;
        log.info("库存校验，商品ID:{}，耗时:{}ms", productId, time);
        Thread.sleep(time);
        return Result.success("库存校验正常，商品ID：" + productId);
    }

    @GetMapping("/stockCheckV2")
    @SentinelResource(
            value = "productStockCheckV2",
            blockHandler = "stockCheckBlockHandler",   // Sentinel 拦截兜底
            fallback = "stockCheckFallback"            // 业务异常兜底
    )
    public Result<String> stockCheckV2(@RequestParam Long productId) throws InterruptedException {
        // 模拟慢调用
        int time = (int) (Math.random() * 200) + 400;
        log.info("库存校验V2，商品ID:{}，耗时:{}ms", productId, time);
        Thread.sleep(time);

        // 模拟 30% 概率业务异常
        if (Math.random() < 0.3) {
            throw new RuntimeException("Redis缓存不可用（模拟）");
        }

        return Result.success("库存校验正常，商品ID：" + productId) ;
    }

    @GetMapping("/stockCheckV3")
    @SentinelResource(
            value = "productStockCheckV3",
            blockHandler = "stockCheckBlockHandler",
            blockHandlerClass = ProductSentinelHandler.class,   // ★ 指定工具类
            fallback = "stockCheckFallback",
            fallbackClass = ProductSentinelHandler.class         // ★ 指定工具类
    )
    public Result<String> stockCheckV3(@RequestParam Long productId) throws InterruptedException {
        // 业务逻辑同上
        int time = (int) (Math.random() * 200) + 400;
        log.info("库存校验V3，商品ID:{}，耗时:{}ms", productId, time);
        Thread.sleep(time);

        if (Math.random() < 0.3) {
            throw new RuntimeException("Redis缓存不可用（模拟）");
        }

        return Result.success("库存校验正常，商品ID：" + productId);
    }

}
