package itcast.cloud.mall.services.order.controller;

import itcast.cloud.mall.api.pay.dto.OrderInfoUpdateDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.order.domain.entity.OrderInfo;
import itcast.cloud.mall.services.order.service.IOrderInfoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 订单表 前端控制器
 * </p>
 *
 * @author Yjson
 * @since 2026-07-25
 */
@RestController
@RequestMapping("/orderInfo")
public class OrderInfoController {

    @Autowired
    private IOrderInfoService orderInfoService;
    /**
     * 修改订单
     * @param orderInfoUpdateDTO
     * @return
     */
    @PutMapping("/update")
    public Result update(@RequestBody OrderInfoUpdateDTO orderInfoUpdateDTO){
        // 转换
        OrderInfo orderInfo = JsonUtils.toObj(JsonUtils.toJson(orderInfoUpdateDTO), OrderInfo.class);
        // 修改
        orderInfoService.updateById(orderInfo);
        return Result.success();
    }

    /**
     * 获取订单状态
     * @param orderId
     * @return
     */
    @GetMapping("/getOrderStatus/{orderId}")
    public int getOrderStatus(@PathVariable String orderId){
        return orderInfoService.getOrderStatus(orderId);
    }


}
