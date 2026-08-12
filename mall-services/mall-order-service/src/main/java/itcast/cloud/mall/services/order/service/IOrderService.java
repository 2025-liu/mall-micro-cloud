package itcast.cloud.mall.services.order.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.order.dto.OrderCreateDTO;
import itcast.cloud.mall.api.order.dto.OrderDTO;
import itcast.cloud.mall.api.order.dto.OrderQueryDTO;
import itcast.cloud.mall.api.pay.dto.PayCreateDTO;

public interface IOrderService {
    /**
     * 生成订单
     * @param orderCreateDTO
     * @throws Exception
     */
    PayCreateDTO create(OrderCreateDTO orderCreateDTO) throws Exception;

    /**
     * 分页查询订单
     * @param query
     * @return
     */
    Page<OrderDTO> page(OrderQueryDTO query);

    /**
     * 按订单ID删除订单
     * @param orderId
     * @return
     */
    void removeById(Long orderId);

}