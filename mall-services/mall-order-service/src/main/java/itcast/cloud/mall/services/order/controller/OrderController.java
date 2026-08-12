package itcast.cloud.mall.services.order.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.order.dto.OrderCreateDTO;
import itcast.cloud.mall.api.order.dto.OrderDTO;
import itcast.cloud.mall.api.order.dto.OrderQueryDTO;
import itcast.cloud.mall.api.pay.dto.PayCreateDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.order.domain.entity.OrderItems;
import itcast.cloud.mall.services.order.service.IOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * @author Yjson
 * @date 2026/7/25 16:09
 */
@Tag(name = "订单服务")
@RestController
@RequestMapping("/order")
public class OrderController {
    @Autowired
    private IOrderService orderService;

    @Operation(summary = "创建订单")
    @PostMapping("/create")
    public Result<PayCreateDTO> create(@RequestBody OrderCreateDTO orderCreateDTO) throws Exception {
        PayCreateDTO payCreateDTO = orderService.create(orderCreateDTO);
        return Result.success(payCreateDTO);
    }

    @Operation(summary = "分页查询订单")
    @GetMapping("/page")
    public Result<Page<OrderDTO>> page(OrderQueryDTO query) {
        return Result.success(orderService.page(query));
    }

    @Operation(summary = "删除订单")
    @DeleteMapping("/remove/{orderId}")
    public Result removeById(@PathVariable Long orderId) {
        orderService.removeById(orderId);
        return Result.success();
    }


}
