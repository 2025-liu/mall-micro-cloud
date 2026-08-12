package itcast.cloud.mall.services.consumer.handler;

import com.alibaba.fastjson2.JSON;
import itcast.cloud.mall.api.order.OrderFeignClient;
import itcast.cloud.mall.api.order.OrderInfoFeignClient;
import itcast.cloud.mall.api.pay.AlipayFeignClient;
import itcast.cloud.mall.api.pay.dto.OrderInfoUpdateDTO;
import itcast.cloud.mall.common.constant.ResultCodeEnum;
import itcast.cloud.mall.common.constant.TradeEnum;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.common.util.MqHeaderUtil;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

@Component
public class OrderPaymentCallbackVerifyHandler {
    @Autowired
    private OrderInfoFeignClient orderInfoFeignClient;
    @Autowired
    private OrderFeignClient orderFeignClient;
    @Autowired
    private AlipayFeignClient alipayFeignClient;
    @Autowired
    private MqHeaderUtil mqHeaderUtil;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    @Bean
    public Consumer<Message<String>> checkOrderInput() {
        return message -> {
            // 1. 获取消息
            // 1.1 获取RocketMQ事务ID，用于幂等判断
            String key = (String) message.getHeaders().get("TRANSACTION_ID");
            String lockKey = "que:lock:" + key;
            // 1.2 获取消息体
            String orderId = message.getPayload();
            // 2. 幂等校验
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", 30, TimeUnit.SECONDS);
            if(!Boolean.TRUE.equals(acquired)){
               return;
            }
            // 3. 查询订单状态
            try {
                // 3.1 恢复Web请求上下文，解决Feign RequestAttributes null
                String headerJson = (String) message.getHeaders().get("MQ_HTTP_HEADER");
                Map<String, Object> headerMap = JSON.parseObject(headerJson);
                mqHeaderUtil.buildMockRequestContext(headerMap);
                // 3.2 远程调用查询订单状态
                Result result = orderInfoFeignClient.getOrderStatus(orderId);
                if (!ResultCodeEnum.SUCCESS.getCode().equals(result.getCode())) {
                    throw new BusinessException(result.getCode(), result.getMsg());
                }
                // 3.3 判断订单状态
                Integer orderStatus = (Integer) result.getData();
                if (orderStatus > 0) {
                    return;
                }
                // 3.4 发起支付回查
                Result paymentResult = alipayFeignClient.queryPaymentResult(orderId);
                if (!ResultCodeEnum.SUCCESS.getCode().equals(paymentResult.getCode())) {
                    throw new BusinessException(paymentResult.getCode(), paymentResult.getMsg());
                }
                // 3.5 回查成功修改订单状态，否则删除订单
                if(TradeEnum.TRADE_SUCCESS.name().equals(paymentResult.getData())){
                    // 直接使用 MQ 消息体中的完整 OrderInfoUpdateDTO（含 transactionId、payType、paymentTime）
//                    OrderInfoUpdateDTO updateDTO = JSON.parseObject(message.getPayload(), OrderInfoUpdateDTO.class);
                    // ✅ 正确：直接构造 DTO 更新
                    OrderInfoUpdateDTO updateDTO = new OrderInfoUpdateDTO();
                    updateDTO.setOrderId(orderId);
                    updateDTO.setStatus(1);
                    updateDTO.setPayType(1);
                    updateDTO.setPaymentTime(LocalDateTime.now());
                    orderInfoFeignClient.update(updateDTO);
                }else {
                    orderFeignClient.removeById(Long.parseLong(orderId));
                }

            } catch (Exception e) {
                // 抛出异常触发Stream自动重试，达到max-attempts进入死信
                throw new RuntimeException("消费查询订单消息异常", e);
            } finally {
                // 必须清理ThreadLocal，线程池复用防串上下文
                mqHeaderUtil.clearContext();
            }
        };
    }
}
