package itcast.cloud.mall.services.order.service;

import itcast.cloud.mall.api.order.dto.OrderItemsDTO;
import itcast.cloud.mall.services.order.domain.entity.OrderItems;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 * 订单中所包含的商品 服务类
 * </p>
 *
 * @author Yjson
 * @since 2026-07-25
 */
public interface IOrderItemsService extends IService<OrderItems> {
    /**
     * 获取订单明细
     * @param orderId
     */
    List<OrderItemsDTO> listByOrderId(Long orderId);

    /**
     * 按订单ID删除订单明细
     * @param orderId
     */
    void removeByOrderId(Long orderId);

}
