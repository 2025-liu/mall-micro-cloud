package itcast.cloud.mall.api.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

@Schema(description = "商品详情返回对象")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ProductDetailDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    /** SPU名称 */
    @Schema(description = "SPU名称")
    private String spuName;

    /** 属性：{颜色=[陶瓷黑, 透明版], 容量=[8GB+128GB, 12GB+256GB]} */
    @Schema(description = "属性集合，如：{颜色=[陶瓷黑, 透明版], 容量=[8GB+128GB, 12GB+256GB]}")
    private Map<String, List<String>> attrMap;

    /** 商品列表 */
    @Schema(description = "商品SKU列表")
    private List<ProductDTO> productDTOs;
}
