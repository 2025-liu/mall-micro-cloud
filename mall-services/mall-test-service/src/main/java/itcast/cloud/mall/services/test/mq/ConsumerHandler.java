package itcast.cloud.mall.services.test.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;

import java.util.Map;
import java.util.function.Consumer;

@Configuration
public class ConsumerHandler {
    @Bean
    public Consumer<Message<String>> testInput() {
        return message -> {
            String payload = message.getPayload();
            Map<String, Object> headers = message.getHeaders();
            System.out.println("收到消息: " + payload + ", 头信息: " + headers);
        };
    }

    @Bean
    public Consumer<Message<String>> testMultipleInputOne() {
        return message -> {
            String payload = message.getPayload();
            Map<String, Object> headers = message.getHeaders();
            System.out.println("消费者1收到消息: " + payload + ", 队列编号: " +headers.get("ROCKET_MQ_QUEUE_ID"));
        };
    }
    @Bean
    public Consumer<Message<String>> testMultipleInputTwo() {
        return message -> {
            String payload = message.getPayload();
            Map<String, Object> headers = message.getHeaders();
            System.out.println("消费者2收到消息: " + payload + ", 队列编号: " +headers.get("ROCKET_MQ_QUEUE_ID"));
        };
    }
    @Bean
    public Consumer<Message<String>> testMultipleInputThree() {
        return message -> {
            String payload = message.getPayload();
            Map<String, Object> headers = message.getHeaders();
            System.out.println("消费者3收到消息: " + payload + ", 队列编号: " +headers.get("ROCKET_MQ_QUEUE_ID"));
        };
    }

}
