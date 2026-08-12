package itcast.cloud.mall.services.order.service.impl;

import itcast.cloud.mall.services.order.domain.entity.OrderItems;
import itcast.cloud.mall.services.order.mapper.OrderItemsMapper;
import itcast.cloud.mall.services.order.service.IOrderItemsService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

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

}
