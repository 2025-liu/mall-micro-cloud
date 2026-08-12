package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import itcast.cloud.mall.common.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/order")
public class OrderController {

    @GetMapping("/query")
    public Result<String> queryInfo() {
        log.info("查询订单数据");
        return Result.success("正常查询订单数据");
    }

    @PostMapping("/update")
    public Result<String> updateInfo() {
        log.info("创建订单数据");
        return Result.success("正常创建订单数据");
    }

    @GetMapping("/seckill")
    public Result<String> seckillOrder() {
        log.info("秒杀订单处理中...");
        // 模拟秒杀业务逻辑
        return Result.success("秒杀成功，订单已创建");
    }

    @PostMapping("/payCallback")
    public Result<String> payCallback() throws InterruptedException {
        log.info("支付回调处理开始...");
        // 模拟处理耗时：每笔支付回调需要处理 200ms
        Thread.sleep(200);
        log.info("支付回调处理完成");
        return Result.success("支付回调处理成功");
    }

    @GetMapping("/exportReport")
    public Result<String> exportReport() throws InterruptedException {
        log.info("开始导出报表...");
        // 模拟导出报表耗时 3 秒
        Thread.sleep(3000);
        log.info("报表导出完成");
        return Result.success("报表导出成功");
    }

    @GetMapping("/slowQuery")
    public Result<String> slowQuery() throws InterruptedException {
        // 模拟 60% 概率慢调用（耗时 800ms），40% 概率正常（耗时 100ms）
        int rand  = (int) (Math.random()*10);
        if (rand < 6) {
            Thread.sleep(800);  // 超过 500ms 阈值 → 慢调用
            log.info("慢查询：耗时 800ms");
        } else {
            Thread.sleep(100);  // 不超过 500ms → 正常
            log.info("正常查询：耗时 100ms");
        }
        return Result.success("查询完成");
    }

    @GetMapping("/riskyQuery")
    public Result<String> riskyQuery() {
        log.info("风险查询：可能出错");
        // 50% 概率抛出异常
        if (Math.random() < 0.5) {
            throw new RuntimeException("数据库连接超时（模拟）");
        }
        return Result.success("查询成功");
    }

    @GetMapping("/mixedTest")
    public Result<String> mixedTest() throws InterruptedException {
        // 80% 概率慢调用
        if (Math.random() < 0.8) {
            Thread.sleep(800);  // 慢调用
            log.info("mixedTest 慢调用");
        } else {
            Thread.sleep(50);
            log.info("mixedTest 正常");
        }
        return Result.success("mixedTest 完成");
    }

}