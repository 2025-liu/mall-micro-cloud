package itcast.cloud.mall.services.es.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;

public interface IProductService {
    /**
     * 商品分页查询
     * @param queryDTO
     * @return
     */
    IPage page(ProductQueryDTO queryDTO);
}
