package itcast.cloud.mall.services.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.services.order.domain.entity.OrderItems;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 订单商品明细(OrderItems) Service 层单元测试
 *
 * <p><b>测 试 目 标</b></p>
 * <ol>
 *   <li>验证商品明细基础 CRUD 操作的正确性</li>
 *   <li>验证按订单 ID 查询商品明细列表的关联查询</li>
 *   <li>验证商品明细的批量操作（批量插入、批量删除）</li>
 *   <li>验证金额计算逻辑（单价 × 数量 = 金额）</li>
 *   <li>验证按 SKU 的统计查询（销售数量、金额汇总）</li>
 *   <li>验证数据完整性约束（空值、边界值）</li>
 * </ol>
 *
 * @author Yjson
 * @since 2026-07-25
 */
@Slf4j
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IOrderItemsServiceTest {

    @Autowired
    private IOrderItemsService orderItemsService;

    // ==================== 测试数据常量 ====================
    private static final String TEST_ORDER_ID = "UT_ORDER_ITEMS_TEST";
    private static final Long TEST_SKU_ID = 888888L;
    private static final String TEST_SKU_NAME = "测试商品-智能手表";
    private static Long createdItemId;

    // ==================== 1. 基础 CRUD 测试 ====================

    @Test
    @Order(1)
    @DisplayName("【创建明细】保存单条商品明细并验证自动回填主键")
    void testCreateOrderItem() {
        // Goal: 验证 save() 能正确插入商品明细，且自增主键自动回填
        log.info("===== Goal 1: 验证商品明细创建 =====");

        // Arrange
        OrderItems item = new OrderItems();
        item.setOrderId(TEST_ORDER_ID);
        item.setSkuId(TEST_SKU_ID);
        item.setSkuName(TEST_SKU_NAME);
        item.setPrice(1299.00);
        item.setQuantity(2);
        item.setAmount(2598.00); // 1299 × 2
        item.setImage("https://example.com/watch.jpg");

        // Act
        boolean saved = orderItemsService.save(item);

        // Assert
        assertTrue(saved, "保存应返回 true");
        assertNotNull(item.getId(), "自增主键应自动回填");
        createdItemId = item.getId();
        assertTrue(createdItemId > 0, "主键应为正整数");

        OrderItems fetched = orderItemsService.getById(createdItemId);
        assertNotNull(fetched, "应能从数据库查询到刚创建的明细");
        assertEquals(TEST_ORDER_ID, fetched.getOrderId(), "订单 ID 应一致");
        assertEquals(TEST_SKU_ID, fetched.getSkuId(), "SKU ID 应一致");
        assertEquals(2, fetched.getQuantity().intValue(), "数量应一致");
        assertEquals(2598.00, fetched.getAmount(), 0.001, "金额应一致");

        log.info("✓ 商品明细创建成功: id={}, sku={}, price={}, qty={}, amount={}",
                createdItemId, TEST_SKU_NAME, 1299.00, 2, 2598.00);
    }

    @Test
    @Order(2)
    @DisplayName("【查询明细】根据主键查询单条商品明细")
    void testGetOrderItemById() {
        // Goal: 验证 getById() 能正确返回完整商品明细
        log.info("===== Goal 2: 验证主键查询 =====");

        // Act
        OrderItems item = orderItemsService.getById(createdItemId);

        // Assert
        assertNotNull(item, "商品明细应存在");
        assertEquals(createdItemId, item.getId(), "ID 应匹配");
        assertEquals(TEST_ORDER_ID, item.getOrderId(), "订单 ID 应匹配");
        assertNotNull(item.getSkuName(), "商品名称不应为空");
        assertNotNull(item.getPrice(), "价格不应为空");
        log.info("✓ 查询成功: id={}, orderId={}, sku={}, price={}, qty={}",
                item.getId(), item.getOrderId(), item.getSkuName(),
                item.getPrice(), item.getQuantity());
    }

    @Test
    @Order(3)
    @DisplayName("【更新明细】修改商品数量与金额")
    void testUpdateOrderItem() {
        // Goal: 验证 updateById() 能正确更新数量与金额字段
        log.info("===== Goal 3: 验证商品明细更新 =====");

        // Arrange
        OrderItems item = orderItemsService.getById(createdItemId);
        assertNotNull(item, "更新前明细应存在");
        // 修改：数量从 2 → 3，金额从 2598 → 3897
        item.setQuantity(3);
        item.setAmount(3897.00);

        // Act
        boolean updated = orderItemsService.updateById(item);

        // Assert
        assertTrue(updated, "更新应返回 true");

        OrderItems updatedItem = orderItemsService.getById(createdItemId);
        assertEquals(3, updatedItem.getQuantity().intValue(), "数量应更新为 3");
        assertEquals(3897.00, updatedItem.getAmount(), 0.001, "金额应更新为 3897.00");
        // 验证未修改字段保持不变
        assertEquals(TEST_SKU_ID, updatedItem.getSkuId(), "SKU ID 不应被修改");
        assertEquals(1299.00, updatedItem.getPrice(), 0.001, "单价不应被修改");

        log.info("✓ 商品明细 {} 更新成功: qty=2→3, amount=2598→3897", createdItemId);
    }

    @Test
    @Order(4)
    @DisplayName("【删除明细】根据主键删除单条商品明细")
    void testDeleteOrderItem() {
        // Goal: 验证 removeById() 能正确删除商品明细
        log.info("===== Goal 4: 验证商品明细删除 =====");

        // Arrange - 创建一条待删除的明细
        OrderItems delItem = new OrderItems();
        delItem.setOrderId(TEST_ORDER_ID + "_DEL");
        delItem.setSkuId(999999L);
        delItem.setSkuName("待删除商品");
        delItem.setPrice(100.00);
        delItem.setQuantity(1);
        delItem.setAmount(100.00);
        orderItemsService.save(delItem);
        Long delId = delItem.getId();
        assertNotNull(orderItemsService.getById(delId), "删除前应存在");

        // Act
        boolean removed = orderItemsService.removeById(delId);

        // Assert
        assertTrue(removed, "删除应返回 true");
        assertNull(orderItemsService.getById(delId), "删除后查询应返回 null");

        log.info("✓ 商品明细 {} 删除成功", delId);
    }

    // ==================== 2. 按订单查询 ====================

    @Test
    @Order(5)
    @DisplayName("【按订单查询】查询指定订单的所有商品明细列表")
    void testGetItemsByOrderId() {
        // Goal: 验证通过 LambdaQueryWrapper 按订单 ID 查询关联商品明细
        log.info("===== Goal 5: 验证按订单查询商品明细 =====");

        // Arrange - 为同一个订单创建多条商品明细
        String multiOrderId = TEST_ORDER_ID + "_MULTI";
        List<OrderItems> itemsList = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            OrderItems item = new OrderItems();
            item.setOrderId(multiOrderId);
            item.setSkuId(TEST_SKU_ID + i);
            item.setSkuName(TEST_SKU_NAME + "_V" + i);
            item.setPrice(100.0 * (i + 1));
            item.setQuantity(i + 1);
            item.setAmount(item.getPrice() * item.getQuantity());
            itemsList.add(item);
        }
        orderItemsService.saveBatch(itemsList);

        // Act
        LambdaQueryWrapper<OrderItems> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(OrderItems::getOrderId, multiOrderId)
                .orderByAsc(OrderItems::getSkuId);
        List<OrderItems> result = orderItemsService.list(queryWrapper);

        // Assert
        assertNotNull(result, "查询结果不应为 null");
        assertEquals(3, result.size(), "应查询到 3 条商品明细");
        result.forEach(item -> assertEquals(multiOrderId, item.getOrderId(), "订单 ID 应一致"));
        // 验证按 SKU_ID 升序排列
        for (int i = 1; i < result.size(); i++) {
            assertTrue(result.get(i).getSkuId() > result.get(i - 1).getSkuId(),
                    "应按 SKU_ID 升序排列");
        }
        log.info("✓ 订单 {} 查询到 {} 件商品明细", multiOrderId, result.size());
        result.forEach(item -> log.info("   - skuName={}, price={}, qty={}, amount={}",
                item.getSkuName(), item.getPrice(), item.getQuantity(), item.getAmount()));
    }

    // ==================== 3. 金额计算验证 ====================

    @Test
    @Order(6)
    @DisplayName("【金额计算】验证单价×数量=金额的基本业务规则")
    void testAmountCalculation() {
        // Goal: 验证商品金额 = 单价 × 数量 的业务规则
        log.info("===== Goal 6: 验证金额计算规则 =====");

        // Arrange & Act
        double[][] testCases = {
                {99.00, 1, 99.00},
                {199.00, 3, 597.00},
                {0.01, 100, 1.00},
                {999.99, 0, 0.00},    // 数量为 0 的边界情况
                {1234.56, -1, -1234.56} // 负数数量（异常数据）
        };

        for (double[] tc : testCases) {
            double price = tc[0];
            int quantity = (int) tc[1];
            double expectedAmount = tc[2];

            OrderItems item = new OrderItems();
            item.setOrderId(TEST_ORDER_ID + "_CALC");
            item.setSkuId(999999L);
            item.setSkuName("金额计算测试商品");
            item.setPrice(price);
            item.setQuantity(quantity);
            item.setAmount(price * quantity);
            orderItemsService.save(item);

            OrderItems fetched = orderItemsService.getById(item.getId());
            assertNotNull(fetched, "保存后应能查询到");
            assertEquals(expectedAmount, fetched.getAmount(), 0.001,
                    String.format("金额计算: %.2f × %d = %.2f", price, quantity, expectedAmount));

            // 清理
            orderItemsService.removeById(item.getId());
        }

        log.info("✓ 所有金额计算用例验证通过");
    }

    // ==================== 4. 批量操作测试 ====================

    @Test
    @Order(7)
    @DisplayName("【批量插入】批量保存多条商品明细")
    void testBatchCreateItems() {
        // Goal: 验证 saveBatch() 能正确批量插入多条商品明细
        log.info("===== Goal 7: 验证批量插入商品明细 =====");

        // Arrange
        String batchOrderId = TEST_ORDER_ID + "_BATCH";
        List<OrderItems> batchList = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            OrderItems item = new OrderItems();
            item.setOrderId(batchOrderId);
            item.setSkuId(100000L + i);
            item.setSkuName("批量商品-" + i);
            item.setPrice(50.0 * (i + 1));
            item.setQuantity(2);
            item.setAmount(100.0 * (i + 1));
            batchList.add(item);
        }

        // Act
        boolean batchSaved = orderItemsService.saveBatch(batchList);

        // Assert
        assertTrue(batchSaved, "批量保存应返回 true");

        // 验证全部已持久化
        List<Long> ids = batchList.stream().map(OrderItems::getId).collect(Collectors.toList());
        assertEquals(5, ids.size(), "应生成 5 个主键");
        List<OrderItems> fetchedList = orderItemsService.listByIds(ids);
        assertEquals(5, fetchedList.size(), "批量插入的 5 条记录应全部存在");

        log.info("✓ 批量创建 {} 条商品明细成功", batchList.size());
    }

    @Test
    @Order(8)
    @DisplayName("【批量删除】按 ID 集合批量删除商品明细")
    void testBatchDeleteItems() {
        // Goal: 验证 removeBatchByIds() 能正确批量删除
        log.info("===== Goal 8: 验证批量删除商品明细 =====");

        // Arrange
        List<OrderItems> delList = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            OrderItems item = new OrderItems();
            item.setOrderId(TEST_ORDER_ID + "_BDEL");
            item.setSkuId(200000L + i);
            item.setSkuName("待批量删除-" + i);
            item.setPrice(10.0);
            item.setQuantity(1);
            item.setAmount(10.0);
            orderItemsService.save(item);
            delList.add(item);
        }
        List<Long> delIds = delList.stream().map(OrderItems::getId).collect(Collectors.toList());
        assertEquals(3, orderItemsService.listByIds(delIds).size(), "删除前应全部存在");

        // Act
        boolean batchRemoved = orderItemsService.removeBatchByIds(delIds);

        // Assert
        assertTrue(batchRemoved, "批量删除应返回 true");
        List<OrderItems> afterDelete = orderItemsService.listByIds(delIds);
        assertTrue(afterDelete.isEmpty(), "删除后应查询不到任何记录");

        log.info("✓ 批量删除 {} 条商品明细成功", delIds.size());
    }

    // ==================== 5. 统计查询 ====================

    @Test
    @Order(9)
    @DisplayName("【统计查询】统计指定 SKU 的销售数量和金额")
    void testSkuSalesStatistics() {
        // Goal: 验证对特定 SKU 的销售数据进行统计汇总
        log.info("===== Goal 9: 验证 SKU 销售统计 =====");

        // Arrange - 为特定 SKU 创建多条销售记录
        Long statSkuId = 777777L;
        String statOrderId = TEST_ORDER_ID + "_STAT";
        int[] quantities = {2, 1, 3, 5, 2};
        double unitPrice = 299.00;

        for (int i = 0; i < quantities.length; i++) {
            OrderItems item = new OrderItems();
            item.setOrderId(statOrderId + "_" + i);
            item.setSkuId(statSkuId);
            item.setSkuName("统计测试商品");
            item.setPrice(unitPrice);
            item.setQuantity(quantities[i]);
            item.setAmount(unitPrice * quantities[i]);
            orderItemsService.save(item);
        }

        // Act
        LambdaQueryWrapper<OrderItems> statWrapper = new LambdaQueryWrapper<>();
        statWrapper.eq(OrderItems::getSkuId, statSkuId);
        List<OrderItems> skuItems = orderItemsService.list(statWrapper);

        // Assert
        assertFalse(skuItems.isEmpty(), "应查询到 SKU 的销售记录");

        long totalQty = skuItems.stream().mapToLong(OrderItems::getQuantity).sum();
        double totalAmount = skuItems.stream().mapToDouble(OrderItems::getAmount).sum();
        int expectedTotalQty = 13; // 2+1+3+5+2

        assertEquals(expectedTotalQty, totalQty, "总销售数量应正确");
        assertEquals(unitPrice * expectedTotalQty, totalAmount, 0.001, "总销售金额应正确");

        log.info("✓ SKU {} 统计: 销售 {} 笔, 总数量={}, 总金额={:.2f}",
                statSkuId, skuItems.size(), totalQty, totalAmount);
    }

    // ==================== 6. 数据完整性 ====================

    @Test
    @Order(10)
    @DisplayName("【数据完整性】验证必填字段不允许为空")
    void testNotNullConstraints() {
        // Goal: 验证数据库层面 NOT NULL 约束是否生效
        log.info("===== Goal 10: 验证数据完整性约束 =====");

        // 验证 order_id 为空的情况
        OrderItems itemWithoutOrderId = new OrderItems();
        itemWithoutOrderId.setSkuId(123456L);
        itemWithoutOrderId.setSkuName("无订单商品");
        itemWithoutOrderId.setPrice(100.00);
        itemWithoutOrderId.setQuantity(1);
        itemWithoutOrderId.setAmount(100.00);

        assertThrows(Exception.class, () -> {
            orderItemsService.save(itemWithoutOrderId);
        }, "order_id 为空时应抛出异常");

        log.info("✓ 数据完整性约束验证通过: order_id 为 NOT NULL");
    }

    @Test
    @Order(11)
    @DisplayName("【空结果集】查询不存在的订单 ID 应返回空列表")
    void testQueryNonExistentOrder() {
        // Goal: 验证查询不存在的关联数据时行为正确
        log.info("===== Goal 11: 验证空结果集查询 =====");

        // Act
        LambdaQueryWrapper<OrderItems> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(OrderItems::getOrderId, "ORDER_DOES_NOT_EXIST_XYZ");
        List<OrderItems> result = orderItemsService.list(wrapper);

        // Assert
        assertNotNull(result, "查询结果不应为 null");
        assertTrue(result.isEmpty(), "不存在的订单应返回空列表");

        log.info("✓ 空结果集查询正确: 返回空列表而非 null");
    }

    @Test
    @Order(12)
    @DisplayName("【分页查询】按条件分页查询商品明细")
    void testPageQueryItems() {
        // Goal: 验证分页查询商品明细的正确性
        log.info("===== Goal 12: 验证商品明细分页查询 =====");

        // Arrange
        String pageOrderId = TEST_ORDER_ID + "_PAGE";
        for (int i = 0; i < 7; i++) {
            OrderItems item = new OrderItems();
            item.setOrderId(pageOrderId);
            item.setSkuId(300000L + i);
            item.setSkuName("分页商品-" + i);
            item.setPrice(100.00);
            item.setQuantity(1);
            item.setAmount(100.00);
            orderItemsService.save(item);
        }

        // Act
        Page<OrderItems> page = new Page<>(1, 3);
        LambdaQueryWrapper<OrderItems> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(OrderItems::getOrderId, pageOrderId)
                .orderByAsc(OrderItems::getSkuId);

        IPage<OrderItems> result = orderItemsService.page(page, wrapper);

        // Assert
        assertNotNull(result, "分页结果不应为 null");
        assertEquals(7, result.getTotal(), "总记录数应为 7");
        assertEquals(3, result.getRecords().size(), "当前页应返回 3 条");
        assertEquals(3, result.getPages(), "总页数应为 3");

        log.info("✓ 分页查询成功: page={}/{}, total={}, records={}",
                result.getCurrent(), result.getPages(), result.getTotal(), result.getRecords().size());
    }

    // ==================== 7. 清理测试数据 ====================

    @Test
    @Order(99)
    @DisplayName("【清理】清理本次测试产生的所有脏数据")
    void testCleanupTestData() {
        // Goal: 保证测试环境干净，不残留测试数据
        log.info("===== Goal 99: 清理测试数据 =====");

        LambdaQueryWrapper<OrderItems> deleteWrapper = new LambdaQueryWrapper<>();
        deleteWrapper.likeRight(OrderItems::getOrderId, TEST_ORDER_ID);
        boolean removed = orderItemsService.remove(deleteWrapper);

        // 验证清理
        LambdaQueryWrapper<OrderItems> verifyWrapper = new LambdaQueryWrapper<>();
        verifyWrapper.likeRight(OrderItems::getOrderId, TEST_ORDER_ID);
        long remaining = orderItemsService.count(verifyWrapper);
        assertEquals(0, remaining, "测试数据应全部清理");

        log.info("✓ 测试数据清理完成, 共删除 {} 条记录", removed ? "若干" : "0");
    }
}