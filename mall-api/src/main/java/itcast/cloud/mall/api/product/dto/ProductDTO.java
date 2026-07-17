package itcast.cloud.mall.api.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

@Schema(description = "商品返回对象")
@Data
public class ProductDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 商品ID */
    @Schema(description = "商品ID")
    private Long id;

    /** SPU ID */
    @Schema(description = "SPU ID")
    private Long spuId;

    /** 商品名称 */
    @Schema(description = "商品名称")
    private String skuName;

    /** 价格 */
    @Schema(description = "价格")
    private Double price;

    /** 默认图片 */
    @Schema(description = "默认图片")
    private String skuDefaultImg;

    /** 图片列表 */
    @Schema(description = "图片列表")
    private String images;

    /** 商品属性 */
    @Schema(description = "商品属性")
    private String skuAttribute;
}
