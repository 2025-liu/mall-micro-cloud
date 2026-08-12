package itcast.cloud.mall.services.order.service.impl;

import com.alibaba.fastjson.JSON;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.common.util.MqHeaderUtil;
import itcast.cloud.mall.services.order.service.IMessageSendService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * @author Yjson
 * @date 2026/7/30 14:29
 */
@Service
public class MessageSendServiceImpl implements IMessageSendService {

    public static final String DELETE_CART_CHANNEL = "deleteCart-out-0";
    @Autowired
    private StreamBridge streamBridge;

    @Autowired
    private MqHeaderUtil mqHeaderUtil;

    /**
     * 发送删除购物车事务消息
     *
     * @param transactionId 事务ID
     * @param cartIds       待删除购物车ID集合
     */
    @Override
    public void sendDeleteCartMsg(String transactionId, List<String> cartIds) {
        // 1. 安全检测
        if(cartIds == null || cartIds.isEmpty()){
            return;
        }
        // 2. 获取当前Web请求头，存入消息透传给消费端Feign
        Map<String, String> httpHeaders = mqHeaderUtil.extractHttpHeaders();
        String mqHttpHeaders = JSON.toJSONString(httpHeaders);
//        String body = JSON.toJSONString(cartIds); √
//        String body = JsonUtils.toObj(JsonUtils.toJson(cartIds), String.class); x
        String body = JsonUtils.toJson(cartIds);

        // 3. 构建事务消息，把header存入消息properties
        Message message = MessageBuilder
                .withPayload(body)
                .setHeader("MQ_HTTP_HEADER", mqHttpHeaders)
                .setHeader("TRANSACTION_ID", transactionId)
                .build();

        // 4. 发送消息
        streamBridge.send(DELETE_CART_CHANNEL,message);
    }


    public static final String ORDER_CHECK_CHANNEL = "checkOrder-out-0";
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;


    @Override
    public void sendOrderCheckMsg(Long userId, String orderId) {
        // 1. 获取当前Web请求头，存入消息透传给消费端Feign
        Map<String, String> httpHeaders = mqHeaderUtil.extractHttpHeaders();
        String mqHhttpHeadrs = JSON.toJSONString(httpHeaders);
        String transactionId = orderId + "_" + userId;
        // 2. 构建事务消息，把header存入消息头
        Message message = MessageBuilder
                .withPayload(orderId)
                .setHeader("MQ_HTTP_HEADER", mqHhttpHeadrs)
                .setHeader("TRANSACTION_ID", transactionId)
                .setHeader("DELAY", 4)
                .build();
        // 3. 发送消息
        String lockKey = "req:lock:" + transactionId;
        if(redisTemplate.opsForValue().setIfAbsent(lockKey,"1",30, TimeUnit.SECONDS)){
            streamBridge.send(ORDER_CHECK_CHANNEL,message);
        }
    }

}
