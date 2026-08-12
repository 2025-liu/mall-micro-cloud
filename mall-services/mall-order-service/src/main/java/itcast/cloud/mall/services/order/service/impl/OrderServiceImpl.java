package itcast.cloud.mall.services.order.service.impl;

import com.baomidou.mybatisplus.core.toolkit.BeanUtils;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.util.BeanUtil;
import io.seata.spring.annotation.GlobalTransactional;
import itcast.cloud.mall.api.cart.CartFeignClient;
import itcast.cloud.mall.api.order.dto.OrderCreateDTO;
import itcast.cloud.mall.api.order.dto.OrderDTO;
import itcast.cloud.mall.api.order.dto.OrderItemsDTO;
import itcast.cloud.mall.api.order.dto.OrderQueryDTO;
import itcast.cloud.mall.api.pay.dto.PayCreateDTO;
import itcast.cloud.mall.api.product.SkuInfoFeignClient;
import itcast.cloud.mall.api.product.dto.DeductStockDTO;
import itcast.cloud.mall.common.constant.ResultCodeEnum;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.order.domain.entity.OrderInfo;
import itcast.cloud.mall.services.order.domain.entity.OrderItems;
import itcast.cloud.mall.services.order.service.IMessageSendService;
import itcast.cloud.mall.services.order.service.IOrderInfoService;
import itcast.cloud.mall.services.order.service.IOrderItemsService;
import itcast.cloud.mall.services.order.service.IOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * @author Yjson
 * @date 2026/7/25 15:26
 */
@Service
@GlobalTransactional
public class OrderServiceImpl implements IOrderService {

    @Autowired
    private IOrderInfoService orderInfoService;
    @Autowired
    private IOrderItemsService orderItemsService;
    @Autowired
    private SkuInfoFeignClient skuInfoFeignClient;
    @Autowired
    private CartFeignClient cartFeignClient;

    @Autowired
    private IMessageSendService messageSendService;


    /**
     * 生成订单
     *
     * @param orderCreateDTO
     * @throws Exception
     */
   /* @Override
    public void create(OrderCreateDTO orderCreateDTO) throws Exception {
        // 1. 分离数据
        // 1.1 订单数据
        OrderInfo orderInfo = JsonUtils.toObj(JsonUtils.toJson(orderCreateDTO), OrderInfo.class);
        // 1.2 订单明细数据
        List<OrderItems> orderItemsList= JsonUtils.toList(JsonUtils.toJson(orderCreateDTO.getOrderItemsList()), OrderItems.class);
        // 1.3 购物车ID集合
        List<String> cartIds = JsonUtils.toList(JsonUtils.toJson(orderCreateDTO.getCartIds()), String.class);
        // 2. 保存订单
        // 2.1 生成订单编号（订单和订单明细编号一致）,基于雪花算法的分布式唯一ID
        String orderId = IdWorker.getIdStr();
        // 2.2 保存订单明细
        // 2.2.1 计算金额和合计金额
        double totalAmount = 0.0;
        for (OrderItems item : orderItemsList) {
            // 计算金额
            double amount = item.getQuantity() * item.getPrice();
            item.setAmount(amount);
            item.setOrderId(orderId);
            // 计算合计金额
            totalAmount += amount;
        }
        // 2.2.2 保存订单明细
        orderItemsService.saveBatch(orderItemsList);
        // 2.3 保存订单
        orderInfo.setOrderId(orderId); // 设置订单编号
        orderInfo.setTotalAmount(totalAmount); // 设置总金额
        orderInfoService.save(orderInfo);
        // 3. 库存扣减
        // 3.1 获取库存扣减数据
        DeductStockDTO deductMap = orderItemsList.stream().collect(
                Collectors.toMap(OrderItems::getSkuId, OrderItems::getQuantity,
                        (a, b) -> a, DeductStockDTO::new)
        );
        // 3.2 批量扣减库存
        Result stockResult = skuInfoFeignClient.deductStock(deductMap);
        if(!stockResult.getCode().equals(ResultCodeEnum.SUCCESS.getCode())){
            throw new BusinessException(stockResult.getCode(),stockResult.getMsg());
        }
        // 4. 删除购物车
        Result cartResult = cartFeignClient.removeCart(cartIds);
        if(!cartResult.getCode().equals(ResultCodeEnum.SUCCESS.getCode())){
            throw new BusinessException(cartResult.getCode(),cartResult.getMsg());
        }

    }*/


    /**
     * 生成订单
     *
     * @param orderCreateDTO
     * @throws Exception
     */
    @Override
    public PayCreateDTO create(OrderCreateDTO orderCreateDTO) throws Exception {
        // 1. 分离数据
        // 1.1 订单数据
        OrderInfo orderInfo = JsonUtils.toObj(JsonUtils.toJson(orderCreateDTO), OrderInfo.class);
        // 1.2 订单明细数据
        List<OrderItems> orderItemsList = JsonUtils.toList(JsonUtils.toJson(orderCreateDTO.getOrderItemsList()), OrderItems.class);
        // 1.3 购物车ID集合
        List<String> cartIds = JsonUtils.toList(JsonUtils.toJson(orderCreateDTO.getCartIds()), String.class);
        // 1. 库存扣减
        // 1.1 获取库存扣减数据
        Map<Long, Integer> deductMap = orderItemsList.stream().collect(
                Collectors.toMap(OrderItems::getSkuId, OrderItems::getQuantity));
        // 1.2 批量扣减库存
        Result stockResult = skuInfoFeignClient.deductStock(JsonUtils.toObj(JsonUtils.toJson(deductMap), DeductStockDTO.class));
        if(!stockResult.getCode().equals(ResultCodeEnum.SUCCESS.getCode())){
            throw new BusinessException(stockResult.getCode(),stockResult.getMsg());
        }
        // 2. 保存订单
        // 2.1 生成订单编号（订单和订单明细编号一致）,基于雪花算法的分布式唯一ID
        String orderId = IdWorker.getIdStr();
        // 2.2 保存订单明细
        // 2.2.1 计算金额和合计金额
        double totalAmount = 0.0;
        for (OrderItems item : orderItemsList) {
            // 计算金额
            double amount = item.getPrice() * item.getQuantity();
            item.setAmount(amount); // 设置金额
            item.setOrderId(orderId); // 设置订单编号
            // 计算合计金额
            totalAmount += amount;
        }
        // 2.2.2 保存订单明细
        orderItemsService.saveBatch(orderItemsList);
        // 2.3 保存订单
        orderInfo.setOrderId(orderId);// 设置订单编号
        orderInfo.setTotalAmount(totalAmount);// 设置总金额
        orderInfoService.save(orderInfo);
        //3.删除购物车
        messageSendService.sendDeleteCartMsg(orderId,cartIds);
        //4.发送回查消息
        messageSendService.sendOrderCheckMsg(orderInfo.getUserId(), orderId);
        // 5. 创建支付数据
        PayCreateDTO payCreateDTO = createPayCreateDTO(orderId, orderItemsList);
        return payCreateDTO;
    }

    /**
     * 分页查询订单
     *
     * @param query
     * @return
     */
    @Override
    public Page<OrderDTO> page(OrderQueryDTO query) {
        // 获取订单集合
        Page<OrderDTO> result = orderInfoService.page(query);
        List<OrderDTO> orderList = result.getRecords();
        // 封装订单中订单明细
        List<OrderDTO> records = orderList.stream().map(order -> {
            // 获取订单明细
            List<OrderItemsDTO> orderItems = orderItemsService.listByOrderId(order.getOrderId());
            order.setOrderItemsList(orderItems);
            return order;
        }).collect(Collectors.toList());
        // 封装数据
        result.setRecords(records);
        return result;
    }

    /**
     * 创建支付数据
     * @param orderId
     * @param orderItemsList
     * @return
     */
    private PayCreateDTO createPayCreateDTO(String orderId, List<OrderItems> orderItemsList) {
        PayCreateDTO payCreateDTO = new PayCreateDTO();
        payCreateDTO.setOrderId(orderId);
        StringBuffer body = new StringBuffer();
        double totalAmount = 0.0;
        for(OrderItems item : orderItemsList){
            body.append(item.getSkuName() + "\t" + item.getQuantity() + "\t" + item.getPrice() + "\n");
            totalAmount += item.getAmount();
        }
        payCreateDTO.setBody(body.toString());
        payCreateDTO.setSubject("PC订单支付");
        payCreateDTO.setTotalAmount(totalAmount);
        return payCreateDTO;
    }

    @Override
    public void removeById(Long orderId) {
        OrderInfo orderInfo = orderInfoService.getById(orderId);
        orderInfoService.removeById(orderId);
        orderItemsService.removeByOrderId(orderId);

        // 4. 发送回查消息
        messageSendService.sendOrderCheckMsg(orderInfo.getUserId(), String.valueOf(orderId));

    }


}
