package itcast.cloud.mall.api.cart.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * @author Yjson
 * @date 2026/7/24 15:15
 */
@Data
public class CartCreateDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private String id; // 编号

    private String userId; // 用户ID

    private String skuName; // 商品名称

    private Double price; // 价格

    private String image; // 图片

    private String skuId; // 商品ID

    private Integer quantity; // 数量

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime; // 创建时间
}

