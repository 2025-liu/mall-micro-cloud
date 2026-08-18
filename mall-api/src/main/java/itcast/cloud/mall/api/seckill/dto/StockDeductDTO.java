package itcast.cloud.mall.api.seckill.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class StockDeductDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Integer activityId;
    private Long skuId;
    private Integer quantity = 1;
}
