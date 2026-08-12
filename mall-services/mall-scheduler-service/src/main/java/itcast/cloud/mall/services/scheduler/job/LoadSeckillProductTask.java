package itcast.cloud.mall.services.scheduler.job;

import itcast.cloud.mall.api.seckill.SeckilProductFeignClient;
import lombok.extern.slf4j.Slf4j;
import org.apache.shardingsphere.elasticjob.api.ShardingContext;
import org.apache.shardingsphere.elasticjob.simple.job.SimpleJob;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Yjson
 * @date 2026/8/12 15:39
 */
@Component
@Slf4j
public class LoadSeckillProductTask implements SimpleJob {
    @Autowired
    private SeckilProductFeignClient seckilProductFeignClient;


    @Override
    public void execute(ShardingContext shardingContext) {
        // 1.调用商品服务，获取1今天要秒杀的商品
        log.info("开始加载秒杀商品");
        seckilProductFeignClient.listTodaySeckillGoods();
        log.info("加载秒杀商品完成");
        // 2.生成静态页面
        log.info("开始生成静态页面");
        try {
            seckilProductFeignClient.generateHtml();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        log.info("生成静态页面完成");
        // 3. 加载商品库存缓存
        log.info("开始加载商品库存缓存");
        seckilProductFeignClient.loadStockCache();
        log.info("加载商品库存缓存完成");
    }
}
