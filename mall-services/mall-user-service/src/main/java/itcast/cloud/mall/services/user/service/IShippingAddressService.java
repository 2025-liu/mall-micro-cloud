package itcast.cloud.mall.services.user.service;

import itcast.cloud.mall.api.user.dto.ShippingAddressDTO;
import itcast.cloud.mall.services.user.domain.entity.ShippingAddress;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 * 用户收货地址表 服务类
 * </p>
 *
 * @author Yjson
 * @since 2026-07-08
 */
public interface IShippingAddressService extends IService<ShippingAddress> {
    /**
     * 获取用户收货地址列表
     */
    List<ShippingAddressDTO> listByUserId(String userId);
}
