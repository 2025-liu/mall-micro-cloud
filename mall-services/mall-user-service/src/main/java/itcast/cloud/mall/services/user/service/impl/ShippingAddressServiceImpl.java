package itcast.cloud.mall.services.user.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper;
import itcast.cloud.mall.api.user.dto.ShippingAddressDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.user.domain.entity.ShippingAddress;
import itcast.cloud.mall.services.user.mapper.ShippingAddressMapper;
import itcast.cloud.mall.services.user.service.IShippingAddressService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 * 用户收货地址表 服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-07-08
 */
@Service
public class ShippingAddressServiceImpl extends ServiceImpl<ShippingAddressMapper, ShippingAddress> implements IShippingAddressService {

    /**
     * 获取用户收货地址列表
     *
     * @param userId
     */
    @Override
    public List<ShippingAddressDTO> listByUserId(String userId) {
        // 创建条件构造器
        LambdaQueryChainWrapper<ShippingAddress> query = new LambdaQueryChainWrapper<>(getBaseMapper());
        List<ShippingAddress> list = query.eq(ShippingAddress::getUserId, userId).list();
        // 返回DTO列表
        List<ShippingAddressDTO> dtos = JsonUtils.toList(JsonUtils.toJson(list), ShippingAddressDTO.class);
        return dtos;
    }

    /**
     * 重写添加或修改用户地址的方法
     */
    @Override
    public boolean saveOrUpdate(ShippingAddress entity) {
        // 修改默认地址
        if(entity.getDefaultStatus() == 1){
            // 创建条件构造器
            LambdaUpdateChainWrapper<ShippingAddress> update = new LambdaUpdateChainWrapper<>(getBaseMapper());
            // 清除默认地址
            update.eq(ShippingAddress::getUserId, entity.getUserId())
                    .set(ShippingAddress::getDefaultStatus,0)
                    .update();
        }
        return super.saveOrUpdate(entity);
    }
}
