# 订单模块实战指南

> 基于Spring Boot 3.3.2 + MyBatis-Plus 的电商订单系统设计与实现

---

## 模块概述

订单模块是电商系统的核心交易模块，涉及商品下单、支付、发货、退款、评价等完整生命周期。订单系统的设计直接关系到业务的准确性和用户体验。

### 订单核心业务流程图

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                              订单核心业务流程                                  │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│   购物车结算                                                               │
│        │                                                                    │
│        ▼                                                                    │
│  ┌───────────┐    ┌───────────┐    ┌───────────┐    ┌───────────┐         │
│  │  确认订单  │───▶│  提交订单  │───▶│  支付订单  │───▶│  发货处理  │         │
│  └───────────┘    └───────────┘    └───────────┘    └───────────┘         │
│        │               │               │               │                  │
│        ▼               ▼               ▼               ▼                  │
│  ┌───────────┐    ┌───────────┐    ┌───────────┐    ┌───────────┐         │
│  │ 选择地址   │    │ 库存扣减   │    │ 第三方支付  │    │ 物流跟踪   │         │
│  │ 选择优惠   │    │ 生成订单   │    │ 支付回调    │    │ 状态同步   │         │
│  └───────────┘    └───────────┘    └───────────┘    └───────────┘         │
│                                                                             │
│  ┌───────────┐    ┌───────────┐    ┌───────────┐                          │
│  │  确认收货  │───▶│  评价商品  │───▶│  订单完成  │                          │
│  └───────────┘    └───────────┘    └───────────┘                          │
│                                                                             │
│  异常流程：                                                                 │
│  ┌───────────┐    ┌───────────┐    ┌───────────┐                          │
│  │  支付超时  │───▶│  自动取消   │     │  退款申请  │───▶│  退款审核  │       │
│  └───────────┘    └───────────┘    └───────────┘    └───────────┘         │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 订单状态机

```
                    ┌──────────┐
                    │  待支付   │
                    │  (0)     │
                    └────┬─────┘
                         │
              ┌──────────┼──────────┐
              │ 支付成功  │          │ 超时取消
              ▼          │          ▼
        ┌──────────┐     │    ┌──────────┐
        │  已支付   │     │    │  已取消   │
        │  (1)     │     │    │  (6)     │
        └────┬─────┘     │    └──────────┘
             │           │
             ▼           │
        ┌──────────┐     │
        │  已发货   │     │ 用户取消
        │  (2)     │     │ (已支付状态)
        └────┬─────┘     │
             │           │
             ▼           │
        ┌──────────┐     │
        │  已收货   │     │
        │  (3)     │     │
        └────┬─────┘     │
             │           │
    ┌────────┼────────┐  │
    │        │        │  │ 退款申请
    ▼        ▼        ▼  ▼
┌───────┐┌───────┐┌───────┐
│已完成 ││已评价 ││退款中 │
│ (4)   ││ (5)   ││ (7)   │
└───────┘└───────┘└───┬───┘
                      │
             ┌────────┼────────┐
             │        │        │
             ▼        ▼        ▼
        ┌───────┐┌───────┐┌───────┐
        │已退款 ││退款   ││退款   │
        │ (8)   ││驳回   ││部分   │
        └───────┘│ (9)   ││ (10)  │
                 └───────┘└───────┘
```

### 数据库核心表关系

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                           订单数据库表关系                                    │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  ┌──────────────┐         ┌──────────────┐                                  │
│  │  order_info  │────────▶│ order_detail │                                  │
│  │  订单主表     │  1:N    │  订单详情表   │                                  │
│  └──────┬───────┘         └──────────────┘                                  │
│         │                                                                   │
│         │ 1:1                                                              │
│         ▼                                                                   │
│  ┌──────────────┐         ┌──────────────┐                                  │
│  │order_payment │         │order_logistics│                                  │
│  │  支付记录表   │         │  物流信息表   │                                  │
│  └──────────────┘         └──────────────┘                                  │
│                                                                             │
│  ┌──────────────┐         ┌──────────────┐                                  │
│  │order_refund  │         │order_history │                                  │
│  │  退款记录表   │         │  订单历史表   │                                  │
│  └──────────────┘         └──────────────┘                                  │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## 题目列表

| 序号 | 场景分类 | 题目名称 | 难度 |
|------|----------|----------|------|
| 1 | 基础场景 | 订单创建（提交订单） | ⭐⭐ |
| 2 | 基础场景 | 订单确认页数据组装 | ⭐⭐ |
| 3 | 基础场景 | 订单列表查询 | ⭐⭐ |
| 4 | 基础场景 | 订单详情查询 | ⭐⭐ |
| 5 | 基础场景 | 订单取消 | ⭐⭐ |
| 6 | 进阶场景 | 库存扣减与释放 | ⭐⭐⭐ |
| 7 | 进阶场景 | 订单SN编号生成策略 | ⭐⭐⭐ |
| 8 | 进阶场景 | 订单状态机设计与实现 | ⭐⭐⭐⭐ |
| 9 | 进阶场景 | 订单拆分（按店铺） | ⭐⭐⭐ |
| 10 | 进阶场景 | 订单支付超时自动取消 | ⭐⭐⭐⭐ |
| 11 | 复杂场景 | 分布式事务处理 | ⭐⭐⭐⭐⭐ |
| 12 | 复杂场景 | 订单幂等性保证 | ⭐⭐⭐⭐ |
| 13 | 复杂场景 | 订单退款流程 | ⭐⭐⭐⭐ |
| 14 | 复杂场景 | 订单金额计算引擎 | ⭐⭐⭐⭐ |
| 15 | 复杂场景 | 订单异步消息处理 | ⭐⭐⭐⭐ |
| 16 | 异常场景 | 订单超卖检测与恢复 | ⭐⭐⭐⭐⭐ |
| 17 | 异常场景 | 支付回调异常处理 | ⭐⭐⭐⭐ |
| 18 | 优化场景 | 订单查询性能优化 | ⭐⭐⭐ |
| 19 | 优化场景 | 订单号段模式生成 | ⭐⭐⭐ |
| 20 | 扩展场景 | 订单批量导出 | ⭐⭐⭐ |

---

## 题目详解

---

### 题目1：订单创建（提交订单）

#### 📝 用户故事

> 作为一个**用户**，我希望将选中的购物车商品提交为订单，填写收货地址后完成下单。

#### 🎯 业务场景描述

用户在购物车中选择商品后点击结算，进入订单确认页，选择收货地址、支付方式，点击提交订单。

系统需要：
1. 验证用户身份和收货地址
2. 从购物车获取选中商品
3. 再次校验商品库存、价格
4. 计算订单金额（商品总额、运费、优惠）
5. 生成订单并扣减库存
6. 清空购物车中已下单商品
7. 发送订单创建消息

#### 🧠 实现思维链路

```
用户提交订单
        │
        ▼
┌───────────────────┐
│ 1. 参数校验        │
│ 地址ID、支付方式   │
│ 购物车商品列表     │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 2. 获取收货地址    │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 3. 获取购物车数据  │
│ 选中商品列表       │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 4. 库存校验        │
│ 批量锁定库存       │
└───────────────────┘
        │
        ├─ 库存不足 ─▶ 抛出异常，提示用户
        │
        ▼
┌───────────────────┐
│ 5. 价格计算        │
│ 商品总额+运费-优惠 │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 6. 生成订单        │
│ 填充地址、金额     │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 7. 事务处理        │
│ 保存订单+扣库存    │
│ +清购物车          │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 8. 发送消息        │
│ 订单创建通知       │
│ 延迟取消消息       │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 9. 返回订单信息    │
└───────────────────┘
```

#### 🔗 数据流全链路

```
┌──────────────┐   OrderController    OrderService      OrderMapper
│ 用户请求      │        │                │                │
│ 购物车商品    │────────▶                │                │
└──────────────┘        │                │                │
                        ▼                │                │
                 ┌──────────────┐         │                │
                 │ 参数校验      │────────▶                │
                 └──────────────┘         │                │
                                          ▼                │
                                   ┌──────────────┐         │
                                   │ 获取收货地址  │         │
                                   │ (远程调用)    │         │
                                   └──────────────┘         │
                                          │                │
                                          ▼                │
                                   ┌──────────────┐         │
                                   │ 库存校验+扣减 │         │
                                   │ (商品服务)    │         │
                                   └──────────────┘         │
                                          │                │
                                          ▼                │
                                   ┌──────────────┐         │
                                   │ 计算金额      │         │
                                   └──────────────┘         │
                                          │                │
                                          ▼                │
                                   ┌──────────────┐         │
                                   │ 保存订单      │────────▶│
                                   └──────────────┘         │
                                          │                │
                                          ▼                │
                                   ┌──────────────┐         │
                                   │ 清空购物车     │         │
                                   │ 发送MQ消息     │         │
                                   └──────────────┘         │
                                          │                │
                                          ▼                │
                                   返回订单编号              │
```

#### 💻 具体代码实现

<details>
<summary><b>📁 OrderController.java - 订单控制器</b></summary>

```java
package itcast.cloud.mall.services.order.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.order.dto.OrderCreateDTO;
import itcast.cloud.mall.api.order.vo.OrderConfirmVO;
import itcast.cloud.mall.api.order.vo.OrderVO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.order.service.IOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

/**
 * 订单控制器
 * @author Yjson
 * @date 2026/6/17
 */
@Tag(name = "订单模块", description = "订单相关接口")
@RestController
@RequestMapping("/order")
public class OrderController {

    @Autowired
    private IOrderService orderService;

    @Operation(summary = "提交订单", description = "用户提交购物车选中商品生成订单")
    @PostMapping("/submit")
    @PreAuthorize("hasAuthority('user')")
    public Result<OrderVO> submitOrder(
            @Valid @RequestBody OrderCreateDTO createDTO,
            @AuthenticationPrincipal UserDetails userDetails) {

        Long userId = Long.parseLong(userDetails.getUsername());
        OrderVO orderVO = orderService.submitOrder(userId, createDTO);

        return Result.success(orderVO);
    }

    @Operation(summary = "订单确认页", description = "获取订单确认页数据")
    @GetMapping("/confirm")
    @PreAuthorize("hasAuthority('user')")
    public Result<OrderConfirmVO> confirmOrder(
            @AuthenticationPrincipal UserDetails userDetails) {

        Long userId = Long.parseLong(userDetails.getUsername());
        OrderConfirmVO confirmVO = orderService.confirmOrder(userId);

        return Result.success(confirmVO);
    }
}
```
</details>

<details>
<summary><b>📁 OrderCreateDTO.java - 订单创建请求</b></summary>

```java
package itcast.cloud.mall.api.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 订单创建DTO
 * @author Yjson
 * @date 2026/6/17
 */
@Data
@Schema(description = "订单创建请求")
public class OrderCreateDTO {

    @NotNull(message = "收货地址不能为空")
    @Schema(description = "收货地址ID", example = "1")
    private Long addressId;

    @NotEmpty(message = "购物车商品不能为空")
    @Schema(description = "购物车商品SKU ID列表")
    private List<Long> cartSkuIds;

    @Schema(description = "订单备注", example = "请发顺丰")
    private String remark;

    @NotNull(message = "支付方式不能为空")
    @Schema(description = "支付方式: 1-微信 2-支付宝", example = "1")
    private Integer payType;

    @Schema(description = "优惠券ID", example = "100")
    private Long couponId;
}
```
</details>

<details>
<summary><b>📁 IOrderService.java - 订单服务接口</b></summary>

```java
package itcast.cloud.mall.services.order.service;

import itcast.cloud.mall.api.order.dto.OrderCreateDTO;
import itcast.cloud.mall.api.order.vo.OrderConfirmVO;
import itcast.cloud.mall.api.order.vo.OrderVO;

/**
 * 订单服务接口
 * @author Yjson
 * @date 2026/6/17
 */
public interface IOrderService {

    /**
     * 提交订单
     */
    OrderVO submitOrder(Long userId, OrderCreateDTO createDTO);

    /**
     * 订单确认页数据
     */
    OrderConfirmVO confirmOrder(Long userId);
}
```
</details>

<details>
<summary><b>📁 OrderServiceImpl.java - 订单创建核心实现</b></summary>

```java
package itcast.cloud.mall.services.order.service.impl;

import itcast.cloud.mall.api.cart.vo.CartItemVO;
import itcast.cloud.mall.api.order.dto.OrderCreateDTO;
import itcast.cloud.mall.api.order.vo.OrderConfirmVO;
import itcast.cloud.mall.api.order.vo.OrderVO;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.common.snowflake.SnowflakeIdGenerator;
import itcast.cloud.mall.services.order.domain.entity.OrderInfo;
import itcast.cloud.mall.services.order.domain.entity.OrderDetail;
import itcast.cloud.mall.services.order.mapper.OrderInfoMapper;
import itcast.cloud.mall.services.order.mapper.OrderDetailMapper;
import itcast.cloud.mall.services.order.service.IOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 订单服务实现
 * @author Yjson
 * @date 2026/6/17
 */
@Slf4j
@Service
public class OrderServiceImpl implements IOrderService {

    @Autowired
    private OrderInfoMapper orderInfoMapper;

    @Autowired
    private OrderDetailMapper orderDetailMapper;

    @Autowired
    private CartFeignClient cartFeignClient;

    @Autowired
    private ProductFeignClient productFeignClient;

    @Autowired
    private AddressFeignClient addressFeignClient;

    @Autowired
    private SnowflakeIdGenerator idGenerator;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderVO submitOrder(Long userId, OrderCreateDTO createDTO) {
        // ========== 1. 幂等性检查 ==========
        // 使用分布式锁防止重复提交
        String lockKey = "order:submit:" + userId;
        boolean locked = redisLock.tryLock(lockKey, 5, TimeUnit.SECONDS);
        if (!locked) {
            throw new BusinessException("请勿重复提交订单");
        }

        try {
            return doSubmitOrder(userId, createDTO);
        } finally {
            redisLock.unlock(lockKey);
        }
    }

    private OrderVO doSubmitOrder(Long userId, OrderCreateDTO createDTO) {
        // ========== 2. 获取并校验购物车选中商品 ==========
        List<CartItemVO> cartItems = cartFeignClient.getCheckedItems(userId);
        if (cartItems == null || cartItems.isEmpty()) {
            throw new BusinessException("购物车中没有选中的商品");
        }

        // ========== 3. 获取收货地址 ==========
        AddressDTO address = addressFeignClient.getAddressById(createDTO.getAddressId());
        if (address == null) {
            throw new BusinessException("收货地址不存在");
        }

        // ========== 4. 库存校验与扣减 ==========
        List<StockDeductDTO> deductList = cartItems.stream()
                .map(item -> new StockDeductDTO(item.getSkuId(), item.getNum()))
                .collect(Collectors.toList());

        boolean stockDeducted = productFeignClient.deductStock(deductList);
        if (!stockDeducted) {
            throw new BusinessException("商品库存不足，请重新选择");
        }

        // ========== 5. 生成订单号 ==========
        Long orderId = idGenerator.nextId();
        String orderSn = generateOrderSn(userId);

        // ========== 6. 计算订单金额 ==========
        OrderAmountDTO amountDTO = calculateOrderAmount(cartItems, createDTO.getCouponId());

        // ========== 7. 保存订单主表 ==========
        OrderInfo orderInfo = new OrderInfo();
        orderInfo.setId(orderId);
        orderInfo.setOrderSn(orderSn);
        orderInfo.setUserId(userId);
        orderInfo.setTotalAmount(amountDTO.getTotalAmount());
        orderInfo.setDiscountAmount(amountDTO.getDiscountAmount());
        orderInfo.setFreightAmount(amountDTO.getFreightAmount());
        orderInfo.setPayAmount(amountDTO.getPayAmount());
        orderInfo.setPayType(createDTO.getPayType());
        orderInfo.setStatus(OrderStatusEnum.PENDING_PAY.getCode()); // 待支付
        orderInfo.setRemark(createDTO.getRemark());
        // 填充地址信息
        fillAddressInfo(orderInfo, address);
        // 保存
        orderInfoMapper.insert(orderInfo);

        // ========== 8. 保存订单详情 ==========
        List<OrderDetail> orderDetails = cartItems.stream().map(item -> {
            OrderDetail detail = new OrderDetail();
            detail.setOrderId(orderId);
            detail.setSkuId(item.getSkuId());
            detail.setSkuName(item.getSkuName());
            detail.setSkuImage(item.getImage());
            detail.setPrice(item.getPrice());
            detail.setNum(item.getNum());
            detail.setTotalPrice(item.getTotalPrice());
            return detail;
        }).collect(Collectors.toList());

        orderDetailMapper.insertBatch(orderDetails);

        // ========== 9. 清空购物车已下单商品 ==========
        cartFeignClient.removeCheckedItems(userId);

        // ========== 10. 发送消息 ==========
        // 发送订单创建通知
        rabbitTemplate.convertAndSend(
            "order.exchange",
            "order.create",
            new OrderCreateMessage(orderId, userId, LocalDateTime.now())
        );

        // 发送延迟消息（30分钟后检查是否支付）
        rabbitTemplate.convertAndSend(
            "order.delay.exchange",
            "order.timeout.check",
            new OrderTimeoutMessage(orderId),
            message -> {
                message.getMessageProperties().setDelay(30 * 60 * 1000); // 30分钟
                return message;
            }
        );

        // ========== 11. 返回订单信息 ==========
        return buildOrderVO(orderInfo, orderDetails);
    }

    /**
     * 生成订单SN编号
     * 格式: 年月日时分秒6位 + 用户ID后4位 + 随机4位
     */
    private String generateOrderSn(Long userId) {
        String dateStr = LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String userIdSuffix = String.format("%04d", userId % 10000);
        String random = String.format("%04d", (int)(Math.random() * 10000));
        return dateStr + userIdSuffix + random;
    }

    /**
     * 计算订单金额
     */
    private OrderAmountDTO calculateOrderAmount(List<CartItemVO> cartItems, Long couponId) {
        // 商品总额
        BigDecimal totalAmount = cartItems.stream()
                .map(CartItemVO::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // 运费计算（满99包邮）
        BigDecimal freightAmount = totalAmount.compareTo(new BigDecimal("99")) >= 0
                ? BigDecimal.ZERO : new BigDecimal("10");

        // 优惠金额
        BigDecimal discountAmount = BigDecimal.ZERO;
        if (couponId != null) {
            discountAmount = couponFeignClient.calculateDiscount(couponId, totalAmount);
        }

        // 应付金额
        BigDecimal payAmount = totalAmount.add(freightAmount).subtract(discountAmount);

        OrderAmountDTO dto = new OrderAmountDTO();
        dto.setTotalAmount(totalAmount);
        dto.setFreightAmount(freightAmount);
        dto.setDiscountAmount(discountAmount);
        dto.setPayAmount(payAmount);

        return dto;
    }

    /**
     * 填充收货地址信息到订单
     */
    private void fillAddressInfo(OrderInfo orderInfo, AddressDTO address) {
        orderInfo.setReceiverName(address.getReceiverName());
        orderInfo.setReceiverPhone(address.getReceiverPhone());
        orderInfo.setReceiverProvince(address.getProvince());
        orderInfo.setReceiverCity(address.getCity());
        orderInfo.setReceiverDistrict(address.getDistrict());
        orderInfo.setReceiverDetail(address.getDetail());
    }

    /**
     * 构建订单VO
     */
    private OrderVO buildOrderVO(OrderInfo orderInfo, List<OrderDetail> details) {
        OrderVO vo = new OrderVO();
        vo.setOrderId(orderInfo.getId());
        vo.setOrderSn(orderInfo.getOrderSn());
        vo.setTotalAmount(orderInfo.getTotalAmount());
        vo.setPayAmount(orderInfo.getPayAmount());
        vo.setStatus(orderInfo.getStatus());
        vo.setCreateTime(orderInfo.getCreateTime());
        return vo;
    }
}
```
</details>

<details>
<summary><b>📁 OrderInfo.java - 订单实体</b></summary>

```java
package itcast.cloud.mall.services.order.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单主表
 * @author Yjson
 */
@Data
@TableName("order_info")
public class OrderInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /** 订单编号（SN） */
    @TableField("order_sn")
    private String orderSn;

    /** 用户ID */
    @TableField("user_id")
    private Long userId;

    /** 订单总金额 */
    @TableField("total_amount")
    private BigDecimal totalAmount;

    /** 优惠金额 */
    @TableField("discount_amount")
    private BigDecimal discountAmount;

    /** 运费 */
    @TableField("freight_amount")
    private BigDecimal freightAmount;

    /** 应付金额 */
    @TableField("pay_amount")
    private BigDecimal payAmount;

    /** 支付方式: 1-微信 2-支付宝 */
    @TableField("pay_type")
    private Integer payType;

    /** 订单状态: 0-待支付 1-已支付 2-已发货 3-已收货 4-已完成 5-已评价 6-已取消 */
    @TableField("status")
    private Integer status;

    /** 订单备注 */
    @TableField("remark")
    private String remark;

    // 收货地址信息
    @TableField("receiver_name")
    private String receiverName;

    @TableField("receiver_phone")
    private String receiverPhone;

    @TableField("receiver_province")
    private String receiverProvince;

    @TableField("receiver_city")
    private String receiverCity;

    @TableField("receiver_district")
    private String receiverDistrict;

    @TableField("receiver_detail")
    private String receiverDetail;

    /** 支付时间 */
    @TableField("pay_time")
    private LocalDateTime payTime;

    /** 发货时间 */
    @TableField("delivery_time")
    private LocalDateTime deliveryTime;

    /** 收货时间 */
    @TableField("receive_time")
    private LocalDateTime receiveTime;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(value = "deleted", fill = FieldFill.INSERT)
    @TableLogic
    private Integer deleted;
}
```
</details>

<details>
<summary><b>📁 OrderDetail.java - 订单详情实体</b></summary>

```java
package itcast.cloud.mall.services.order.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单详情表
 * @author Yjson
 */
@Data
@TableName("order_detail")
public class OrderDetail implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 订单ID */
    @TableField("order_id")
    private Long orderId;

    /** 商品SKU ID */
    @TableField("sku_id")
    private Long skuId;

    /** 商品名称 */
    @TableField("sku_name")
    private String skuName;

    /** 商品图片 */
    @TableField("sku_image")
    private String skuImage;

    /** 商品单价 */
    @TableField("price")
    private BigDecimal price;

    /** 购买数量 */
    @TableField("num")
    private Integer num;

    /** 小计金额 */
    @TableField("total_price")
    private BigDecimal totalPrice;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
```
</details>

<details>
<summary><b>📁 OrderMapper.java - 订单Mapper</b></summary>

```java
package itcast.cloud.mall.services.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.api.order.dto.OrderQueryDTO;
import itcast.cloud.mall.services.order.domain.entity.OrderInfo;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 订单Mapper
 * @author Yjson
 */
public interface OrderInfoMapper extends BaseMapper<OrderInfo> {

    /**
     * 分页查询用户订单
     */
    IPage<OrderInfo> selectUserOrders(Page<OrderInfo> page, @Param("query") OrderQueryDTO query);

    /**
     * 更新订单状态
     */
    @Update("UPDATE order_info SET status = #{status}, update_time = NOW() WHERE id = #{orderId}")
    int updateStatus(@Param("orderId") Long orderId, @Param("status") Integer status);

    /**
     * 查询超时未支付的订单
     */
    List<OrderInfo> selectTimeoutOrders(@Param("timeout") LocalDateTime timeout);
}
```
</details>

<details>
<summary><b>📁 OrderMapper.xml</b></summary>

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
        "http://mybatis.org/dtd/mybatis-3-mapper.dtd">
<mapper namespace="itcast.cloud.mall.services.order.mapper.OrderInfoMapper">

    <select id="selectUserOrders" resultType="itcast.cloud.mall.services.order.domain.entity.OrderInfo">
        SELECT * FROM order_info
        WHERE user_id = #{query.userId}
        AND deleted = 0
        <if test="query.status != null">
            AND status = #{query.status}
        </if>
        <if test="query.keyword != null and query.keyword != ''">
            AND (order_sn LIKE CONCAT('%', #{query.keyword}, '%')
                OR receiver_name LIKE CONCAT('%', #{query.keyword}, '%'))
        </if>
        ORDER BY create_time DESC
    </select>

    <select id="selectTimeoutOrders"
            resultType="itcast.cloud.mall.services.order.domain.entity.OrderInfo">
        SELECT * FROM order_info
        WHERE status = 0
        AND create_time &lt; #{timeout}
        AND deleted = 0
    </select>

</mapper>
```
</details>

#### 🧪 单元测试

<details>
<summary><b>📁 OrderServiceTest.java</b></summary>

```java
package itcast.cloud.mall.services.order.service;

import itcast.cloud.mall.api.cart.vo.CartItemVO;
import itcast.cloud.mall.api.order.dto.OrderCreateDTO;
import itcast.cloud.mall.api.order.vo.OrderVO;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.services.order.mapper.OrderDetailMapper;
import itcast.cloud.mall.services.order.mapper.OrderInfoMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 订单服务单元测试
 */
@SpringBootTest
class OrderServiceTest {

    @Mock
    private OrderInfoMapper orderInfoMapper;

    @Mock
    private OrderDetailMapper orderDetailMapper;

    @Mock
    private CartFeignClient cartFeignClient;

    @Mock
    private ProductFeignClient productFeignClient;

    @Mock
    private AddressFeignClient addressFeignClient;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private OrderServiceImpl orderService;

    private static final Long USER_ID = 1L;

    @Test
    @DisplayName("正常提交订单 - 成功")
    void testSubmitOrder_Success() {
        // Given
        OrderCreateDTO createDTO = new OrderCreateDTO();
        createDTO.setAddressId(1L);
        createDTO.setPayType(1);

        // Mock购物车商品
        CartItemVO item = new CartItemVO();
        item.setSkuId(1001L);
        item.setSkuName("测试商品");
        item.setPrice(new BigDecimal("99.00"));
        item.setNum(2);

        when(cartFeignClient.getCheckedItems(USER_ID))
                .thenReturn(Collections.singletonList(item));

        // Mock库存扣减
        when(productFeignClient.deductStock(any())).thenReturn(true);

        // Mock地址
        AddressDTO address = new AddressDTO();
        address.setReceiverName("张三");
        address.setReceiverPhone("13800138000");
        address.setProvince("广东省");
        address.setCity("深圳市");
        address.setDistrict("南山区");
        address.setDetail("科技园路1号");

        when(addressFeignClient.getAddressById(1L)).thenReturn(address);

        // Mock保存订单
        when(orderInfoMapper.insert(any())).thenReturn(1);

        // When
        OrderVO orderVO = orderService.submitOrder(USER_ID, createDTO);

        // Then
        assertNotNull(orderVO);
        assertNotNull(orderVO.getOrderSn());
        assertEquals("0", orderVO.getStatus().toString()); // 待支付

        verify(orderInfoMapper).insert(any());
        verify(orderDetailMapper).insertBatch(any());
        verify(cartFeignClient).removeCheckedItems(USER_ID);
        verify(rabbitTemplate, times(2)).convertAndSend(any(), any(), any(), any());
    }

    @Test
    @DisplayName("提交订单 - 购物车为空")
    void testSubmitOrder_EmptyCart() {
        // Given
        OrderCreateDTO createDTO = new OrderCreateDTO();
        createDTO.setAddressId(1L);

        when(cartFeignClient.getCheckedItems(USER_ID))
                .thenReturn(Collections.emptyList());

        // When & Then
        assertThrows(BusinessException.class, () -> {
            orderService.submitOrder(USER_ID, createDTO);
        });
    }

    @Test
    @DisplayName("提交订单 - 库存不足")
    void testSubmitOrder_InsufficientStock() {
        // Given
        OrderCreateDTO createDTO = new OrderCreateDTO();
        createDTO.setAddressId(1L);

        CartItemVO item = new CartItemVO();
        item.setSkuId(1001L);
        item.setNum(100);

        when(cartFeignClient.getCheckedItems(USER_ID))
                .thenReturn(Collections.singletonList(item));
        when(productFeignClient.deductStock(any())).thenReturn(false);

        // When & Then
        assertThrows(BusinessException.class, () -> {
            orderService.submitOrder(USER_ID, createDTO);
        });
    }
}
```
</details>

#### ❓ 面试官提问

<details>
<summary><b>点击展开面试问答</b></summary>

**Q1: 为什么订单创建要用分布式锁？**

> **答**：
> 防止用户短时间内重复提交相同的订单。用户在网速慢或卡顿情况下可能连续点击"提交"按钮，导致重复创建订单。分布式锁可以确保同一用户在同一时刻只能创建一个订单。

**Q2: 订单号生成为什么不用MySQL自增ID？**

> **答**：
> 1. MySQL自增ID在分库分表时会冲突
> 2. 暴露业务量（竞争对手可以从ID间隔判断每日订单量）
> 3. 雪花算法生成的ID天然分布式唯一，不依赖数据库

**Q3: 为什么订单详情要单独一张表？**

> **答**：
> 1. 主表存储订单基本信息（地址、金额），详情表存储商品信息
> 2. 一个订单可能包含多个商品（1:N关系）
> 3. 减少主表字段，提高查询效率
> 4. 订单拆分时可以直接创建新的订单详情关联

**Q4: 提交订单时库存扣减失败了怎么办？**

> **答**：
> 整个订单创建使用@Transactional事务管理，库存扣减失败会回滚所有操作。在实际系统中，可以使用Seata分布式事务或TCC模式来保证跨服务的数据一致性。

</details>

#### 🔬 技术原理深挖

<details>
<summary><b>订单号Snowflake雪花算法详解</b></summary>

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                     雪花算法 (Snowflake) 64位ID结构                           │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│   1bit    41bit 时间戳       10bit 工作机器ID    12bit 序列号                  │
│  ┌─┐┌──────────────────────┐┌──────────────┐┌──────────────────────────┐   │
│  │0││      毫秒级时间戳      ││  工作机器ID   ││       序列号             │   │
│  └─┘└──────────────────────┘└──────────────┘└──────────────────────────┘   │
│    │         │                     │                    │                  │
│    │         │                     │                    ▼                  │
│    │         │                     │         同一毫秒内自增（0-4095）        │
│    │         │                     ▼                                       │
│    │         │           分布式部署时区分不同机器                              │
│    │         ▼                                                              │
│    │   从固定起始时间开始计数                                                 │
│    │   可用约69年（2^41 ms）                                                  │
│    │                                                                         │
│    ▼                                                                         │
│  固定为0，表示正数                                                            │
│                                                                             │
│  优点：                                                                      │
│  - 全局唯一，不依赖数据库                                                     │
│  - 趋势递增，利于数据库索引                                                   │
│  - 单机每秒可生成26万+ID                                                     │
│                                                                             │
│  缺点：                                                                      │
│  - 依赖时钟，时钟回拨可能产生重复ID                                           │
│  - 需要额外处理时钟回拨问题                                                   │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

**代码实现**：

```java
@Component
public class SnowflakeIdGenerator {

    /** 起始时间戳 (2024-01-01 00:00:00) */
    private static final long START_TIMESTAMP = 1704067200000L;

    /** 机器ID占5位 */
    private static final long WORKER_ID_BITS = 5L;
    /** 数据中心ID占5位 */
    private static final long DATA_CENTER_ID_BITS = 5L;
    /** 序列号占12位 */
    private static final long SEQUENCE_BITS = 12L;

    /** 最大机器ID */
    private static final long MAX_WORKER_ID = ~(-1L << WORKER_ID_BITS);
    /** 最大序列号 */
    private static final long MAX_SEQUENCE = ~(-1L << SEQUENCE_BITS);

    /** 机器ID左移12位 */
    private static final long WORKER_ID_SHIFT = SEQUENCE_BITS;
    /** 数据中心ID左移17位 */
    private static final long DATA_CENTER_ID_SHIFT = SEQUENCE_BITS + WORKER_ID_BITS;
    /** 时间戳左移22位 */
    private static final long TIMESTAMP_SHIFT = SEQUENCE_BITS + WORKER_ID_BITS + DATA_CENTER_ID_BITS;

    private final long workerId;
    private final long dataCenterId;
    private long sequence = 0L;
    private long lastTimestamp = -1L;

    public SnowflakeIdGenerator(
            @Value("${snowflake.worker-id:1}") long workerId,
            @Value("${snowflake.data-center-id:1}") long dataCenterId) {

        if (workerId > MAX_WORKER_ID || workerId < 0) {
            throw new IllegalArgumentException("workerId 超出范围");
        }
        this.workerId = workerId;
        this.dataCenterId = dataCenterId;
    }

    /**
     * 生成下一个ID
     */
    public synchronized long nextId() {
        long timestamp = System.currentTimeMillis();

        // 时钟回拨处理
        if (timestamp < lastTimestamp) {
            long offset = lastTimestamp - timestamp;
            if (offset <= 5) {
                // 等待5ms内的回拨
                try {
                    wait(offset << 1);
                    timestamp = System.currentTimeMillis();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            if (timestamp < lastTimestamp) {
                throw new RuntimeException(
                    String.format("时钟回拨 %d ms", lastTimestamp - timestamp));
            }
        }

        if (timestamp == lastTimestamp) {
            sequence = (sequence + 1) & MAX_SEQUENCE;
            if (sequence == 0) {
                // 序列号耗尽，等待下一毫秒
                timestamp = tilNextMillis(lastTimestamp);
            }
        } else {
            sequence = 0L;
        }

        lastTimestamp = timestamp;

        return ((timestamp - START_TIMESTAMP) << TIMESTAMP_SHIFT)
                | (dataCenterId << DATA_CENTER_ID_SHIFT)
                | (workerId << WORKER_ID_SHIFT)
                | sequence;
    }

    private long tilNextMillis(long lastTimestamp) {
        long timestamp = System.currentTimeMillis();
        while (timestamp <= lastTimestamp) {
            timestamp = System.currentTimeMillis();
        }
        return timestamp;
    }
}
```
</details>

#### 🚀 可拓展点及优化点

<details>
<summary><b>优化方向</b></summary>

**1. 库存扣减优化**
- 使用Redis + Lua脚本预扣库存
- 失败后异步释放库存

**2. 订单生成优化**
- 订单号使用号段模式（美团Leaf）
- 异步生成订单详情

**3. 事务处理优化**
- 使用本地消息表保证最终一致性
- 引入Seata分布式事务框架

**4. 功能扩展**
- 支持预售订单
- 支持拼团订单
- 支持分期付款

</details>

---

### 题目2：订单确认页数据组装

#### 📝 用户故事

> 作为一个**用户**，我希望在下单前能确认所有信息：收货地址、商品清单、优惠信息和应付金额。

#### 💻 具体代码实现

<details>
<summary><b>📁 OrderServiceImpl.java - 确认页实现</b></summary>

```java
@Override
public OrderConfirmVO confirmOrder(Long userId) {
    OrderConfirmVO confirmVO = new OrderConfirmVO();

    // 1. 获取收货地址列表
    List<AddressDTO> addresses = addressFeignClient.getUserAddresses(userId);
    confirmVO.setAddresses(addresses);

    // 2. 获取购物车选中商品
    List<CartItemVO> cartItems = cartFeignClient.getCheckedItems(userId);
    confirmVO.setItems(cartItems);

    // 3. 计算总金额
    BigDecimal totalAmount = cartItems.stream()
            .map(CartItemVO::getTotalPrice)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    confirmVO.setTotalAmount(totalAmount);

    // 4. 获取可用优惠券
    List<CouponVO> coupons = couponFeignClient.getAvailableCoupons(userId, totalAmount);
    confirmVO.setCoupons(coupons);

    // 5. 计算运费
    BigDecimal freight = totalAmount.compareTo(new BigDecimal("99")) >= 0
            ? BigDecimal.ZERO : new BigDecimal("10");
    confirmVO.setFreightAmount(freight);

    // 6. 计算应付金额
    confirmVO.setPayAmount(totalAmount.add(freight));

    // 7. 库存信息
    for (CartItemVO item : cartItems) {
        StockDTO stock = productFeignClient.getStock(item.getSkuId());
        item.setStockAvailable(stock.getAvailable());
    }

    return confirmVO;
}
```
</details>

<details>
<summary><b>📁 OrderConfirmVO.java</b></summary>

```java
@Data
@Schema(description = "订单确认页数据")
public class OrderConfirmVO {

    @Schema(description = "收货地址列表")
    private List<AddressDTO> addresses;

    @Schema(description = "购物车选中商品")
    private List<CartItemVO> items;

    @Schema(description = "商品总金额")
    private BigDecimal totalAmount;

    @Schema(description = "运费")
    private BigDecimal freightAmount;

    @Schema(description = "应付金额")
    private BigDecimal payAmount;

    @Schema(description = "可用优惠券列表")
    private List<CouponVO> coupons;

    @Schema(description = "可用支付方式")
    private List<PayTypeVO> payTypes;
}
```
</details>

---

### 题目3：订单列表查询

#### 📝 用户故事

> 作为一个**用户**，我希望查看我的订单列表，支持按订单状态筛选，支持分页。

#### 💻 具体代码实现

<details>
<summary><b>📁 OrderController.java - 列表查询接口</b></summary>

```java
@Operation(summary = "订单列表查询")
@GetMapping("/list")
@PreAuthorize("hasAuthority('user')")
public Result<IPage<OrderListVO>> listOrders(
        @AuthenticationPrincipal UserDetails userDetails,
        @RequestParam(required = false) Integer status,
        @RequestParam(defaultValue = "1") Integer pageNum,
        @RequestParam(defaultValue = "10") Integer pageSize) {

    Long userId = Long.parseLong(userDetails.getUsername());

    OrderQueryDTO query = new OrderQueryDTO();
    query.setUserId(userId);
    query.setStatus(status);

    Page<OrderInfo> page = new Page<>(pageNum, pageSize);
    IPage<OrderListVO> result = orderService.listOrders(page, query);

    return Result.success(result);
}
```
</details>

<details>
<summary><b>📁 OrderServiceImpl.java - 列表查询实现</b></summary>

```java
@Override
public IPage<OrderListVO> listOrders(Page<OrderInfo> page, OrderQueryDTO query) {
    // 1. 查询订单主表
    IPage<OrderInfo> orderPage = orderInfoMapper.selectUserOrders(page, query);

    // 2. 转换为VO
    IPage<OrderListVO> resultPage = new Page<>();
    resultPage.setTotal(orderPage.getTotal());
    resultPage.setPages(orderPage.getPages());

    // 3. 批量查询订单详情
    List<Long> orderIds = orderPage.getRecords().stream()
            .map(OrderInfo::getId)
            .collect(Collectors.toList());

    if (orderIds.isEmpty()) {
        resultPage.setRecords(Collections.emptyList());
        return resultPage;
    }

    Map<Long, List<OrderDetail>> detailMap = orderDetailMapper
            .selectByOrderIds(orderIds)
            .stream()
            .collect(Collectors.groupingBy(OrderDetail::getOrderId));

    // 4. 组装VO
    List<OrderListVO> records = orderPage.getRecords().stream()
            .map(order -> {
                OrderListVO vo = new OrderListVO();
                vo.setOrderId(order.getId());
                vo.setOrderSn(order.getOrderSn());
                vo.setTotalAmount(order.getTotalAmount());
                vo.setPayAmount(order.getPayAmount());
                vo.setStatus(order.getStatus());
                vo.setCreateTime(order.getCreateTime());

                // 设置商品列表
                List<OrderDetail> details = detailMap.getOrDefault(
                        order.getId(), Collections.emptyList());
                vo.setItems(convertToItemVO(details));
                vo.setItemCount(details.stream().mapToInt(OrderDetail::getNum).sum());

                return vo;
            })
            .collect(Collectors.toList());

    resultPage.setRecords(records);
    return resultPage;
}
```
</details>

---

### 题目4-5：订单详情与取消

<details>
<summary><b>题目4：订单详情查询</b></summary>

```java
@Operation(summary = "订单详情")
@GetMapping("/detail/{orderId}")
@PreAuthorize("hasAuthority('user')")
public Result<OrderDetailVO> getOrderDetail(
        @PathVariable Long orderId,
        @AuthenticationPrincipal UserDetails userDetails) {

    Long userId = Long.parseLong(userDetails.getUsername());
    OrderDetailVO detailVO = orderService.getOrderDetail(orderId, userId);

    return Result.success(detailVO);
}

@Override
public OrderDetailVO getOrderDetail(Long orderId, Long userId) {
    // 1. 查询订单主表
    OrderInfo order = orderInfoMapper.selectById(orderId);
    if (order == null || !order.getUserId().equals(userId)) {
        throw new BusinessException("订单不存在");
    }

    // 2. 查询订单详情
    List<OrderDetail> details = orderDetailMapper.selectByOrderId(orderId);

    // 3. 查询物流信息（已发货状态）
    OrderLogistics logistics = null;
    if (order.getStatus() >= 2) {
        logistics = orderLogisticsMapper.selectByOrderId(orderId);
    }

    // 4. 查询支付信息（已支付状态）
    OrderPayment payment = null;
    if (order.getStatus() >= 1) {
        payment = orderPaymentMapper.selectByOrderId(orderId);
    }

    // 5. 组装VO
    OrderDetailVO vo = new OrderDetailVO();
    vo.setOrderInfo(order);
    vo.setOrderDetails(details);
    vo.setLogistics(logistics);
    vo.setPayment(payment);

    // 6. 获取可操作按钮
    vo.setActions(getAvailableActions(order));

    return vo;
}
```
</details>

<details>
<summary><b>题目5：订单取消</b></summary>

```java
@Operation(summary = "取消订单")
@PutMapping("/cancel/{orderId}")
@PreAuthorize("hasAuthority('user')")
public Result<Void> cancelOrder(
        @PathVariable Long orderId,
        @RequestBody(required = false) CancelReasonDTO reasonDTO,
        @AuthenticationPrincipal UserDetails userDetails) {

    Long userId = Long.parseLong(userDetails.getUsername());
    orderService.cancelOrder(orderId, userId, reasonDTO);

    return Result.success();
}

@Override
@Transactional(rollbackFor = Exception.class)
public void cancelOrder(Long orderId, Long userId, CancelReasonDTO reasonDTO) {
    // 1. 查询订单
    OrderInfo order = orderInfoMapper.selectById(orderId);
    if (order == null || !order.getUserId().equals(userId)) {
        throw new BusinessException("订单不存在");
    }

    // 2. 检查订单状态（只有待支付和已支付可取消）
    if (order.getStatus() != 0 && order.getStatus() != 1) {
        throw new BusinessException("当前订单状态不允许取消");
    }

    // 3. 更新订单状态
    orderInfoMapper.updateStatus(orderId, 6); // 已取消

    // 4. 释放库存
    List<OrderDetail> details = orderDetailMapper.selectByOrderId(orderId);
    List<StockReleaseDTO> releaseList = details.stream()
            .map(d -> new StockReleaseDTO(d.getSkuId(), d.getNum()))
            .collect(Collectors.toList());
    productFeignClient.releaseStock(releaseList);

    // 5. 如果已支付，触发退款流程
    if (order.getStatus() == 1) {
        refundService.applyRefund(orderId, "用户主动取消");
    }

    // 6. 记录操作历史
    OrderHistory history = new OrderHistory();
    history.setOrderId(orderId);
    history.setOperateType("CANCEL");
    history.setOperateDesc(reasonDTO != null ? reasonDTO.getReason() : "用户取消订单");
    history.setOperator(userId);
    orderHistoryMapper.insert(history);

    // 7. 发送取消通知
    rabbitTemplate.convertAndSend("order.exchange", "order.cancel",
            new OrderCancelMessage(orderId, userId));
}
```
</details>

---

### 题目6：库存扣减与释放

#### 🔗 数据流全链路

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                         库存扣减全链路                                         │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  下单流程:                                                               │
│  ┌──────────┐   ┌──────────┐   ┌──────────┐   ┌──────────┐              │
│  │ 检查库存  │──▶│ Redis扣减 │──▶│ MySQL更新│──▶│ 消息通知  │              │
│  └──────────┘   └──────────┘   └──────────┘   └──────────┘              │
│                                                                             │
│  释放流程:                                                               │
│  ┌──────────┐   ┌──────────┐   ┌──────────┐   ┌──────────┐              │
│  │ 取消订单  │──▶│ Redis回滚 │──▶│ MySQL回滚│──▶│ 消息通知  │              │
│  └──────────┘   └──────────┘   └──────────┘   └──────────┘              │
│                                                                             │
│  补偿机制:                                                               │
│  ┌──────────┐   ┌──────────┐   ┌──────────┐                             │
│  │ 定时任务  │──▶│ 对账检测  │──▶│ 差异修复  │                             │
│  └──────────┘   └──────────┘   └──────────┘                             │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

#### 💻 具体代码实现

<details>
<summary><b>📁 库存扣减Lua脚本</b></summary>

```java
@Service
public class StockService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    // Lua脚本：批量扣减库存
    private static final String BATCH_DEDUCT_SCRIPT =
        "for i=1,#KEYS do " +
        "  local stock = redis.call('get', KEYS[i]) " +
        "  if not stock or tonumber(stock) < tonumber(ARGV[i]) then " +
        "    return 0 " +  // 库存不足
        "  end " +
        "end " +
        "for i=1,#KEYS do " +
        "  redis.call('decrby', KEYS[i], ARGV[i]) " +
        "end " +
        "return 1";        // 扣减成功

    // Lua脚本：批量回滚库存
    private static final String BATCH_ROLLBACK_SCRIPT =
        "for i=1,#KEYS do " +
        "  redis.call('incrby', KEYS[i], ARGV[i]) " +
        "end " +
        "return 1";

    /**
     * 批量扣减库存
     */
    public boolean batchDeduct(List<StockDeductDTO> deductList) {
        List<String> keys = deductList.stream()
                .map(d -> "product:stock:" + d.getSkuId())
                .collect(Collectors.toList());

        List<String> args = deductList.stream()
                .map(d -> d.getNum().toString())
                .collect(Collectors.toList());

        DefaultRedisScript<Long> script = new DefaultRedisScript<>(BATCH_DEDUCT_SCRIPT, Long.class);

        Long result = redisTemplate.execute(script, keys, args.toArray());

        // 扣减成功后异步同步到MySQL
        if (result != null && result == 1) {
            rabbitTemplate.convertAndSend("stock.exchange", "stock.deduct",
                    new StockChangeMessage(deductList));
        }

        return result != null && result == 1;
    }

    /**
     * 批量回滚库存
     */
    public boolean batchRollback(List<StockReleaseDTO> releaseList) {
        List<String> keys = releaseList.stream()
                .map(r -> "product:stock:" + r.getSkuId())
                .collect(Collectors.toList());

        List<String> args = releaseList.stream()
                .map(r -> r.getNum().toString())
                .collect(Collectors.toList());

        DefaultRedisScript<Long> script = new DefaultRedisScript<>(BATCH_ROLLBACK_SCRIPT, Long.class);

        Long result = redisTemplate.execute(script, keys, args.toArray());

        if (result != null && result == 1) {
            rabbitTemplate.convertAndSend("stock.exchange", "stock.rollback",
                    new StockChangeMessage(releaseList));
        }

        return result != null && result == 1;
    }
}
```
</details>

---

### 题目7：订单SN编号生成策略

#### 🔬 技术原理深挖

<details>
<summary><b>订单号生成方案对比</b></summary>

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                       订单号生成方案对比                                      │
├──────────────┬──────────────────┬──────────────────┬────────────────────────┤
│    方案       │      优点        │      缺点        │       适用场景         │
├──────────────┼──────────────────┼──────────────────┼────────────────────────┤
│ UUID         │ 本地生成，无依赖  │ 无序，索引性能差  │ 少量订单               │
│ 雪花算法      │ 趋势递增，高性能  │ 依赖时钟         │ 高并发场景             │
│ 号段模式      │ 纯递增，兼容性好  │ 依赖数据库       │ 需严格递增的业务       │
│ 时间戳+随机   │ 实现简单         │ 碰撞概率存在     │ 中小规模               │
│ Redis自增    │ 全局唯一，简单    │ 依赖Redis        │ 需要统一管理的场景      │
└──────────────┴──────────────────┴──────────────────┴────────────────────────┘
```

**推荐方案：时间戳 + 用户ID后4位 + 随机数**

```
订单SN格式: 20260617153025 + 0001 + 5238
            └─14位时间戳─┘ └4位用户┘ └4位随机┘

优点:
1. 可读性强，从订单号可直接看出下单时间
2. 加上用户ID后4位，进一步区分
3. 加上4位随机数，同一用户同一秒冲突概率极低

冲突概率: 同一用户同一秒概率 = 1/10000 = 0.01%
```

</details>

---

### 题目8：订单状态机设计与实现

#### 💻 具体代码实现

<details>
<summary><b>📁 OrderStatusEnum.java - 状态枚举</b></summary>

```java
package itcast.cloud.mall.services.order.domain.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/**
 * 订单状态枚举
 * @author Yjson
 */
@Getter
@AllArgsConstructor
public enum OrderStatusEnum {

    PENDING_PAY(0, "待支付"),
    PAID(1, "已支付"),
    SHIPPED(2, "已发货"),
    RECEIVED(3, "已收货"),
    COMPLETED(4, "已完成"),
    COMMENTED(5, "已评价"),
    CANCELLED(6, "已取消"),
    REFUNDING(7, "退款中"),
    REFUNDED(8, "已退款"),
    REFUND_REJECTED(9, "退款驳回"),
    PARTIAL_REFUND(10, "部分退款");

    private final Integer code;
    private final String desc;

    /**
     * 获取可转换的目标状态
     */
    public List<OrderStatusEnum> getNextStatuses() {
        switch (this) {
            case PENDING_PAY:
                return Arrays.asList(PAID, CANCELLED);
            case PAID:
                return Arrays.asList(SHIPPED, CANCELLED, REFUNDING);
            case SHIPPED:
                return Arrays.asList(RECEIVED);
            case RECEIVED:
                return Arrays.asList(COMPLETED, COMMENTED, REFUNDING);
            case COMPLETED:
                return Arrays.asList(COMMENTED);
            case REFUNDING:
                return Arrays.asList(REFUNDED, REFUND_REJECTED, PARTIAL_REFUND);
            default:
                return Arrays.asList();
        }
    }

    /**
     * 判断是否可以转换到目标状态
     */
    public boolean canTransitionTo(OrderStatusEnum target) {
        return getNextStatuses().contains(target);
    }

    public static OrderStatusEnum fromCode(Integer code) {
        for (OrderStatusEnum status : values()) {
            if (status.getCode().equals(code)) {
                return status;
            }
        }
        throw new IllegalArgumentException("无效的订单状态: " + code);
    }
}
```
</details>

<details>
<summary><b>📁 OrderStateMachine.java - 状态机引擎</b></summary>

```java
package itcast.cloud.mall.services.order.domain.statemachine;

import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.services.order.domain.entity.OrderInfo;
import itcast.cloud.mall.services.order.domain.entity.OrderHistory;
import itcast.cloud.mall.services.order.domain.enums.OrderStatusEnum;
import itcast.cloud.mall.services.order.mapper.OrderHistoryMapper;
import itcast.cloud.mall.services.order.mapper.OrderInfoMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationAdapter;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 订单状态机 - 管理订单状态流转
 * @author Yjson
 */
@Slf4j
@Component
public class OrderStateMachine {

    @Autowired
    private OrderInfoMapper orderInfoMapper;

    @Autowired
    private OrderHistoryMapper orderHistoryMapper;

    /**
     * 状态转换
     */
    @Transactional(rollbackFor = Exception.class)
    public void transition(Long orderId, OrderStatusEnum targetStatus, String operator, String remark) {
        // 1. 查询订单当前状态
        OrderInfo order = orderInfoMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException("订单不存在");
        }

        OrderStatusEnum currentStatus = OrderStatusEnum.fromCode(order.getStatus());

        // 2. 校验状态转换是否合法
        if (!currentStatus.canTransitionTo(targetStatus)) {
            throw new BusinessException(
                String.format("订单状态不允许从 [%s] 转换到 [%s]", currentStatus.getDesc(), targetStatus.getDesc())
            );
        }

        // 3. 执行状态转换
        order.setStatus(targetStatus.getCode());
        orderInfoMapper.updateById(order);

        // 4. 触发状态变更后置处理
        processAfterTransition(orderId, currentStatus, targetStatus);

        // 5. 记录操作历史
        recordHistory(orderId, currentStatus, targetStatus, operator, remark);

        log.info("订单[{}]状态变更: {} -> {}", orderId, currentStatus.getDesc(), targetStatus.getDesc());
    }

    /**
     * 状态转换后置处理
     */
    private void processAfterTransition(Long orderId, OrderStatusEnum from, OrderStatusEnum to) {
        // 事务提交后再处理
        TransactionSynchronizationManager.registerSynchronization(
            new TransactionSynchronizationAdapter() {
                @Override
                public void afterCommit() {
                    doAfterTransition(orderId, from, to);
                }
            }
        );
    }

    private void doAfterTransition(Long orderId, OrderStatusEnum from, OrderStatusEnum to) {
        switch (to) {
            case PAID:
                // 已支付：发送发货通知、清理支付超时任务
                onPaid(orderId);
                break;
            case SHIPPED:
                // 已发货：发送物流通知、启动自动确认收货定时任务
                onShipped(orderId);
                break;
            case CANCELLED:
                // 已取消：释放库存、发起退款（已支付时）
                onCancelled(orderId);
                break;
            case REFUNDING:
                // 退款中：锁定退款金额
                onRefunding(orderId);
                break;
            case REFUNDED:
                // 已退款：释放库存、恢复积分
                onRefunded(orderId);
                break;
        }
    }

    private void onPaid(Long orderId) {
        // 发送发货通知给商家
        // 取消支付超时定时任务
    }

    private void onShipped(Long orderId) {
        // 发送物流通知给用户
        // 15天后自动确认收货
    }

    private void onCancelled(Long orderId) {
        // 释放占用的库存
        // 如果已支付则触发退款
    }

    private void onRefunding(Long orderId) {
        // 记录退款申请
    }

    private void onRefunded(Long orderId) {
        // 完全释放库存
        // 恢复用户积分/优惠券
    }

    /**
     * 记录操作历史
     */
    private void recordHistory(Long orderId, OrderStatusEnum from, OrderStatusEnum to, String operator, String remark) {
        OrderHistory history = new OrderHistory();
        history.setOrderId(orderId);
        history.setFromStatus(from.getCode());
        history.setToStatus(to.getCode());
        history.setOperateType(to.name());
        history.setOperator(operator);
        history.setRemark(remark);
        orderHistoryMapper.insert(history);
    }
}
```
</details>

<details>
<summary><b>📁 OrderServiceImpl.java - 使用状态机</b></summary>

```java
@Autowired
private OrderStateMachine stateMachine;

@Override
public void cancelOrder(Long orderId, Long userId, CancelReasonDTO reasonDTO) {
    // 使用状态机管理状态流转
    stateMachine.transition(
        orderId,
        OrderStatusEnum.CANCELLED,
        userId.toString(),
        reasonDTO != null ? reasonDTO.getReason() : "用户取消订单"
    );
}
```
</details>

---

### 题目9-20：进阶与扩展场景

<details>
<summary><b>题目9：订单拆分（按店铺）</b></summary>

```java
/**
 * 按店铺拆分子订单
 */
public List<OrderInfo> splitByShop(OrderInfo parentOrder) {
    List<OrderDetail> details = orderDetailMapper.selectByOrderId(parentOrder.getId());

    // 查询每个商品所属店铺
    List<Long> skuIds = details.stream().map(OrderDetail::getSkuId).collect(Collectors.toList());
    Map<Long, Long> skuShopMap = productFeignClient.getShopBySkuIds(skuIds);

    // 按店铺分组
    Map<Long, List<OrderDetail>> shopGroups = details.stream()
            .collect(Collectors.groupingBy(d -> skuShopMap.get(d.getSkuId())));

    // 为每个店铺创建子订单
    List<OrderInfo> subOrders = new ArrayList<>();
    for (Map.Entry<Long, List<OrderDetail>> entry : shopGroups.entrySet()) {
        Long shopId = entry.getKey();
        List<OrderDetail> shopDetails = entry.getValue();

        OrderInfo subOrder = new OrderInfo();
        subOrder.setParentOrderId(parentOrder.getId());
        subOrder.setShopId(shopId);
        subOrder.setOrderSn(parentOrder.getOrderSn() + "_" + shopId);
        subOrder.setUserId(parentOrder.getUserId());
        // 计算子订单金额
        subOrder.setTotalAmount(shopDetails.stream()
                .map(OrderDetail::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        // ... 其他字段

        subOrders.add(subOrder);
    }

    return subOrders;
}
```
</details>

<details>
<summary><b>题目10：订单支付超时自动取消</b></summary>

使用RabbitMQ延迟插件实现：

```java
@Component
public class OrderTimeoutProcessor {

    @Autowired
    private OrderStateMachine stateMachine;

    /**
     * 发送延迟取消消息
     */
    public void sendDelayCancelMessage(Long orderId, int timeoutMinutes) {
        rabbitTemplate.convertAndSend(
            "order.delay.exchange",
            "order.timeout.check",
            new OrderTimeoutMessage(orderId),
            message -> {
                message.getMessageProperties()
                        .setDelay(timeoutMinutes * 60 * 1000);
                return message;
            }
        );
    }

    /**
     * 处理超时取消消息
     */
    @RabbitListener(queues = "order.timeout.queue")
    public void handleTimeoutCancel(OrderTimeoutMessage message) {
        // 1. 查询订单当前状态
        OrderInfo order = orderInfoMapper.selectById(message.getOrderId());

        // 2. 再次确认是否仍为待支付状态
        if (order.getStatus() == OrderStatusEnum.PENDING_PAY.getCode()) {
            // 3. 自动取消
            stateMachine.transition(
                order.getId(),
                OrderStatusEnum.CANCELLED,
                "SYSTEM",
                "支付超时自动取消"
            );
        }
    }
}
```
</details>

<details>
<summary><b>题目11：分布式事务处理</b></summary>

使用Seata AT模式：

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                      Seata分布式事务架构                                      │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│                        ┌─────────────────────┐                             │
│                        │    TC (事务协调器)    │ ◀── Seata Server            │
│                        └──────────┬──────────┘                             │
│                                   │                                         │
│              ┌────────────────────┼────────────────────┐                    │
│              │                    │                    │                    │
│              ▼                    ▼                    ▼                    │
│     ┌──────────────┐    ┌──────────────┐    ┌──────────────┐              │
│     │  订单服务     │    │  商品服务     │    │  账户服务     │              │
│     │  TM+RM       │    │  RM          │    │  RM          │              │
│     └──────────────┘    └──────────────┘    └──────────────┘              │
│                                                                             │
│  流程:                                                                   │
│  1. TM向TC申请开启全局事务                                                 │
│  2. RM注册分支事务并提交                                                    │
│  3. 第一阶段：各RM执行SQL并记录undo log                                     │
│  4. 第二阶段：TC决定commit或rollback                                        │
│  5. 提交：删除undo log                                                    │
│  6. 回滚：根据undo log恢复数据                                              │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

```java
@Service
public class OrderServiceWithSeata {

    @GlobalTransactional(name = "create-order", rollbackFor = Exception.class)
    public OrderVO submitOrder(Long userId, OrderCreateDTO createDTO) {
        // 1. 保存订单（本地事务）
        orderInfoMapper.insert(orderInfo);

        // 2. 扣减库存（远程调用）
        productFeignClient.deductStock(deductList);

        // 3. 扣减优惠券（远程调用）
        if (createDTO.getCouponId() != null) {
            couponFeignClient.useCoupon(createDTO.getCouponId(), userId);
        }

        // 4. 扣减用户余额（远程调用）
        if (createDTO.getPayType() == 3) { // 余额支付
            userFeignClient.deductBalance(userId, payAmount);
        }

        return buildOrderVO(orderInfo);
    }
}
```
</details>

<details>
<summary><b>题目12：订单幂等性保证</b></summary>

```java
/**
 * 使用Token机制保证幂等
 */
@Service
public class IdempotentService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    private static final String IDEMPOTENT_PREFIX = "idempotent:order:";

    /**
     * 创建幂等Token（下单前获取）
     */
    public String createToken(Long userId) {
        String token = UUID.randomUUID().toString().replace("-", "");
        String key = IDEMPOTENT_PREFIX + userId + ":" + token;
        redisTemplate.opsForValue().set(key, "1", 30, TimeUnit.MINUTES);
        return token;
    }

    /**
     * 校验并消费Token（下单时）
     */
    public boolean checkAndConsumeToken(Long userId, String token) {
        String key = IDEMPOTENT_PREFIX + userId + ":" + token;
        // 使用DEL命令的原子性保证只消费一次
        return Boolean.TRUE.equals(redisTemplate.delete(key));
    }

    /**
     * 唯一索引方案
     */
    public boolean checkByUniqueKey(String orderSn) {
        // 数据库唯一索引保证订单号不重复
        // CREATE UNIQUE INDEX uk_order_sn ON order_info(order_sn);
        try {
            orderInfoMapper.insert(orderInfo);
            return true;
        } catch (DuplicateKeyException e) {
            return false; // 重复请求
        }
    }
}
```
</details>

<details>
<summary><b>题目13-15：更多实现</b></summary>

**题目13：订单退款流程**
- 退款申请校验
- 退款审批流
- 第三方退款对接

**题目14：订单金额计算引擎**
- 优惠计算策略模式
- 运费计算规则引擎
- 税务计算

**题目15：订单异步消息处理**
- 订单创建通知
- 物流状态同步
- 订单超时处理

</details>

<details>
<summary><b>题目16-18：异常与优化场景</b></summary>

**题目16：订单超卖检测与恢复**
```java
/**
 * 库存对账定时任务
 */
@Component
public class StockReconciliationTask {

    @Scheduled(cron = "0 */10 * * * ?") // 每10分钟
    public void reconcile() {
        // 1. 查询库存为负的商品
        List<SkuInfo> negativeStocks = skuInfoMapper.selectByNegativeStock();
        for (SkuInfo sku : negativeStocks) {
            // 2. 恢复库存到0
            skuInfoMapper.resetStock(sku.getId(), 0);
            // 3. 取消超卖订单
            cancelOversoldOrders(sku.getId());
            // 4. 告警通知
            alertService.sendAlert("库存超卖告警", sku.getSkuName());
        }
    }
}
```

**题目17：支付回调异常处理**
```java
/**
 * 支付回调重试机制
 */
@Service
public class PaymentCallbackService {

    /**
     * 支付回调处理（幂等）
     */
    @Transactional
    public void handleCallback(PaymentCallbackDTO callback) {
        // 1. 幂等校验（通过交易号）
        if (paymentMapper.existsByTransactionId(callback.getTransactionId())) {
            log.info("重复支付回调, transactionId: {}", callback.getTransactionId());
            return;
        }

        // 2. 保存支付记录
        OrderPayment payment = savePaymentRecord(callback);

        // 3. 验证金额一致性
        OrderInfo order = orderInfoMapper.selectByOrderSn(callback.getOrderSn());
        if (!order.getPayAmount().equals(callback.getPayAmount())) {
            throw new BusinessException("支付金额不一致，订单金额：" +
                    order.getPayAmount() + "，支付金额：" + callback.getPayAmount());
        }

        // 4. 更新订单状态
        stateMachine.transition(order.getId(), OrderStatusEnum.PAID, "SYSTEM", "支付成功");

        // 5. 转换积分等后续处理
        afterPaySuccess(order);
    }

    /**
     * 回调异常重试
     */
    @RabbitListener(queues = "payment.callback.retry.queue")
    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 60000))
    public void retryCallback(PaymentCallbackDTO callback) {
        handleCallback(callback);
    }
}
```

**题目18：订单查询性能优化**
```sql
-- 复合索引优化
CREATE INDEX idx_user_status_time ON order_info(user_id, status, create_time);

-- 覆盖索引
CREATE INDEX idx_order_list ON order_info(user_id, status, order_sn, total_amount, pay_amount, create_time DESC);

-- 分表策略：按用户ID取模分16表
-- order_info_0 ~ order_info_15
-- 路由算法: table_index = user_id % 16
```

</details>

<details>
<summary><b>题目19-20：优化与扩展场景</b></summary>

**题目19：号段模式生成订单号**
```java
@Component
public class LeafIdGenerator {
    private final Map<String, LeafSegment> segments = new ConcurrentHashMap<>();

    public synchronized String generateOrderSn() {
        LeafSegment segment = segments.computeIfAbsent("order_sn",
                k -> new LeafSegment());
        return segment.nextSn();
    }

    private class LeafSegment {
        private long current = 0;
        private long max = 0;
        private int step = 1000;

        public String nextSn() {
            if (current >= max) {
                // 从数据库获取新的号段
                max = orderSnMapper.getNextSegment(step);
                current = max - step;
            }
            current++;
            return "O" + String.format("%018d", current);
        }
    }
}
```

**题目20：订单批量导出**
```java
/**
 * 订单批量导出（异步）
 */
@Async
public void exportOrders(OrderQueryDTO query, Long userId) {
    // 1. 分页查询订单
    List<OrderInfo> allOrders = new ArrayList<>();
    int pageSize = 1000;
    for (int i = 0; ; i++) {
        Page<OrderInfo> page = new Page<>(i + 1, pageSize);
        IPage<OrderInfo> result = orderInfoMapper.selectUserOrders(page, query);
        allOrders.addAll(result.getRecords());
        if (!result.hasNext()) break;
    }

    // 2. 生成Excel
    String fileName = "orders_" + System.currentTimeMillis() + ".xlsx";
    generateExcel(allOrders, fileName);

    // 3. 上传到OSS
    String url = ossService.upload(fileName);

    // 4. 通知用户下载
    notifyService.sendExportComplete(userId, url);
}
```
</details>

---

## 附录

### A. 核心数据库设计

```sql
-- 订单主表
CREATE TABLE `order_info` (
  `id` bigint NOT NULL,
  `order_sn` varchar(32) NOT NULL COMMENT '订单编号',
  `user_id` bigint NOT NULL,
  `total_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `discount_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `freight_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `pay_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `pay_type` tinyint DEFAULT NULL COMMENT '1-微信 2-支付宝',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '0-待支付 1-已支付 2-已发货 3-已收货 4-已完成 5-已评价 6-已取消',
  `remark` varchar(500) DEFAULT NULL,
  `receiver_name` varchar(50) NOT NULL,
  `receiver_phone` varchar(20) NOT NULL,
  `receiver_province` varchar(50) NOT NULL,
  `receiver_city` varchar(50) NOT NULL,
  `receiver_district` varchar(50) NOT NULL,
  `receiver_detail` varchar(255) NOT NULL,
  `pay_time` datetime DEFAULT NULL,
  `delivery_time` datetime DEFAULT NULL,
  `receive_time` datetime DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` tinyint NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_sn` (`order_sn`),
  KEY `idx_user_status_time` (`user_id`, `status`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单主表';

-- 订单详情表
CREATE TABLE `order_detail` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `sku_id` bigint NOT NULL,
  `sku_name` varchar(200) NOT NULL,
  `sku_image` varchar(500) DEFAULT NULL,
  `price` decimal(12,2) NOT NULL,
  `num` int NOT NULL,
  `total_price` decimal(12,2) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_order_id` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单详情表';
```

### B. 状态流转表

| 当前状态 | 可转换目标状态 |
|----------|---------------|
| 待支付(0) | 已支付(1), 已取消(6) |
| 已支付(1) | 已发货(2), 已取消(6), 退款中(7) |
| 已发货(2) | 已收货(3) |
| 已收货(3) | 已完成(4), 已评价(5), 退款中(7) |
| 已完成(4) | 已评价(5) |
| 退款中(7) | 已退款(8), 退款驳回(9), 部分退款(10) |

---

## 参考资料

- [Spring Boot官方文档](https://spring.io/projects/spring-boot)
- [Seata分布式事务](https://seata.io/)
- [RabbitMQ延迟消息](https://www.rabbitmq.com/blog/2015/04/16/scheduling-messages-with-rabbitmq)
- [美团Leaf分布式ID](https://tech.meituan.com/2017/04/21/mt-leaf.html)

---

*文档版本: v1.0*
*最后更新: 2026-06-17*
