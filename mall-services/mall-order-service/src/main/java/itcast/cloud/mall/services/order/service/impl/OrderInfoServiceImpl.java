package itcast.cloud.mall.services.order.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.order.dto.OrderDTO;
import itcast.cloud.mall.api.order.dto.OrderQueryDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.order.domain.entity.OrderInfo;
import itcast.cloud.mall.services.order.mapper.OrderInfoMapper;
import itcast.cloud.mall.services.order.service.IOrderInfoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 * 订单表 服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-07-25
 */
@Service
public class OrderInfoServiceImpl extends ServiceImpl<OrderInfoMapper, OrderInfo> implements IOrderInfoService {


    /**
     * 按条件分页查询订单
     *
     * @param query
     */
    @Override
    public Page<OrderDTO> page(OrderQueryDTO query) {
        // 使用 LambdaQueryWrapper 而非 LambdaQueryChainWrapper
        // 原因：LambdaQueryChainWrapper 的 getSqlFirst() 方法会抛出异常，
        // 导致 MyBatis-Plus 分页拦截器 OGNL 表达式求值失败
        LambdaQueryWrapper<OrderInfo> queryWrapper = new LambdaQueryWrapper<OrderInfo>()
                .eq(query.getUserId() != null, OrderInfo::getUserId, query.getUserId())
                .eq(query.getStatus() != null, OrderInfo::getStatus, query.getStatus())
                .orderByDesc(OrderInfo::getCreateTime)
                .select(OrderInfo::getOrderId, OrderInfo::getCreateTime, OrderInfo::getTotalAmount);
        // 分页查询
        Page<OrderInfo> page = new Page<>(query.getPageNum(), query.getPageSize());
        baseMapper.selectPage(page, queryWrapper);
        // 将 OrderInfo 实体转为 OrderDTO
        List<OrderDTO> records = JsonUtils.toList(JsonUtils.toJson(page.getRecords()), OrderDTO.class);
        Page<OrderDTO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(records);
        return result;
    }

    @Override
    public int getOrderStatus(String orderId) {
        OrderInfo orderInfo = this.getById(orderId);
        if (orderInfo != null){
            return orderInfo.getStatus();
        }
        return 0;
    }

}
