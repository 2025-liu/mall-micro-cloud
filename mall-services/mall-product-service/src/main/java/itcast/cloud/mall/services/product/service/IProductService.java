package itcast.cloud.mall.services.product.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;

/**
 * @author Yjson
 * @date 2026/6/15 15:24
 */
public interface IProductService {
    /**
     * 分页查询商品
     * @param queryDTO 查询参数
     */
    IPage<ProductDTO> page(ProductQueryDTO queryDTO);

    /**
     * 获取商品详情
     * @param spuId SPUID
     */
    ProductDetailDTO getBySpuId(Long spuId);
}
