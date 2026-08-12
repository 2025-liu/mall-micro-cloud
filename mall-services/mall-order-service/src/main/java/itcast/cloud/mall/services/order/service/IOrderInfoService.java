package itcast.cloud.mall.services.order.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.order.dto.OrderDTO;
import itcast.cloud.mall.api.order.dto.OrderQueryDTO;
import itcast.cloud.mall.services.order.domain.entity.OrderInfo;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.Map;

/**
 * <p>
 * 订单表 服务类
 * </p>
 *
 * @author Yjson
 * @since 2026-07-25
 */
public interface IOrderInfoService extends IService<OrderInfo> {

    /**
     * 按条件分页查询订单
     * @param query
     */
    Page<OrderDTO> page(OrderQueryDTO query);

    /**
     * 获取订单状态
     * @param orderId
     */
    int getOrderStatus(String orderId);

}
