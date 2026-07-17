package itcast.cloud.mall.services.test.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;
import itcast.cloud.mall.api.user.dto.ShippingAddressDTO;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.SpringQueryMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

public interface IFeignService {
    /**
     * 根据用户ID获取用户收货地址
     */
    List<ShippingAddressDTO> listAddressByUserId(String userId);

    Result<Page<ProductDTO>> page(ProductQueryDTO queryDTO);

    Result<ProductDetailDTO> getBySpuId(Long spuId);
}