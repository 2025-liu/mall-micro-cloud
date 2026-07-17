package itcast.cloud.mall.api.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

@Schema(description = "商品查询参数对象")
@Data
public class ProductQueryDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 商品名称：模糊查询 */
    @Schema(description = "商品名称（模糊查询）")
    private String productName;

    /** 三级分类：一级、二级、三级类目ID */
    @Schema(description = "三级类目ID (如: 61=手机, 86=平板电视)")
    private Long thirdCategoryId;
    @Schema(description = "二级类目ID (如: 13=手机通讯, 16=大家电)")
    private Long secondCategoryId;
    @Schema(description = "一级类目ID (如: 2=手机, 3=家用电器)")
    private Long firstCategoryId;

    /** 品牌ID */
    @Schema(description = "品牌ID (如: 1=小米, 2=Apple, 3=华为)")
    private Long brandId;

    /** 价格区间 */
    @Schema(description = "最低价格")
    private Double minPrice;
    @Schema(description = "最高价格")
    private Double maxPrice;

    /** 分页 */
    @Schema(description = "页码 (默认1)")
    private Long pageNum;
    @Schema(description = "每页数量 (默认10)")
    private Long pageSize;
}
