package itcast.cloud.mall.services.test.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.product.ProductFeignClient;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;
import itcast.cloud.mall.api.user.ShippingAddressFeignClient;
import itcast.cloud.mall.api.user.dto.ShippingAddressDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.test.service.IFeignService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * @author Yjson
 * @date 2026/7/14 9:00
 */
@Service
public class FeignServiceImpl implements IFeignService {

    @Autowired
    private ShippingAddressFeignClient shippingAddressFeignClient;

    @Autowired
    private ProductFeignClient productFeignClient;

    @Override
    public List<ShippingAddressDTO> listAddressByUserId(String userId) {
        Result<List<ShippingAddressDTO>> result = shippingAddressFeignClient.listByUserId(userId);
        if (result == null || result.getData() == null) {
            return Collections.emptyList();
        }
        // result.getData() 运行时是 ArrayList<LinkedHashMap>，需要 JSON 转换
        return JsonUtils.toList(JsonUtils.toJson(result.getData()), ShippingAddressDTO.class);
    }

    @Override
    public Result<Page<ProductDTO>> page(ProductQueryDTO queryDTO) {
        return productFeignClient.page(queryDTO);
    }

    @Override
    public Result<ProductDetailDTO> getBySpuId(Long spuId) {
        return productFeignClient.getBySpuId(spuId);
    }
}