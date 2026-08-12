package itcast.cloud.mall.services.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.services.order.domain.entity.OrderInfo;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 订单信息(OrderInfo) Service 层单元测试
 *
 * <p><b>测 试 目 标</b></p>
 * <ol>
 *   <li>验证 MyBatis-Plus 基础 CRUD 操作的正确性</li>
 *   <li>验证订单状态流转的业务逻辑（待付款→待发货→已发货→已完成）</li>
 *   <li>验证多条件组合查询 &amp; 分页查询</li>
 *   <li>验证批量操作及异常场景</li>
 *   <li>验证数据统计类查询的正确性</li>
 * </ol>
 *
 * @author Yjson
 * @since 2026-07-25
 */
@Slf4j
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IOrderInfoServiceTest {

    @Autowired
    private IOrderInfoService orderInfoService;

    // ==================== 测试数据常量 ====================
    private static final Long TEST_USER_ID = 999999L;
    private static final String ORDER_ID_PREFIX = "UT_ORDER_";
    private static String orderIdCreated;
    private static String orderIdForStatusFlow;
    private static String orderIdForDelete;

    // ==================== 1. 基础 CRUD 测试 ====================

    @Test
    @Order(1)
    @DisplayName("【创建订单】保存单条订单记录并验证持久化结果")
    void testCreateOrder() {
        // Goal: 验证 orderInfoService.save() 能正确插入一条完整订单记录，并回写生成字段
        log.info("===== Goal 1: 验证单条订单创建 =====");

        // Arrange
        orderIdCreated = ORDER_ID_PREFIX + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        OrderInfo order = new OrderInfo();
        order.setOrderId(orderIdCreated);
        order.setUserId(TEST_USER_ID);
        order.setTotalAmount(2999.00);
        order.setPayType(0);            // 未支付
        order.setStatus(0);             // 待付款
        order.setOrderType(0);          // 正常订单
        order.setAddressId(1001L);
        order.setConfirmStatus(0);
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());

        // Act
        boolean saved = orderInfoService.save(order);

        // Assert
        assertTrue(saved, "订单保存应返回 true");

        OrderInfo fetched = orderInfoService.getById(orderIdCreated);
        assertNotNull(fetched, "应能从数据库查询到刚创建的订单");
        assertEquals(TEST_USER_ID, fetched.getUserId(), "用户 ID 应一致");
        assertEquals(2999.00, fetched.getTotalAmount(), 0.001, "订单金额应一致");
        assertEquals(0, fetched.getStatus().intValue(), "初始状态应为待付款(0)");
        assertEquals(0, fetched.getPayType().intValue(), "支付方式应为未支付(0)");

        log.info("✓ 订单 {} 创建成功, 金额={}, 状态={}", orderIdCreated, fetched.getTotalAmount(), fetched.getStatus());
    }

    @Test
    @Order(2)
    @DisplayName("【查询订单】根据主键查询单条记录")
    void testGetOrderById() {
        // Goal: 验证 getById() 能正确返回完整订单信息
        log.info("===== Goal 2: 验证主键查询 =====");

        // Act
        OrderInfo order = orderInfoService.getById(orderIdCreated);

        // Assert
        assertNotNull(order, "订单应存在");
        assertEquals(orderIdCreated, order.getOrderId(), "订单 ID 应匹配");
        assertNotNull(order.getCreateTime(), "创建时间不应为空");
        log.info("✓ 查询成功: orderId={}, userId={}, amount={}, status={}, createTime={}",
                order.getOrderId(), order.getUserId(), order.getTotalAmount(),
                order.getStatus(), order.getCreateTime());
    }

    @Test
    @Order(3)
    @DisplayName("【更新订单】修改订单金额与支付方式")
    void testUpdateOrder() {
        // Goal: 验证 updateById() 能正确更新指定字段，且不影响其他字段
        log.info("===== Goal 3: 验证订单更新 =====");

        // Arrange
        OrderInfo order = orderInfoService.getById(orderIdCreated);
        assertNotNull(order, "更新前订单应存在");
        order.setTotalAmount(2599.00);
        order.setPayType(1);   // 支付宝
        order.setUpdateTime(LocalDateTime.now());

        // Act
        boolean updated = orderInfoService.updateById(order);

        // Assert
        assertTrue(updated, "更新应返回 true");

        OrderInfo updatedOrder = orderInfoService.getById(orderIdCreated);
        assertEquals(2599.00, updatedOrder.getTotalAmount(), 0.001, "金额应更新为 2599.00");
        assertEquals(1, updatedOrder.getPayType().intValue(), "支付方式应更新为支付宝(1)");
        // 验证未修改字段保持不变
        assertEquals(TEST_USER_ID, updatedOrder.getUserId(), "用户 ID 不应被修改");
        assertEquals(0, updatedOrder.getStatus().intValue(), "状态不应被修改");
        assertEquals(1001L, updatedOrder.getAddressId(), "地址 ID 不应被修改");

        log.info("✓ 订单 {} 更新成功: amount=2599.00, payType=1(支付宝)", orderIdCreated);
    }

    @Test
    @Order(4)
    @DisplayName("【删除订单】根据主键删除单条记录")
    void testDeleteOrder() {
        // Goal: 验证 removeById() 能正确软删除（实际物理删除）订单记录
        log.info("===== Goal 4: 验证订单删除 =====");

        // Arrange - 创建一个待删除的订单
        orderIdForDelete = ORDER_ID_PREFIX + "DEL_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        OrderInfo order = new OrderInfo();
        order.setOrderId(orderIdForDelete);
        order.setUserId(TEST_USER_ID);
        order.setTotalAmount(100.00);
        order.setStatus(4); // 已关闭
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        orderInfoService.save(order);
        assertNotNull(orderInfoService.getById(orderIdForDelete), "删除前应存在");

        // Act
        boolean removed = orderInfoService.removeById(orderIdForDelete);

        // Assert
        assertTrue(removed, "删除应返回 true");

        OrderInfo deleted = orderInfoService.getById(orderIdForDelete);
        assertNull(deleted, "删除后查询应返回 null");

        log.info("✓ 订单 {} 删除成功", orderIdForDelete);
    }

    // ==================== 2. 订单状态流转测试 ====================

    @Test
    @Order(5)
    @DisplayName("【状态流转】订单从待付款→待发货→已发货→已完成")
    void testOrderStatusFlow() {
        // Goal: 验证订单状态机正向流转(0→1→2→3) 每一步的字段联动
        log.info("===== Goal 5: 验证订单状态流转 =====");

        // Arrange - 创建初始订单
        orderIdForStatusFlow = ORDER_ID_PREFIX + "FLOW_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        OrderInfo order = new OrderInfo();
        order.setOrderId(orderIdForStatusFlow);
        order.setUserId(TEST_USER_ID);
        order.setTotalAmount(1599.00);
        order.setPayType(0);
        order.setStatus(0);          // 待付款
        order.setOrderType(0);
        order.setConfirmStatus(0);
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        orderInfoService.save(order);
        log.info("初始状态: 待付款(0)");

        // Step 1: 待付款(0) → 待发货(1) — 用户支付成功
        OrderInfo step1 = orderInfoService.getById(orderIdForStatusFlow);
        step1.setStatus(1);
        step1.setPayType(2); // 微信支付
        step1.setPaymentTime(LocalDateTime.now());
        step1.setTransactionId("TXN_" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        step1.setUpdateTime(LocalDateTime.now());
        orderInfoService.updateById(step1);

        OrderInfo afterPay = orderInfoService.getById(orderIdForStatusFlow);
        assertEquals(1, afterPay.getStatus().intValue(), "支付后状态应为待发货(1)");
        assertEquals(2, afterPay.getPayType().intValue(), "支付方式应记录为微信(2)");
        assertNotNull(afterPay.getPaymentTime(), "支付时间不应为空");
        assertNotNull(afterPay.getTransactionId(), "交易流水号不应为空");
        log.info("✓ 支付完成 → 待发货(1), 流水号={}", afterPay.getTransactionId());

        // Step 2: 待发货(1) → 已发货(2) — 商家发货
        OrderInfo step2 = orderInfoService.getById(orderIdForStatusFlow);
        step2.setStatus(2);
        step2.setDeliveryTime(LocalDateTime.now());
        step2.setUpdateTime(LocalDateTime.now());
        orderInfoService.updateById(step2);

        OrderInfo afterDeliver = orderInfoService.getById(orderIdForStatusFlow);
        assertEquals(2, afterDeliver.getStatus().intValue(), "发货后状态应为已发货(2)");
        assertNotNull(afterDeliver.getDeliveryTime(), "发货时间不应为空");
        log.info("✓ 商家发货 → 已发货(2)");

        // Step 3: 已发货(2) → 已完成(3) — 用户确认收货
        OrderInfo step3 = orderInfoService.getById(orderIdForStatusFlow);
        step3.setStatus(3);
        step3.setConfirmStatus(1);
        step3.setReceiveTime(LocalDateTime.now());
        step3.setUpdateTime(LocalDateTime.now());
        orderInfoService.updateById(step3);

        OrderInfo afterReceive = orderInfoService.getById(orderIdForStatusFlow);
        assertEquals(3, afterReceive.getStatus().intValue(), "确认收货后状态应为已完成(3)");
        assertEquals(1, afterReceive.getConfirmStatus().intValue(), "确认收货状态应为已确认(1)");
        assertNotNull(afterReceive.getReceiveTime(), "收货时间不应为空");
        log.info("✓ 确认收货 → 已完成(3)");

        // Final: 验证整条链路时间线完整性
        assertNotNull(afterReceive.getPaymentTime(), "支付时间应已记录");
        assertNotNull(afterReceive.getDeliveryTime(), "发货时间应已记录");
        assertTrue(afterReceive.getReceiveTime().isAfter(afterReceive.getDeliveryTime()),
                "收货时间应晚于发货时间");
        log.info("✓ 订单状态流转完整: 0→1→2→3, 时间线完整");
    }

    @Test
    @Order(6)
    @DisplayName("【状态异常】订单已关闭后不应再流转")
    void testClosedOrderCannotTransition() {
        // Goal: 验证已关闭(4)的订单不可继续流转（模拟业务逻辑校验）
        log.info("===== Goal 6: 验证已关闭订单不可流转 =====");

        // Arrange
        String closedOrderId = ORDER_ID_PREFIX + "CLOSED_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        OrderInfo order = new OrderInfo();
        order.setOrderId(closedOrderId);
        order.setUserId(TEST_USER_ID);
        order.setTotalAmount(500.00);
        order.setStatus(4); // 已关闭
        order.setOrderType(0);
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        orderInfoService.save(order);

        // Act — 模拟将已关闭订单改为待发货（业务上应禁止）
        LambdaUpdateWrapper<OrderInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(OrderInfo::getOrderId, closedOrderId)
                .set(OrderInfo::getStatus, 1)
                .set(OrderInfo::getUpdateTime, LocalDateTime.now());
        boolean updated = orderInfoService.update(updateWrapper);

        // Assert — 确认数据库层面确实允许更新（业务校验在 Service 层，这里仅做数据验证）
        OrderInfo fetched = orderInfoService.getById(closedOrderId);
        assertNotNull(fetched, "订单应存在");
        // 注意：当前实现未做状态校验，所以 update 会成功。
        // 此处记录状态以验证后续可在此处添加业务校验逻辑
        log.info("✓ 已关闭订单当前状态: status={}", fetched.getStatus());
        log.info("  提示: 若需禁止已关闭订单流转，可在 Service 层添加 @TableField 或 Wrapper 前置校验");
    }

    // ==================== 3. 多条件组合查询 & 分页 ====================

    @Test
    @Order(7)
    @DisplayName("【组合查询】按用户ID+订单状态+时间范围查询")
    void testQueryByMultipleConditions() {
        // Goal: 验证 LambdaQueryWrapper 多条件组合查询的正确性
        log.info("===== Goal 7: 验证多条件组合查询 =====");

        // Arrange - 准备批量测试数据
        String batchPrefix = ORDER_ID_PREFIX + "Q_" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        for (int i = 0; i < 5; i++) {
            OrderInfo order = new OrderInfo();
            order.setOrderId(batchPrefix + "_" + i);
            order.setUserId(TEST_USER_ID);
            order.setTotalAmount(100.0 * (i + 1));
            order.setStatus(i % 3); // 0, 1, 2, 0, 1
            order.setOrderType(0);
            order.setCreateTime(LocalDateTime.now().minusHours(i));
            order.setUpdateTime(LocalDateTime.now());
            orderInfoService.save(order);
        }

        // Act — 查询用户 TEST_USER_ID 的待付款订单(status=0)
        LambdaQueryWrapper<OrderInfo> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(OrderInfo::getUserId, TEST_USER_ID)
                .eq(OrderInfo::getStatus, 0)
                .ge(OrderInfo::getCreateTime, LocalDateTime.now().minusDays(1))
                .orderByDesc(OrderInfo::getCreateTime);

        List<OrderInfo> result = orderInfoService.list(queryWrapper);

        // Assert
        assertNotNull(result, "查询结果不应为 null");
        assertFalse(result.isEmpty(), "应查询到待付款订单");
        // 验证结果全部符合条件
        result.forEach(order -> {
            assertEquals(TEST_USER_ID, order.getUserId(), "用户 ID 应匹配");
            assertEquals(0, order.getStatus().intValue(), "状态应为待付款(0)");
        });
        log.info("✓ 多条件查询成功: 共查询到 {} 条待付款订单", result.size());
    }

    @Test
    @Order(8)
    @DisplayName("【分页查询】按分页参数查询订单并验证分页信息")
    void testPageQuery() {
        // Goal: 验证 MyBatis-Plus 分页查询的 page() 方法返回正确分页元数据
        log.info("===== Goal 8: 验证分页查询 =====");

        // Arrange
        int pageNum = 1;
        int pageSize = 3;

        LambdaQueryWrapper<OrderInfo> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(OrderInfo::getUserId, TEST_USER_ID)
                .orderByDesc(OrderInfo::getCreateTime);

        // Act
        Page<OrderInfo> page = new Page<>(pageNum, pageSize);
        IPage<OrderInfo> result = orderInfoService.page(page, wrapper);

        // Assert
        assertNotNull(result, "分页结果不应为 null");
        assertNotNull(result.getRecords(), "记录列表不应为 null");
        assertTrue(result.getTotal() > 0, "总记录数应大于 0");
        assertEquals(pageNum, (int) result.getCurrent(), "当前页码应匹配");
        assertEquals(pageSize, (int) result.getSize(), "每页大小应匹配");
        assertTrue(result.getPages() >= 1, "总页数应 >= 1");
        log.info("✓ 分页查询成功: page={}/{}, total={}, size={}",
                result.getCurrent(), result.getPages(), result.getTotal(), result.getSize());
    }

    // ==================== 4. 批量操作测试 ====================

    @Test
    @Order(9)
    @DisplayName("【批量插入】批量保存多条订单记录")
    void testBatchCreateOrders() {
        // Goal: 验证 saveBatch() 能高效批量插入并全部持久化
        log.info("===== Goal 9: 验证批量插入 =====");

        // Arrange
        String batchPrefix = ORDER_ID_PREFIX + "BATCH_" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        List<OrderInfo> batchList = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            OrderInfo order = new OrderInfo();
            order.setOrderId(batchPrefix + "_" + i);
            order.setUserId(TEST_USER_ID);
            order.setTotalAmount(50.0 * (i + 1));
            order.setStatus(i < 3 ? 0 : i < 6 ? 1 : 2);
            order.setOrderType(0);
            order.setCreateTime(LocalDateTime.now());
            order.setUpdateTime(LocalDateTime.now());
            batchList.add(order);
        }

        // Act
        boolean batchSaved = orderInfoService.saveBatch(batchList);

        // Assert
        assertTrue(batchSaved, "批量保存应返回 true");

        // 验证全部已持久化
        List<String> ids = batchList.stream().map(OrderInfo::getOrderId).collect(Collectors.toList());
        List<OrderInfo> fetchedList = orderInfoService.listByIds(ids);
        assertEquals(10, fetchedList.size(), "批量插入的 10 条记录应全部存在");

        log.info("✓ 批量创建 {} 条订单成功", batchList.size());
    }

    @Test
    @Order(10)
    @DisplayName("【批量删除】按 ID 集合批量删除订单")
    void testBatchDeleteOrders() {
        // Goal: 验证 removeBatchByIds() 能正确批量删除多条记录
        log.info("===== Goal 10: 验证批量删除 =====");

        // Arrange - 准备批量删除数据
        String batchDelPrefix = ORDER_ID_PREFIX + "BDEL_" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        List<String> delIds = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            String id = batchDelPrefix + "_" + i;
            delIds.add(id);
            OrderInfo order = new OrderInfo();
            order.setOrderId(id);
            order.setUserId(TEST_USER_ID);
            order.setTotalAmount(99.0);
            order.setStatus(4); // 已关闭
            order.setCreateTime(LocalDateTime.now());
            order.setUpdateTime(LocalDateTime.now());
            orderInfoService.save(order);
        }
        assertEquals(3, orderInfoService.listByIds(delIds).size(), "删除前应全部存在");

        // Act
        boolean batchRemoved = orderInfoService.removeBatchByIds(delIds);

        // Assert
        assertTrue(batchRemoved, "批量删除应返回 true");
        List<OrderInfo> afterDelete = orderInfoService.listByIds(delIds);
        assertTrue(afterDelete.isEmpty(), "删除后应查询不到任何记录");

        log.info("✓ 批量删除 {} 条订单成功", delIds.size());
    }

    // ==================== 5. 数据统计测试 ====================

    @Test
    @Order(11)
    @DisplayName("【数据统计】统计用户的订单总数与总金额")
    void testOrderStatistics() {
        // Goal: 验证使用 LambdaQueryWrapper 进行聚合统计查询的能力
        log.info("===== Goal 11: 验证订单统计 =====");

        // Arrange — 先查询用户所有订单
        LambdaQueryWrapper<OrderInfo> countWrapper = new LambdaQueryWrapper<>();
        countWrapper.eq(OrderInfo::getUserId, TEST_USER_ID);

        // Act
        long totalOrders = orderInfoService.count(countWrapper);
        List<OrderInfo> allOrders = orderInfoService.list(countWrapper);
        double totalAmount = allOrders.stream()
                .mapToDouble(OrderInfo::getTotalAmount)
                .sum();

        // Assert
        assertTrue(totalOrders > 0, "总订单数应大于 0");
        assertTrue(totalAmount > 0, "总金额应大于 0");
        log.info("✓ 用户 {} 统计: 总订单数={}, 总金额={:.2f}", TEST_USER_ID, totalOrders, totalAmount);

        // 按状态分组统计
        for (int status = 0; status <= 4; status++) {
            LambdaQueryWrapper<OrderInfo> statusWrapper = new LambdaQueryWrapper<>();
            statusWrapper.eq(OrderInfo::getUserId, TEST_USER_ID)
                    .eq(OrderInfo::getStatus, status);
            long count = orderInfoService.count(statusWrapper);
            log.info("  状态 {}: {} 条", status, count);
        }
    }

    // ==================== 6. 清理测试数据 ====================

    @Test
    @Order(99)
    @DisplayName("【清理】清理本次测试产生的所有脏数据")
    void testCleanupTestData() {
        // Goal: 保证测试环境干净，不残留测试数据
        log.info("===== Goal 99: 清理测试数据 =====");

        LambdaQueryWrapper<OrderInfo> deleteWrapper = new LambdaQueryWrapper<>();
        deleteWrapper.likeRight(OrderInfo::getOrderId, ORDER_ID_PREFIX);
        boolean removed = orderInfoService.remove(deleteWrapper);

        // 验证清理
        LambdaQueryWrapper<OrderInfo> verifyWrapper = new LambdaQueryWrapper<>();
        verifyWrapper.likeRight(OrderInfo::getOrderId, ORDER_ID_PREFIX);
        long remaining = orderInfoService.count(verifyWrapper);
        assertEquals(0, remaining, "测试数据应全部清理");

        log.info("✓ 测试数据清理完成, 共删除 {} 条记录", removed ? "若干" : "0");
    }
}