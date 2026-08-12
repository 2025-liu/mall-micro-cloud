package itcast.cloud.mall.services.pay.service.impl;

import com.alibaba.fastjson2.JSON;
import itcast.cloud.mall.api.pay.dto.OrderInfoUpdateDTO;
import itcast.cloud.mall.common.util.MqHeaderUtil;
import itcast.cloud.mall.services.pay.service.IMessageSendService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class MessageSendServiceImpl implements IMessageSendService {
    public static final String UPDATE_ORDER_CHANNEL = "updateOrderOutput-out-0";
    @Autowired
    private StreamBridge streamBridge;
    @Autowired
    private MqHeaderUtil mqHeaderUtil;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Override
    public void sendUpdateStatusMsg(String orderId, String tradeNo) {
        // 1. 获取当前Web请求头，存入消息透传给消费端Feign
        Map<String, String> httpHeaders = mqHeaderUtil.extractHttpHeaders();
        String mqHhttpHeadrs = JSON.toJSONString(httpHeaders);
        // 2. 构建消息体
        OrderInfoUpdateDTO orderInfoUpdateDTO = new OrderInfoUpdateDTO();
        orderInfoUpdateDTO.setOrderId(orderId);
        orderInfoUpdateDTO.setStatus(1); // 待发货
        orderInfoUpdateDTO.setPayType(1); // 支付方式：支付宝
        orderInfoUpdateDTO.setPaymentTime(LocalDateTime.now()); // 支付时间
        orderInfoUpdateDTO.setTransactionId(tradeNo); // 支付宝交易流水号
        String body = JSON.toJSONString(orderInfoUpdateDTO);
        // 3. 构建事务消息，把header存入消息头
        Message message = MessageBuilder
                .withPayload(body)
                .setHeader("MQ_HTTP_HEADER", mqHhttpHeadrs)
                .setHeader("TRANSACTION_ID", orderId)
                .build();

        // 4. 发送消息
        String lockKey = "req:lock:" + orderId;
        if(redisTemplate.opsForValue().setIfAbsent(lockKey,"1",30, TimeUnit.SECONDS)){
            streamBridge.send(UPDATE_ORDER_CHANNEL,message);
        }
    }

    // 在 sendUpdateStatusMsg 末尾追加
    public void sendOrderRecoveryMsg(String orderId) {
        String lockKey = "recovery:lock:" + orderId;
        if (redisTemplate.opsForValue().setIfAbsent(lockKey, "1", 30, TimeUnit.SECONDS)) {
            Message message = MessageBuilder
                    .withPayload(orderId)
                    .setHeader("TRANSACTION_ID", orderId)
                    .setHeader("DELAY", 6)  // 2 分钟后投递
                    .build();
            streamBridge.send("orderRecovery-out-0", message);
        }
    }


}
