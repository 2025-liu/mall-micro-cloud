package itcast.cloud.mall.services.seckill.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("seckill_stock_flow")
public class SeckillStockFlow implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Integer activityId;
    private String skuId;
    private Integer quantity;
    private Integer beforeStock;
    private Integer afterStock;
    private Integer status;          // 0-待同步 1-已同步 2-同步失败
    private String orderId;
    private String transactionId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}