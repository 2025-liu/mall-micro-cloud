package itcast.cloud.mall.services.scheduler.job;

import itcast.cloud.mall.api.pay.AlipayFeignClient;
import org.apache.shardingsphere.elasticjob.api.ShardingContext;
import org.apache.shardingsphere.elasticjob.simple.job.SimpleJob;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class PayCheckTask implements SimpleJob {

    @Autowired
    private AlipayFeignClient alipayFeignClient;

    @Override
    public void execute(ShardingContext shardingContext) {

        String orderId = "";

        try {
            alipayFeignClient.queryPaymentResult(orderId);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        System.out.println("执行静态定时任务时间: " + LocalDateTime.now());
    }
}
