package itcast.cloud.mall.services.order.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper;
import itcast.cloud.mall.api.order.dto.OrderItemsDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.order.domain.entity.OrderItems;
import itcast.cloud.mall.services.order.mapper.OrderItemsMapper;
import itcast.cloud.mall.services.order.service.IOrderItemsService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 * 订单中所包含的商品 服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-07-25
 */
@Service
public class OrderItemsServiceImpl extends ServiceImpl<OrderItemsMapper, OrderItems> implements IOrderItemsService {

    /**
     * 获取订单明细
     *
     * @param orderId
     */
    @Override
    public List<OrderItemsDTO> listByOrderId(Long orderId) {
        LambdaQueryChainWrapper<OrderItems> queryChainWrapper = new LambdaQueryChainWrapper(baseMapper);
        List<OrderItems> list = queryChainWrapper.eq(OrderItems::getOrderId, orderId)
                .select(OrderItems::getSkuName, OrderItems::getImage, OrderItems::getPrice, OrderItems::getQuantity).list();
        // 转换为DTO
        return JsonUtils.toList(JsonUtils.toJson(list), OrderItemsDTO.class);
    }

    @Override
    public void removeByOrderId(Long orderId) {
        LambdaUpdateChainWrapper<OrderItems> updateChainWrapper =
                new LambdaUpdateChainWrapper<>(baseMapper);
        updateChainWrapper.eq(OrderItems::getOrderId,orderId).remove();
    }

}
