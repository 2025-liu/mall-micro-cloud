package itcast.cloud.mall.api.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

@Schema(description = "品牌返回对象")
@Data
public class BrandDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    /**
     * 品牌ID
     */
    @Schema(description = "品牌ID")
    private Integer id;

    /**
     * 品牌名称
     */
    @Schema(description = "品牌名称")
    private String name;

    /**
     * 品牌logo
     */
    @Schema(description = "品牌logo")
    private String logo;
}
