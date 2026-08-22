package itcast.cloud.mall.api.aisearch.dto;

import itcast.cloud.mall.api.product.dto.ProductDTO;
import lombok.Data;

import java.util.List;

@Data
public class ProductRecommendDTO {
    private String summary;
    private List<ProductDTO> productList;
    private List<String> reason;
}
