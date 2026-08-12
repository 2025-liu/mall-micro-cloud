package itcast.cloud.mall.services.consumer.handler;

import com.alibaba.fastjson2.JSON;
import itcast.cloud.mall.api.cart.CartFeignClient;
import itcast.cloud.mall.common.constant.ResultCodeEnum;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.common.util.MqHeaderUtil;
import itcast.cloud.mall.common.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

@Slf4j
@Component
public class DeleteCartHandler {
    @Autowired
    private CartFeignClient cartFeignClient;
    @Autowired
    private MqHeaderUtil mqHeaderUtil;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    @Bean
    public Consumer<Message<String>> deleteCartInput() {
        return message -> {
            // 1. 获取消息
            // 1.1 获取RocketMQ事务ID，用于幂等判断
            String key = (String) message.getHeaders().get("TRANSACTION_ID");
            String lockKey = "que:lock:" + key;
            //  获取消息体
            String bodyStr = message.getPayload();
//            List<String> cartIdList = JSON.parseArray(bodyStr, String.class);
            // 解析消息体
            List<String> cartIdList;
            try{
                // 尝试按 JSON 数组解析
                cartIdList = JSON.parseArray(bodyStr, String.class);
            }catch (Exception e){
                // 兼容：如果消息体是单个字符串（如 "2074671187329691600-21"），
                // 说明发送端传的是单条数据的字符串，直接包装成单元素列表
                log.warn("消息体不是JSON数组格式，尝试按单字符串处理: {}", bodyStr);                // 抛出异常触发重试，但用更明确的错误信息
                cartIdList = Collections.singletonList(bodyStr);
            }
            // 2. 幂等校验
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", 30, TimeUnit.SECONDS);
            if(!Boolean.TRUE.equals(acquired)){
               return;
            }
            // 3. 删除购物车
            try {

                // 3.1 恢复Web请求上下文，解决Feign RequestAttributes null
                String headerJson = (String) message.getHeaders().get("MQ_HTTP_HEADER");
                Map<String, Object> headerMap = JSON.parseObject(headerJson);
                mqHeaderUtil.buildMockRequestContext(headerMap);
                // 3.2 远程调用删除购物车（
                Result result = cartFeignClient.removeCart(cartIdList);
                if (!ResultCodeEnum.SUCCESS.getCode().equals(result.getCode())) {
                    throw new BusinessException(result.getCode(), result.getMsg());
                }
            } catch (Exception e) {
                // 抛出异常触发Stream自动重试，达到max-attempts进入死信
                throw new RuntimeException("消费删除购物车消息异常", e);
            } finally {
                // 必须清理ThreadLocal，线程池复用防串上下文
                mqHeaderUtil.clearContext();
            }
        };
    }
}
