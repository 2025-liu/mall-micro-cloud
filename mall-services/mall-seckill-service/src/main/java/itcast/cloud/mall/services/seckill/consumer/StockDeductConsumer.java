package itcast.cloud.mall.services.seckill.consumer;

import itcast.cloud.mall.api.seckill.dto.StockDeductMessageDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.seckill.service.ISeckillStockFlowService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * @author Yjson
 * @date 2026/8/18 16:00
 */
@Slf4j
@Component
public class StockDeductConsumer {

    @Autowired
    private ISeckillStockFlowService seckillStockFlowService;

    @Autowired
    private RedisTemplate<String,Object> redisTemplate;

    @Bean
    public Consumer<Message<String>> stockDeductInput() {
        return message -> {
            // 1. 解析消息
            String body = message.getPayload();
            StockDeductMessageDTO dto = JsonUtils.toObj(body, StockDeductMessageDTO.class);

            // 2. 幂等校验（基于 transcationId , 30s 窗口足够覆盖重试）
            String lockKey = "que:lock:stock:"+dto.getTransactionId();
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", 30, TimeUnit.SECONDS);
            if(!Boolean.TRUE.equals(acquired)){
                log.debug("重复消息跳过: {}", dto.getTransactionId());
                return;
            }

            // 3. 写入流水 + 同步库存 + 更新状态（单事务，见 Service层）
            seckillStockFlowService.recordStockFlow(dto);
            log.info("库存同步完成：activityId={}, skuId={}, afterStock={}",
                    dto.getActivityId(), dto.getSkuId(), dto.getAfterStock());
        };

    }

}

