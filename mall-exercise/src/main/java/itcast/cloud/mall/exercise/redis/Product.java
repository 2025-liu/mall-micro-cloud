package itcast.cloud.mall.exercise.redis;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.redis.core.RedisHash;
import org.springframework.data.redis.core.index.Indexed;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品实体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@RedisHash(value = "product", timeToLive = 1800) // Redis Hash存储,30分钟过期
public class Product implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    private Long id;

    @Indexed  // 创建索引,支持按名称查询
    private String name;

    private String subTitle;

    private BigDecimal price;

    private Integer stock;

    private Integer status;

    private Long categoryId;

    private String mainImage;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}