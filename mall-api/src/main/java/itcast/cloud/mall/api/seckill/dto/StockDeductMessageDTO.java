package itcast.cloud.mall.api.seckill.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 库存扣减消息 DTO（发送到 MQ）
 */
@Data
public class StockDeductMessageDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Integer activityId;          // 活动ID
    private Long skuId;                  // 商品SKU ID
    private Integer quantity;            // 扣减数量
    private Integer beforeStock;         // 扣减前库存
    private Integer afterStock;          // 扣减后库存
    private String transactionId;        // 分布式事务ID（幂等 key）
    private LocalDateTime deductTime;    // 扣减时间
}