package itcast.cloud.mall.services.consumer.handler;

import itcast.cloud.mall.api.order.OrderInfoFeignClient;
import itcast.cloud.mall.api.pay.dto.OrderInfoUpdateDTO;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * @author Yjson
 * @date 2026/8/11 13:01
 */
@Component
public class OrderRecoveryHandler {
    @Autowired
    private OrderInfoFeignClient orderInfoFeignClient;
    @Autowired
    private RedisTemplate<String,Object> redisTemplate;

    @Bean
    public Consumer<Message<String>> orderRecoveryInput(){
        return message->{
            String orderId = message.getPayload();
            String lockKey = "que:lock:recovery:" + orderId;
            if(!Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(lockKey,"1",30, TimeUnit.SECONDS))){
                return;
            }
            // 查看订单状态
            Result result = orderInfoFeignClient.getOrderStatus(orderId);
            Integer status = (Integer)result.getData();
            if(status!=null && status == 0){
                // 修复为已支付
                OrderInfoUpdateDTO dto = new OrderInfoUpdateDTO();
                dto.setOrderId(orderId);
                dto.setStatus(1);
                orderInfoFeignClient.update(dto);
            }
        };
    }

}
