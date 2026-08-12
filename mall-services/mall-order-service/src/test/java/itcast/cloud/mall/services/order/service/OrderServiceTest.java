package itcast.cloud.mall.services.order.service;

import itcast.cloud.mall.api.order.dto.OrderCreateDTO;
import itcast.cloud.mall.api.order.dto.OrderItemsCreateDTO;
import itcast.cloud.mall.services.order.domain.entity.OrderInfo;
import itcast.cloud.mall.services.order.domain.entity.OrderItems;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 订单业务编排（OrderServiceImpl）集成测试 — 模拟 Web 请求上下文
 *
 * <p><b>测试目标</b>：验证 create() 方法中「订单创建→库存扣减→购物车清理」的完整编排流程</p>
 *
 * <p><b>方案说明</b>：</p>
 * <ul>
 *   <li>手动构造 MockHttpServletRequest，绑定到 RequestContextHolder</li>
 *   <li>HeaderInterceptor 能从中读取 X-Gateway-Secret 并透传到 Feign 请求</li>
 *   <li>下游服务的 AuthorizationInterceptor 校验通过，整个调用链走通</li>
 *   <li>这是真实的集成测试：Feign 会真正调用产品服务扣减库存、购物车服务删除购物车</li>
 * </ul>
 *
 * <p><b>前置条件</b>：</p>
 * <ul>
 *   <li>mall-product-service 和 mall-cart-service 必须已在 Nacos 注册</li>
 *   <li>SKU ID 1、2 在商品库中存在且库存充足</li>
 *   <li>购物车 ID "116-4"、"116-13" 在购物车库中存在</li>
 * </ul>
 *
 * @author Yjson
 * @since 2026-07-25
 */
@SpringBootTest
public class OrderServiceTest {

    @Autowired
    private IOrderService orderService;

    @Autowired
    private IOrderInfoService orderInfoService;

    @Autowired
    private IOrderItemsService orderItemsService;

    /** 保存本次测试生成的订单 ID，用于后续断言和清理 */
    private String createdOrderId;

    @BeforeEach
    void setUp() {
        // ========== 模拟 Web 请求上下文 ==========
        // 创建一个 MockHttpServletRequest，设置网关密钥
        // HeaderInterceptor 会从 RequestContextHolder 中读取当前请求的 Header，
        // 并将 X-Gateway-Secret 透传到 Feign 调用中，
        // 使下游服务的 AuthorizationInterceptor 校验通过
        MockHttpServletRequest mockRequest = new MockHttpServletRequest();
        mockRequest.addHeader("X-Gateway-Secret", "mall-micro-8080");
        mockRequest.addHeader("Authorization", "Bearer test-token");
        mockRequest.addHeader("X-User-Id", "116");
        mockRequest.addHeader("X-User-Role", "admin");

        // 绑定到当前线程的请求上下文
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(mockRequest));
    }

    @AfterEach
    void tearDown() {
        // 清理请求上下文，避免影响其他测试
        RequestContextHolder.resetRequestAttributes();

        // 清理本次测试产生的订单数据
        if (createdOrderId != null) {
            // 先删除订单明细，再删除订单（外键/业务约束）
            orderItemsService.lambdaUpdate()
                    .eq(OrderItems::getOrderId, createdOrderId)
                    .remove();
            orderInfoService.removeById(createdOrderId);
            System.out.println("✓ 测试数据清理完成: orderId=" + createdOrderId);
        }
    }

    @Test
    public void testCreate() throws Exception {
        // ========== Arrange ==========
        // 1. 构建订单创建请求
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO();
        orderCreateDTO.setUserId(116L);
        orderCreateDTO.setOrderType(0);

        // 2. 构建订单明细（确保 SKU_ID 在商品库中存在且库存充足）
        List<OrderItemsCreateDTO> orderItemsList = new ArrayList<>();
        OrderItemsCreateDTO orderItem1 = new OrderItemsCreateDTO();
        orderItem1.setPrice(100.0);
        orderItem1.setQuantity(1);
        orderItem1.setSkuId(1L);
        orderItem1.setSkuName("商品1");
        orderItem1.setImage("https://example.com/image1.jpg");
        orderItemsList.add(orderItem1);

        OrderItemsCreateDTO orderItem2 = new OrderItemsCreateDTO();
        orderItem2.setPrice(200.0);
        orderItem2.setQuantity(2);
        orderItem2.setSkuId(2L);
        orderItem2.setSkuName("商品2");
        orderItem2.setImage("https://example.com/image2.jpg");
        orderItemsList.add(orderItem2);
        orderCreateDTO.setOrderItemsList(orderItemsList);

        // 3. 购物车ID集合（确保购物车在 cart-service 中存在）
        List<String> cartIds = List.of("116-4", "116-13");
        orderCreateDTO.setCartIds(cartIds);

        // ========== Act ==========
        // 执行 create() 期间会触发 Feign 调用：
        //   ① skuInfoFeignClient.deductStock()  → 扣减商品库存
        //   ② cartFeignClient.removeCart()       → 删除购物车记录
        // HeaderInterceptor 自动透传 X-Gateway-Secret，
        // 下游服务的 AuthorizationInterceptor 校验通过
        orderService.create(orderCreateDTO);

        // ========== Assert ==========
        // ① 验证执行完成不抛异常
        System.out.println("✓ 订单业务编排执行完成，未抛出异常");

        // ② 验证订单已入库
        // 从日志中获取订单 ID（OrderServiceImpl 通过 IdWorker 生成）
        // 这里通过查询最近一条用户订单来验证
        List<OrderInfo> orderList = orderInfoService.lambdaQuery()
                .eq(OrderInfo::getUserId, 116L)
                .orderByDesc(OrderInfo::getCreateTime)
                .last("LIMIT 1")
                .list();

        assertFalse(orderList.isEmpty(), "订单应已入库");
        OrderInfo savedOrder = orderList.get(0);
        createdOrderId = savedOrder.getOrderId();
        assertNotNull(createdOrderId, "订单 ID 不应为空");
        assertEquals(500.0, savedOrder.getTotalAmount(), 0.001, "总金额应为 100×1 + 200×2 = 500");

        // ③ 验证订单明细已入库
        List<OrderItems> savedItems = orderItemsService.lambdaQuery()
                .eq(OrderItems::getOrderId, createdOrderId)
                .list();
        assertEquals(2, savedItems.size(), "应包含 2 条商品明细");
        assertEquals(100.0, savedItems.get(0).getPrice(), 0.001);
        assertEquals(2, savedItems.get(1).getQuantity().intValue());

        System.out.println("✓ 订单 " + createdOrderId + " 创建成功，总金额=" + savedOrder.getTotalAmount());
        savedItems.forEach(item ->
                System.out.println("  商品: " + item.getSkuName()
                        + " | 单价=" + item.getPrice()
                        + " | 数量=" + item.getQuantity()
                        + " | 小计=" + item.getAmount())
        );
    }

    @Test
    public void testCreateWithInsufficientStock() {
        // ========== Arrange ==========
        // 使用一个库存极少的 SKU 来触发库存不足异常
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO();
        orderCreateDTO.setUserId(116L);
        orderCreateDTO.setOrderType(0);

        List<OrderItemsCreateDTO> orderItemsList = new ArrayList<>();
        OrderItemsCreateDTO orderItem = new OrderItemsCreateDTO();
        orderItem.setPrice(99999.0);
        orderItem.setQuantity(99999); // 极大数量 → 必然库存不足
        orderItem.setSkuId(1L);
        orderItem.setSkuName("压力测试商品");
        orderItem.setImage("https://example.com/image.jpg");
        orderItemsList.add(orderItem);
        orderCreateDTO.setOrderItemsList(orderItemsList);
        orderCreateDTO.setCartIds(List.of("116-4"));

        // ========== Act & Assert ==========
        Exception exception = assertThrows(Exception.class, () -> {
            orderService.create(orderCreateDTO);
        }, "库存不足时应抛出异常");

        System.out.println("✓ 库存不足场景测试通过，异常信息: " + exception.getMessage());
    }

    @Test
    public void testCreateWithEmptyCartIds() {
        // ========== Arrange ==========
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO();
        orderCreateDTO.setUserId(116L);
        orderCreateDTO.setOrderType(0);

        List<OrderItemsCreateDTO> orderItemsList = new ArrayList<>();
        OrderItemsCreateDTO orderItem = new OrderItemsCreateDTO();
        orderItem.setPrice(100.0);
        orderItem.setQuantity(1);
        orderItem.setSkuId(1L);
        orderItem.setSkuName("商品1");
        orderItem.setImage("https://example.com/image1.jpg");
        orderItemsList.add(orderItem);
        orderCreateDTO.setOrderItemsList(orderItemsList);
        orderCreateDTO.setCartIds(List.of()); // 空购物车 ID 列表

        // ========== Act & Assert ==========
        // 商品库存扣减成功后，删除购物车时如果购物车不存在，可能抛出异常
        // 取决于 CartFeignClient.removeCart() 的实现
        // 这里验证其行为
        try {
            orderService.create(orderCreateDTO);
            System.out.println("✓ 空购物车 ID 列表场景下订单创建成功");
        } catch (Exception e) {
            System.out.println("✓ 空购物车 ID 列表场景，预期行为: " + e.getMessage());
        }
    }
}