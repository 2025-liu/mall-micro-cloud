# 购物车模块实战指南

> 基于Spring Boot 3.3.2 + MyBatis-Plus 的电商购物车系统设计与实现

---

## 目录

- [模块概述](#模块概述)
- [题目列表](#题目列表)
- [题目详解](#题目详解)

---

## 模块概述

购物车是电商系统的核心模块之一，承担着商品暂存、数量调整、价格计算、促销优惠等关键功能。本模块基于场景驱动，从简单到复杂，全面覆盖购物车业务实现。

### 业务流程图

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                           购物车核心业务流程                                   │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│   ┌──────────┐    ┌──────────┐    ┌──────────┐    ┌──────────┐            │
│   │ 浏览商品  │───▶│ 加入购物车 │───▶│ 修改数量  │───▶│ 结算下单  │            │
│   └──────────┘    └──────────┘    └──────────┘    └──────────┘            │
│        │               │               │               │                  │
│        ▼               ▼               ▼               ▼                  │
│   ┌──────────┐    ┌──────────┐    ┌──────────┐    ┌──────────┐            │
│   │ 商品详情  │    │ 选择规格  │    │ 删除商品  │    │ 选择地址  │            │
│   └──────────┘    └──────────┘    └──────────┘    └──────────┘            │
│                                                                             │
│   未登录用户: Browser(前端) ──────▶ Redis(SessionKey) ──────▶ 合并登录      │
│                                                                             │
│   已登录用户: Browser(前端) ──────▶ Redis(UserId) ──────▶ MySQL持久化        │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## 题目列表

| 序号 | 场景分类 | 题目名称 | 难度 |
|------|----------|----------|------|
| 1 | 基础场景 | 未登录用户添加商品到购物车 | ⭐ |
| 2 | 基础场景 | 已登录用户添加商品到购物车 | ⭐ |
| 3 | 基础场景 | 查询购物车列表 | ⭐⭐ |
| 4 | 基础场景 | 修改购物车商品数量 | ⭐⭐ |
| 5 | 基础场景 | 删除购物车商品 | ⭐⭐ |
| 6 | 进阶场景 | 未登录/已登录购物车合并 | ⭐⭐⭐ |
| 7 | 进阶场景 | 购物车商品选中/全选功能 | ⭐⭐ |
| 8 | 进阶场景 | 购物车价格实时计算 | ⭐⭐⭐ |
| 9 | 进阶场景 | 购物车商品库存校验 | ⭐⭐⭐ |
| 10 | 进阶场景 | 购物车商品失效处理 | ⭐⭐⭐ |
| 11 | 复杂场景 | 购物车优惠计算（满减/折扣） | ⭐⭐⭐⭐ |
| 12 | 复杂场景 | 购物车商品分组展示 | ⭐⭐⭐ |
| 13 | 复杂场景 | 购物车数据同步策略 | ⭐⭐⭐⭐ |
| 14 | 复杂场景 | 购物车缓存一致性保证 | ⭐⭐⭐⭐ |
| 15 | 异常场景 | 购物车商品超卖处理 | ⭐⭐⭐⭐ |
| 16 | 异常场景 | 购物车并发修改冲突 | ⭐⭐⭐⭐ |
| 17 | 异常场景 | 购物车数据丢失恢复 | ⭐⭐⭐ |
| 18 | 优化场景 | 购物车懒加载与分页 | ⭐⭐⭐ |
| 19 | 优化场景 | 购物车热点数据处理 | ⭐⭐⭐⭐ |
| 20 | 扩展场景 | 购物车分享功能 | ⭐⭐⭐ |

---

## 题目详解

---

### 题目1：未登录用户添加商品到购物车

#### 📝 用户故事

> 作为一个**未登录用户**，我希望能够在不登录的情况下将商品添加到购物车，以便后续统一登录结算。

#### 🎯 业务场景描述

用户浏览商品详情页，选择商品规格（颜色、尺寸等）和数量后，点击"加入购物车"按钮。系统需要：
1. 生成临时购物车标识（基于浏览器Session或设备ID）
2. 将商品信息存入临时存储（Redis）
3. 返回添加成功提示

#### 🧠 实现思维链路

```
用户点击"加入购物车"
        │
        ▼
┌───────────────────┐
│ 判断用户登录状态    │
└───────────────────┘
        │
        │ 未登录
        ▼
┌───────────────────┐
│ 生成临时Key       │
│ (user-key:UUID)   │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 查询商品信息       │
│ (SKU详情、价格)   │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 校验库存         │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 存入Redis Hash    │
│ Key: user-key     │
│ Field: skuId      │
│ Value: CartItem   │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 设置过期时间      │
│ (7-30天)         │
└───────────────────┘
        │
        ▼
   返回成功响应
```

#### 🔗 数据流全链路

```
┌─────────────┐     ┌─────────────┐     ┌─────────────┐     ┌─────────────┐
│  前端请求    │────▶│ Controller  │────▶│  Service    │────▶│   Redis     │
│  (skuId,num)│     │  参数校验    │     │  业务处理    │     │  数据存储    │
└─────────────┘     └─────────────┘     └─────────────┘     └─────────────┘
                           │                    │
                           │                    ▼
                           │           ┌─────────────┐
                           │           │ Feign调用   │
                           │           │ 商品服务    │
                           │           └─────────────┘
                           │                    │
                           ▼                    ▼
                    ┌─────────────┐     ┌─────────────┐
                    │  Cookie     │     │ 商品DTO     │
                    │  存user-key │     │ (价格、名称) │
                    └─────────────┘     └─────────────┘
```

#### 💻 具体代码实现

<details>
<summary><b>📁 CartController.java - 控制器层</b></summary>

```java
package itcast.cloud.mall.services.cart.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.cart.dto.CartItemAddDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.cart.service.ICartService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * 购物车控制器
 * @author Yjson
 * @date 2026/6/17
 */
@Tag(name = "购物车模块", description = "购物车相关接口")
@RestController
@RequestMapping("/cart")
public class CartController {

    private static final String TEMP_CART_KEY = "cart_temp_key";
    private static final int COOKIE_EXPIRE = 60 * 60 * 24 * 30; // 30天

    @Autowired
    private ICartService cartService;

    @Operation(summary = "添加商品到购物车", description = "未登录用户使用临时key，已登录用户使用userId")
    @PostMapping("/add")
    public Result<Void> addToCart(
            @RequestBody CartItemAddDTO addDTO,
            HttpServletRequest request,
            HttpServletResponse response) {

        // 获取或创建临时购物车key
        String cartKey = getOrCreateCartKey(request, response);

        cartService.addToCart(cartKey, addDTO);

        return Result.success();
    }

    /**
     * 获取或创建购物车Key
     * 优先从Cookie获取，不存在则创建新的
     */
    private String getOrCreateCartKey(HttpServletRequest request, HttpServletResponse response) {
        // 1. 尝试从Cookie获取
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (TEMP_CART_KEY.equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }

        // 2. 创建新的临时key
        String tempKey = UUID.randomUUID().toString().replace("-", "");

        // 3. 写入Cookie
        Cookie cookie = new Cookie(TEMP_CART_KEY, tempKey);
        cookie.setDomain("mall.com"); // 设置域名
        cookie.setPath("/");
        cookie.setMaxAge(COOKIE_EXPIRE);
        cookie.setHttpOnly(true);
        response.addCookie(cookie);

        return tempKey;
    }
}
```
</details>

<details>
<summary><b>📁 ICartService.java - 服务接口</b></summary>

```java
package itcast.cloud.mall.services.cart.service;

import itcast.cloud.mall.api.cart.dto.CartItemAddDTO;
import itcast.cloud.mall.api.cart.vo.CartVO;

/**
 * 购物车服务接口
 * @author Yjson
 * @date 2026/6/17
 */
public interface ICartService {

    /**
     * 添加商品到购物车
     * @param cartKey 购物车标识（临时key或userId）
     * @param addDTO 添加的商品信息
     */
    void addToCart(String cartKey, CartItemAddDTO addDTO);

    /**
     * 获取购物车列表
     * @param cartKey 购物车标识
     * @return 购物车信息
     */
    CartVO getCart(String cartKey);
}
```
</details>

<details>
<summary><b>📁 CartServiceImpl.java - 服务实现</b></summary>

```java
package itcast.cloud.mall.services.cart.service.impl;

import itcast.cloud.mall.api.cart.dto.CartItemAddDTO;
import itcast.cloud.mall.api.cart.vo.CartItemVO;
import itcast.cloud.mall.api.cart.vo.CartVO;
import itcast.cloud.mall.api.product.dto.SkuInfoDTO;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.services.cart.service.ICartService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.BoundHashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 购物车服务实现
 * @author Yjson
 * @date 2026/6/17
 */
@Service
public class CartServiceImpl implements ICartService {

    private static final String CART_PREFIX = "cart:";
    private static final long CART_EXPIRE_DAYS = 30; // 临时购物车30天过期

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ProductFeignClient productFeignClient; // Feign调用商品服务

    @Override
    public void addToCart(String cartKey, CartItemAddDTO addDTO) {
        // 1. 构建Redis Key
        String redisKey = CART_PREFIX + cartKey;
        BoundHashOperations<String, String, String> hashOps = redisTemplate.boundHashOps(redisKey);

        // 2. 查询商品信息（远程调用商品服务）
        SkuInfoDTO skuInfo = productFeignClient.getSkuInfo(addDTO.getSkuId());
        if (skuInfo == null) {
            throw new BusinessException("商品不存在");
        }

        // 3. 校验库存
        if (skuInfo.getStock() < addDTO.getNum()) {
            throw new BusinessException("商品库存不足");
        }

        // 4. 检查购物车是否已有该商品
        String skuIdStr = addDTO.getSkuId().toString();
        CartItemVO existItem = null;

        if (hashOps.hasKey(skuIdStr)) {
            // 4.1 已存在，更新数量
            String existJson = hashOps.get(skuIdStr);
            existItem = JsonUtils.toObject(existJson, CartItemVO.class);
            existItem.setNum(existItem.getNum() + addDTO.getNum());
        } else {
            // 4.2 不存在，新增商品
            existItem = buildCartItem(skuInfo, addDTO);
        }

        // 5. 存入Redis
        hashOps.put(skuIdStr, JsonUtils.toJson(existItem));

        // 6. 设置过期时间（临时购物车）
        if (!isUserCart(cartKey)) {
            hashOps.expire(CART_EXPIRE_DAYS, TimeUnit.DAYS);
        }
    }

    @Override
    public CartVO getCart(String cartKey) {
        String redisKey = CART_PREFIX + cartKey;
        BoundHashOperations<String, String, String> hashOps = redisTemplate.boundHashOps(redisKey);

        List<String> values = hashOps.values();
        List<CartItemVO> items = new ArrayList<>();

        for (String json : values) {
            CartItemVO item = JsonUtils.toObject(json, CartItemVO.class);
            items.add(item);
        }

        CartVO cartVO = new CartVO();
        cartVO.setItems(items);
        return cartVO;
    }

    /**
     * 构建购物车项
     */
    private CartItemVO buildCartItem(SkuInfoDTO skuInfo, CartItemAddDTO addDTO) {
        CartItemVO item = new CartItemVO();
        item.setSkuId(skuInfo.getId());
        item.setSkuName(skuInfo.getSkuName());
        item.setPrice(skuInfo.getPrice());
        item.setNum(addDTO.getNum());
        item.setImage(skuInfo.getSkuDefaultImg());
        item.setChecked(true); // 默认选中
        return item;
    }

    /**
     * 判断是否为用户购物车
     */
    private boolean isUserCart(String cartKey) {
        return cartKey.startsWith("user_");
    }
}
```
</details>

<details>
<summary><b>📁 CartItemAddDTO.java - 数据传输对象</b></summary>

```java
package itcast.cloud.mall.api.cart.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 购物车添加商品DTO
 * @author Yjson
 * @date 2026/6/17
 */
@Data
@Schema(description = "购物车添加商品请求")
public class CartItemAddDTO {

    @NotNull(message = "商品SKU ID不能为空")
    @Schema(description = "商品SKU ID", example = "1001")
    private Long skuId;

    @NotNull(message = "商品数量不能为空")
    @Min(value = 1, message = "商品数量必须大于0")
    @Schema(description = "商品数量", example = "1")
    private Integer num;
}
```
</details>

<details>
<summary><b>📁 CartItemVO.java - 视图对象</b></summary>

```java
package itcast.cloud.mall.api.cart.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 购物车项VO
 * @author Yjson
 * @date 2026/6/17
 */
@Data
@Schema(description = "购物车商品项")
public class CartItemVO {

    @Schema(description = "商品SKU ID")
    private Long skuId;

    @Schema(description = "商品名称")
    private String skuName;

    @Schema(description = "商品图片")
    private String image;

    @Schema(description = "商品单价")
    private BigDecimal price;

    @Schema(description = "商品数量")
    private Integer num;

    @Schema(description = "小计金额")
    private BigDecimal totalPrice;

    @Schema(description = "是否选中")
    private Boolean checked;

    @Schema(description = "是否有库存")
    private Boolean hasStock;

    /**
     * 计算小计金额
     */
    public BigDecimal getTotalPrice() {
        if (price != null && num != null) {
            return price.multiply(new BigDecimal(num));
        }
        return BigDecimal.ZERO;
    }
}
```
</details>

<details>
<summary><b>📁 CartVO.java - 购物车视图对象</b></summary>

```java
package itcast.cloud.mall.api.cart.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 购物车VO
 * @author Yjson
 * @date 2026/6/17
 */
@Data
@Schema(description = "购物车信息")
public class CartVO {

    @Schema(description = "购物车商品列表")
    private List<CartItemVO> items;

    @Schema(description = "商品总数量")
    private Integer totalCount;

    @Schema(description = "选中商品数量")
    private Integer checkedCount;

    @Schema(description = "商品总金额")
    private BigDecimal totalAmount;

    @Schema(description = "选中商品金额")
    private BigDecimal checkedAmount;

    /**
     * 计算总数量
     */
    public Integer getTotalCount() {
        if (items == null) return 0;
        return items.stream()
                .mapToInt(CartItemVO::getNum)
                .sum();
    }

    /**
     * 计算选中数量
     */
    public Integer getCheckedCount() {
        if (items == null) return 0;
        return items.stream()
                .filter(CartItemVO::getChecked)
                .mapToInt(CartItemVO::getNum)
                .sum();
    }

    /**
     * 计算总金额
     */
    public BigDecimal getTotalAmount() {
        if (items == null) return BigDecimal.ZERO;
        return items.stream()
                .map(CartItemVO::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * 计算选中金额
     */
    public BigDecimal getCheckedAmount() {
        if (items == null) return BigDecimal.ZERO;
        return items.stream()
                .filter(CartItemVO::getChecked)
                .map(CartItemVO::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
```
</details>

#### 🧪 单元测试

<details>
<summary><b>📁 CartServiceTest.java</b></summary>

```java
package itcast.cloud.mall.services.cart.service;

import itcast.cloud.mall.api.cart.dto.CartItemAddDTO;
import itcast.cloud.mall.api.cart.vo.CartVO;
import itcast.cloud.mall.api.product.dto.SkuInfoDTO;
import itcast.cloud.mall.services.cart.service.impl.CartServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.BoundHashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 购物车服务测试
 */
@SpringBootTest
class CartServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ProductFeignClient productFeignClient;

    @Mock
    private BoundHashOperations<String, String, String> hashOps;

    @InjectMocks
    private CartServiceImpl cartService;

    private static final String TEMP_KEY = "abc123";
    private static final Long SKU_ID = 1001L;

    @BeforeEach
    void setUp() {
        when(redisTemplate.boundHashOps(any())).thenReturn(hashOps);
    }

    @Test
    @DisplayName("添加新商品到购物车 - 成功")
    void testAddNewItem() {
        // Given
        CartItemAddDTO addDTO = new CartItemAddDTO();
        addDTO.setSkuId(SKU_ID);
        addDTO.setNum(2);

        SkuInfoDTO skuInfo = new SkuInfoDTO();
        skuInfo.setId(SKU_ID);
        skuInfo.setSkuName("测试商品");
        skuInfo.setPrice(new BigDecimal("99.00"));
        skuInfo.setStock(100);

        when(productFeignClient.getSkuInfo(SKU_ID)).thenReturn(skuInfo);
        when(hashOps.hasKey(SKU_ID.toString())).thenReturn(false);

        // When
        cartService.addToCart(TEMP_KEY, addDTO);

        // Then
        verify(hashOps).put(eq(SKU_ID.toString()), any());
        verify(hashOps).expire(anyLong(), any());
    }

    @Test
    @DisplayName("添加已存在商品到购物车 - 数量累加")
    void testAddExistItem() {
        // Given
        CartItemAddDTO addDTO = new CartItemAddDTO();
        addDTO.setSkuId(SKU_ID);
        addDTO.setNum(1);

        SkuInfoDTO skuInfo = new SkuInfoDTO();
        skuInfo.setId(SKU_ID);
        skuInfo.setStock(100);

        String existJson = "{\"skuId\":1001,\"num\":2}";

        when(productFeignClient.getSkuInfo(SKU_ID)).thenReturn(skuInfo);
        when(hashOps.hasKey(SKU_ID.toString())).thenReturn(true);
        when(hashOps.get(SKU_ID.toString())).thenReturn(existJson);

        // When
        cartService.addToCart(TEMP_KEY, addDTO);

        // Then
        verify(hashOps).put(eq(SKU_ID.toString()), any());
    }

    @Test
    @DisplayName("添加商品库存不足 - 抛出异常")
    void testAddItemWithInsufficientStock() {
        // Given
        CartItemAddDTO addDTO = new CartItemAddDTO();
        addDTO.setSkuId(SKU_ID);
        addDTO.setNum(100);

        SkuInfoDTO skuInfo = new SkuInfoDTO();
        skuInfo.setId(SKU_ID);
        skuInfo.setStock(10); // 库存不足

        when(productFeignClient.getSkuInfo(SKU_ID)).thenReturn(skuInfo);

        // When & Then
        assertThrows(BusinessException.class, () -> {
            cartService.addToCart(TEMP_KEY, addDTO);
        });
    }
}
```
</details>

#### ❓ 面试官提问

<details>
<summary><b>点击展开面试问答</b></summary>

**Q1: 为什么未登录购物车使用Redis而不是MySQL？**

> **答**：
> 1. **性能考虑**：未登录用户购物车属于临时数据，读写频繁，Redis的内存存储特性提供毫秒级响应
> 2. **数据性质**：未登录购物车数据随时可能丢失，无需持久化到数据库
> 3. **存储结构**：Redis Hash结构天然适合购物车场景，skuId作为field，商品信息作为value
> 4. **过期策略**：Redis支持TTL自动过期，适合清理长期未使用的临时购物车

**Q2: Cookie中存储的user-key会不会被篡改？**

> **答**：确实存在风险，有以下防护措施：
> 1. 使用HttpOnly标志防止JS读取
> 2. 使用Secure标志确保HTTPS传输
> 3. 可以对UUID进行签名验证
> 4. 敏感操作（下单、支付）必须登录

**Q3: 如何防止购物车被恶意刷满？**

> **答**：
> 1. **数量限制**：单个购物车最多存储100种商品
> 2. **频率限制**：IP或设备维度限流，如每分钟最多添加10次
> 3. **容量限制**：Redis Hash设置最大容量
> 4. **监控告警**：异常行为触发风控

**Q4: Redis存储的购物车数据结构为什么用Hash？**

> **答**：
> ```
> Key: cart:abc123
> Field: 1001 (skuId)
> Value: {"skuId":1001,"num":2,...}
> ```
> 优势：
> 1. **精准操作**：可以单独修改某个商品数量，不影响其他商品
> 2. **去重天然支持**：Field唯一，相同商品自动覆盖
> 3. **内存高效**：比String+JSON数组更节省内存
> 4. **操作便捷**：hget、hset、hdel等命令简单直接

</details>

#### 🔬 技术原理深挖

<details>
<summary><b>Redis Hash存储原理</b></summary>

Redis Hash底层使用两种数据结构：
1. **ziplist（压缩列表）**：当field数量较少且value较小时使用，内存紧凑
2. **hashtable（哈希表）**：当数据量大时转换为哈希表

```
购物车数据结构演进：
┌─────────────────────────────────────────┐
│  ziplist (field数量 < 512, value < 64字节) │
├─────────────────────────────────────────┤
│ |field1|value1|field2|value2|...       │
│  连续内存，遍历查找 O(n)                  │
└─────────────────────────────────────────┘
                 │ 数据量增加
                 ▼
┌─────────────────────────────────────────┐
│  hashtable (自动转换)                     │
├─────────────────────────────────────────┤
│  dictEntry** table                      │
│  ├── bucket[0] -> field1 -> value1      │
│  ├── bucket[1] -> NULL                  │
│  ├── bucket[2] -> field2 -> value2      │
│  查找复杂度 O(1)                          │
└─────────────────────────────────────────┘
```

**配置参数**：
- `hash-max-ziplist-entries`：ziplist最大field数，默认512
- `hash-max-ziplist-value`：ziplist最大value字节数，默认64

</details>

<details>
<summary><b>Cookie与Session在购物车中的应用</b></summary>

```
┌──────────────────────────────────────────────────────────────────┐
│                      购物车身份识别流程                            │
├──────────────────────────────────────────────────────────────────┤
│                                                                  │
│  浏览器                        服务端                             │
│    │                             │                               │
│    │  1. 首次访问                 │                               │
│    │ ─────────────────────────▶  │                               │
│    │                             │                               │
│    │  2. Set-Cookie: cart_temp_key=uuid │                        │
│    │ ◀─────────────────────────  │                               │
│    │                             │                               │
│    │  3. 再次请求携带Cookie        │                               │
│    │ ─────────────────────────▶  │                               │
│    │    Cookie: cart_temp_key=uuid│                               │
│    │                             │                               │
│    │                             │  4. 从Redis查询购物车          │
│    │                             │     GET cart:uuid             │
│    │                             │                               │
│    │  5. 返回购物车数据            │                               │
│    │ ◀─────────────────────────  │                               │
│                                                                  │
└──────────────────────────────────────────────────────────────────┘

Cookie属性详解：
┌─────────────┬────────────────────────────────────────────────────┐
│ 属性         │ 说明                                                │
├─────────────┼────────────────────────────────────────────────────┤
│ Name/Value  │ cart_temp_key=abc123                                │
│ Domain      │ .mall.com (支持子域名共享)                           │
│ Path        │ / (全站有效)                                        │
│ Expires     │ 30天后过期                                          │
│ HttpOnly    │ true (防止XSS攻击)                                  │
│ Secure      │ true (仅HTTPS传输)                                  │
│ SameSite    │ Lax (防止CSRF攻击)                                  │
└─────────────┴────────────────────────────────────────────────────┘
```
</details>

#### 🚀 可拓展点及优化点

<details>
<summary><b>优化方向</b></summary>

**1. 性能优化**
- 使用Redis Pipeline批量操作
- 本地缓存热点商品信息（Caffeine + Redis两级缓存）
- 异步查询商品详情

**2. 用户体验优化**
- 添加商品动画反馈
- 购物车角标实时更新
- 最近添加商品置顶

**3. 安全优化**
- Cookie签名防篡改
- 接口限流防刷
- 敏感数据加密

**4. 扩展功能**
- 购物车分组（按店铺、按活动）
- 购物车备注
- 购物车分享

</details>

---

### 题目2：已登录用户添加商品到购物车

#### 📝 用户故事

> 作为一个**已登录用户**，我希望添加的商品能永久保存在购物车中，即使更换设备也能看到我的购物车内容。

#### 🎯 业务场景描述

用户登录后添加商品，系统需要：
1. 使用用户ID作为购物车标识
2. 数据持久化到MySQL（可选）
3. Redis缓存加速读取
4. 支持多设备数据同步

#### 🧠 实现思维链路

```
已登录用户添加商品
        │
        ▼
┌───────────────────┐
│ 从Token获取userId │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 构建Key: user_123 │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 存入Redis Hash    │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 异步同步到MySQL   │
│ (消息队列)        │
└───────────────────┘
```

#### 💻 具体代码实现

<details>
<summary><b>📁 CartController.java - 已登录用户处理</b></summary>

```java
@Operation(summary = "添加商品到购物车（已登录）", description = "使用用户ID作为购物车标识")
@PostMapping("/auth/add")
@PreAuthorize("hasAuthority('user')")
public Result<Void> addToCartAuth(
        @RequestBody CartItemAddDTO addDTO,
        @AuthenticationPrincipal UserDetails userDetails) {

    // 使用用户ID作为购物车Key
    String cartKey = "user_" + userDetails.getUsername();

    cartService.addToCart(cartKey, addDTO);

    return Result.success();
}
```
</details>

<details>
<summary><b>📁 数据库表设计</b></summary>

```sql
-- 购物车表
CREATE TABLE `cart_item` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `sku_id` bigint NOT NULL COMMENT '商品SKU ID',
  `num` int NOT NULL DEFAULT '1' COMMENT '商品数量',
  `checked` tinyint(1) NOT NULL DEFAULT '1' COMMENT '是否选中',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_sku` (`user_id`, `sku_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='购物车表';
```

```java
/**
 * 购物车实体类
 */
@Data
@TableName("cart_item")
public class CartItem {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long skuId;

    private Integer num;

    private Boolean checked;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
```
</details>

<details>
<summary><b>📁 双写策略实现</b></summary>

```java
@Service
public class CartServiceImpl implements ICartService {

    @Autowired
    private CartItemMapper cartItemMapper;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Override
    public void addToCart(String cartKey, CartItemAddDTO addDTO) {
        // 1. 写入Redis（同步）
        addToRedis(cartKey, addDTO);

        // 2. 判断是否为用户购物车
        if (isUserCart(cartKey)) {
            // 3. 异步写入MySQL
            Long userId = Long.parseLong(cartKey.replace("user_", ""));
            asyncSaveToMySQL(userId, addDTO);
        }
    }

    /**
     * 异步保存到MySQL
     */
    private void asyncSaveToMySQL(Long userId, CartItemAddDTO addDTO) {
        CartSyncMessage message = new CartSyncMessage();
        message.setUserId(userId);
        message.setSkuId(addDTO.getSkuId());
        message.setNum(addDTO.getNum());

        rabbitTemplate.convertAndSend(
            "cart.sync.exchange",
            "cart.sync.save",
            message
        );
    }
}

/**
 * 购物车同步消息消费者
 */
@Component
public class CartSyncConsumer {

    @Autowired
    private CartItemMapper cartItemMapper;

    @RabbitListener(queues = "cart.sync.queue")
    public void handleCartSync(CartSyncMessage message) {
        // 查询是否存在
        CartItem existItem = cartItemMapper.selectOne(
            new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getUserId, message.getUserId())
                .eq(CartItem::getSkuId, message.getSkuId())
        );

        if (existItem != null) {
            // 更新数量
            existItem.setNum(existItem.getNum() + message.getNum());
            cartItemMapper.updateById(existItem);
        } else {
            // 新增记录
            CartItem newItem = new CartItem();
            newItem.setUserId(message.getUserId());
            newItem.setSkuId(message.getSkuId());
            newItem.setNum(message.getNum());
            newItem.setChecked(true);
            cartItemMapper.insert(newItem);
        }
    }
}
```
</details>

#### ❓ 面试官提问

<details>
<summary><b>点击展开面试问答</b></summary>

**Q1: 为什么已登录用户购物车要双写Redis和MySQL？**

> **答**：
> - **Redis**：提供快速读写，应对高并发场景
> - **MySQL**：持久化存储，保证数据不丢失
> - **双写策略**：异步同步，保证最终一致性

**Q2: Redis和MySQL数据不一致怎么办？**

> **答**：
> 1. **读取策略**：优先读Redis，miss则读MySQL并回写Redis
> 2. **补偿机制**：定时任务对比Redis和MySQL差异
> 3. **关键操作**：下单前强制从MySQL校验

**Q3: 用户更换设备后如何同步购物车？**

> **答**：
> 1. 登录后从MySQL加载购物车到Redis
> 2. 合并临时购物车数据
> 3. 多设备通过Redis共享实时数据

</details>

#### 🚀 可拓展点及优化点

<details>
<summary><b>优化方向</b></summary>

**1. 数据一致性优化**
- 使用Canal监听MySQL binlog同步Redis
- 分布式事务保证强一致性（下单场景）

**2. 性能优化**
- Redis集群分片存储
- 本地缓存减少Redis压力

**3. 功能扩展**
- 购物车历史记录
- 跨平台同步（APP、小程序、Web）

</details>

---

### 题目3：查询购物车列表

#### 📝 用户故事

> 作为一个**用户**，我希望能够查看购物车中的所有商品，包括商品图片、价格、数量和小计金额。

#### 🎯 业务场景描述

用户点击购物车图标，进入购物车页面。系统需要：
1. 从存储中获取购物车所有商品
2. 实时查询最新价格和库存
3. 计算总金额和优惠信息
4. 处理失效商品（下架、无库存）

#### 🧠 实现思维链路

```
查询购物车列表
        │
        ▼
┌───────────────────┐
│ 从Redis获取购物车  │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 批量查询商品信息   │
│ (价格、库存、状态) │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 更新商品最新状态   │
│ 价格、库存        │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 标记失效商品      │
│ (下架、无库存)    │
└───────────────────┘
        │
        ▼
┌───────────────────┐
│ 计算价格汇总      │
│ 总金额、优惠金额  │
└───────────────────┘
        │
        ▼
   返回购物车VO
```

#### 💻 具体代码实现

<details>
<summary><b>📁 CartController.java - 查询接口</b></summary>

```java
@Operation(summary = "查询购物车列表", description = "获取购物车中的所有商品")
@GetMapping("/list")
public Result<CartVO> getCartList(
        HttpServletRequest request,
        HttpServletResponse response,
        @AuthenticationPrincipal UserDetails userDetails) {

    String cartKey;
    if (userDetails != null) {
        // 已登录用户
        cartKey = "user_" + userDetails.getUsername();
    } else {
        // 未登录用户
        cartKey = getOrCreateCartKey(request, response);
    }

    CartVO cartVO = cartService.getCartWithLatestInfo(cartKey);
    return Result.success(cartVO);
}
```
</details>

<details>
<summary><b>📁 CartServiceImpl.java - 查询实现</b></summary>

```java
@Override
public CartVO getCartWithLatestInfo(String cartKey) {
    // 1. 从Redis获取购物车数据
    String redisKey = CART_PREFIX + cartKey;
    BoundHashOperations<String, String, String> hashOps = redisTemplate.boundHashOps(redisKey);

    List<String> values = hashOps.values();
    if (values.isEmpty()) {
        return new CartVO(); // 空购物车
    }

    // 2. 解析购物车商品
    List<CartItemVO> items = values.stream()
            .map(json -> JsonUtils.toObject(json, CartItemVO.class))
            .collect(Collectors.toList());

    // 3. 批量查询商品最新信息（远程调用）
    List<Long> skuIds = items.stream()
            .map(CartItemVO::getSkuId)
            .collect(Collectors.toList());

    Map<Long, SkuInfoDTO> skuInfoMap = productFeignClient.batchGetSkuInfo(skuIds);

    // 4. 更新商品状态
    items.forEach(item -> {
        SkuInfoDTO latestInfo = skuInfoMap.get(item.getSkuId());
        if (latestInfo != null) {
            // 更新价格（价格可能变动）
            item.setPrice(latestInfo.getPrice());
            // 更新库存状态
            item.setHasStock(latestInfo.getStock() > 0);
            // 更新图片
            item.setImage(latestInfo.getSkuDefaultImg());
        } else {
            // 商品已下架
            item.setHasStock(false);
        }
    });

    // 5. 异步更新Redis中的价格
    asyncUpdateCartPrice(redisKey, items);

    // 6. 封装返回
    CartVO cartVO = new CartVO();
    cartVO.setItems(items);

    return cartVO;
}

/**
 * 异步更新购物车价格
 */
@Async
public void asyncUpdateCartPrice(String redisKey, List<CartItemVO> items) {
    BoundHashOperations<String, String, String> hashOps = redisTemplate.boundHashOps(redisKey);
    items.forEach(item -> {
        hashOps.put(item.getSkuId().toString(), JsonUtils.toJson(item));
    });
}
```
</details>

<details>
<summary><b>📁 商品服务批量查询接口</b></summary>

```java
/**
 * 商品服务Feign客户端
 */
@FeignClient(name = "mall-product-service")
public interface ProductFeignClient {

    /**
     * 批量获取SKU信息
     */
    @PostMapping("/product/sku/batch")
    Map<Long, SkuInfoDTO> batchGetSkuInfo(@RequestBody List<Long> skuIds);
}

/**
 * 商品服务实现
 */
@RestController
@RequestMapping("/product/sku")
public class SkuController {

    @Autowired
    private ISkuInfoService skuInfoService;

    @PostMapping("/batch")
    public Map<Long, SkuInfoDTO> batchGetSkuInfo(@RequestBody List<Long> skuIds) {
        return skuInfoService.batchGetSkuInfo(skuIds);
    }
}
```
</details>

#### 🔬 技术原理深挖

<details>
<summary><b>批量查询性能优化</b></summary>

```
┌─────────────────────────────────────────────────────────────────┐
│                    批量查询优化对比                              │
├─────────────────────────────────────────────────────────────────┤
│                                                                 │
│  ❌ 逐个查询（N+1问题）：                                         │
│  ┌───────┐   ┌───────┐   ┌───────┐                            │
│  │ SKU 1 │──▶│ SKU 2 │──▶│ SKU 3 │  ...  总耗时 = N * RTT      │
│  └───────┘   └───────┘   └───────┘                            │
│                                                                 │
│  ✅ 批量查询（一次请求）：                                        │
│  ┌─────────────────────────────────┐                           │
│  │ SKU 1, SKU 2, SKU 3 ... SKU N  │  总耗时 = 1 * RTT          │
│  └─────────────────────────────────┘                           │
│                                                                 │
│  性能提升：N倍（N为商品数量）                                      │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
```

**SQL优化**：
```sql
-- 批量查询
SELECT * FROM sku_info WHERE id IN (1001, 1002, 1003, ...);

-- 使用索引覆盖优化
CREATE INDEX idx_sku_basic ON sku_info(id, price, stock, status, sku_default_img);
```
</details>

#### ❓ 面试官提问

<details>
<summary><b>点击展开面试问答</b></summary>

**Q1: 为什么每次查询都要实时查询商品价格？**

> **答**：
> - 商品价格可能随时变动（促销、调价）
> - 购物车价格需要保持最新
> - 避免结算时价格不一致纠纷

**Q2: 批量查询商品信息会不会有性能问题？**

> **答**：
> - 使用IN查询，单次请求
> - 可以使用线程池并行查询
> - 添加本地缓存减少远程调用

**Q3: 购物车商品很多时如何优化？**

> **答**：
> - 分页加载购物车商品
> - 懒加载商品详情
> - 使用虚拟列表优化前端渲染

</details>

---

### 题目4：修改购物车商品数量

#### 📝 用户故事

> 作为一个**用户**，我希望能够修改购物车中商品的数量，系统实时计算最新价格。

#### 🎯 业务场景描述

用户在购物车页面点击"+"或"-"按钮调整商品数量，或直接输入数量。系统需要：
1. 校验库存是否充足
2. 更新购物车商品数量
3. 实时返回最新小计金额

#### 💻 具体代码实现

<details>
<summary><b>📁 CartController.java</b></summary>

```java
@Operation(summary = "修改购物车商品数量")
@PutMapping("/item/num")
public Result<CartItemVO> updateItemNum(
        @RequestBody CartItemUpdateDTO updateDTO,
        HttpServletRequest request,
        HttpServletResponse response,
        @AuthenticationPrincipal UserDetails userDetails) {

    String cartKey = getCartKey(request, response, userDetails);
    CartItemVO itemVO = cartService.updateItemNum(cartKey, updateDTO);

    return Result.success(itemVO);
}
```
</details>

<details>
<summary><b>📁 CartServiceImpl.java</b></summary>

```java
@Override
public CartItemVO updateItemNum(String cartKey, CartItemUpdateDTO updateDTO) {
    // 1. 校验数量
    if (updateDTO.getNum() < 1) {
        throw new BusinessException("商品数量不能小于1");
    }

    // 2. 查询商品库存
    SkuInfoDTO skuInfo = productFeignClient.getSkuInfo(updateDTO.getSkuId());
    if (skuInfo.getStock() < updateDTO.getNum()) {
        throw new BusinessException("商品库存不足，当前库存：" + skuInfo.getStock());
    }

    // 3. 更新Redis中的数量
    String redisKey = CART_PREFIX + cartKey;
    BoundHashOperations<String, String, String> hashOps = redisTemplate.boundHashOps(redisKey);

    String skuIdStr = updateDTO.getSkuId().toString();
    if (!hashOps.hasKey(skuIdStr)) {
        throw new BusinessException("购物车中不存在该商品");
    }

    // 4. 更新数量
    String json = hashOps.get(skuIdStr);
    CartItemVO item = JsonUtils.toObject(json, CartItemVO.class);
    item.setNum(updateDTO.getNum());
    item.setPrice(skuInfo.getPrice()); // 更新最新价格

    // 5. 保存更新
    hashOps.put(skuIdStr, JsonUtils.toJson(item));

    // 6. 同步到MySQL（已登录用户）
    if (isUserCart(cartKey)) {
        asyncUpdateMySQL(cartKey, updateDTO);
    }

    return item;
}
```
</details>

#### 🚀 可拓展点及优化点

<details>
<summary><b>前端实时计算优化</b></summary>

```javascript
// 前端防抖优化
const updateCartNum = debounce(async (skuId, num) => {
    try {
        const res = await api.updateCartNum({ skuId, num });
        // 更新本地价格
        updateLocalPrice(res.data);
    } catch (e) {
        // 回滚数量
        rollbackNum(skuId);
    }
}, 500);

// 本地先更新UI，接口返回后校准
const handleNumChange = (skuId, newNum) => {
    // 1. 乐观更新UI
    localUpdateNum(skuId, newNum);

    // 2. 发送请求
    updateCartNum(skuId, newNum);
};
```
</details>

---

### 题目5：删除购物车商品

#### 📝 用户故事

> 作为一个**用户**，我希望能够删除购物车中不需要的商品，保持购物车整洁。

#### 🎯 业务场景描述

用户在购物车页面点击删除按钮或批量选择后删除。系统需要：
1. 支持单个删除和批量删除
2. 同步删除Redis和MySQL数据
3. 返回删除后的购物车信息

#### 💻 具体代码实现

<details>
<summary><b>📁 CartController.java</b></summary>

```java
@Operation(summary = "删除购物车商品")
@DeleteMapping("/items")
public Result<CartVO> deleteItems(
        @RequestBody List<Long> skuIds,
        HttpServletRequest request,
        HttpServletResponse response,
        @AuthenticationPrincipal UserDetails userDetails) {

    String cartKey = getCartKey(request, response, userDetails);
    CartVO cartVO = cartService.deleteItems(cartKey, skuIds);

    return Result.success(cartVO);
}

@Operation(summary = "清空购物车")
@DeleteMapping("/clear")
public Result<Void> clearCart(
        HttpServletRequest request,
        HttpServletResponse response,
        @AuthenticationPrincipal UserDetails userDetails) {

    String cartKey = getCartKey(request, response, userDetails);
    cartService.clearCart(cartKey);

    return Result.success();
}
```
</details>

<details>
<summary><b>📁 CartServiceImpl.java</b></summary>

```java
@Override
public CartVO deleteItems(String cartKey, List<Long> skuIds) {
    String redisKey = CART_PREFIX + cartKey;
    BoundHashOperations<String, String, String> hashOps = redisTemplate.boundHashOps(redisKey);

    // 1. 从Redis删除
    Object[] skuIdStrs = skuIds.stream()
            .map(String::valueOf)
            .toArray();
    hashOps.delete(skuIdStrs);

    // 2. 同步删除MySQL
    if (isUserCart(cartKey)) {
        Long userId = Long.parseLong(cartKey.replace("user_", ""));
        cartItemMapper.delete(
            new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getUserId, userId)
                .in(CartItem::getSkuId, skuIds)
        );
    }

    // 3. 返回更新后的购物车
    return getCartWithLatestInfo(cartKey);
}

@Override
public void clearCart(String cartKey) {
    String redisKey = CART_PREFIX + cartKey;

    // 1. 清空Redis
    redisTemplate.delete(redisKey);

    // 2. 清空MySQL
    if (isUserCart(cartKey)) {
        Long userId = Long.parseLong(cartKey.replace("user_", ""));
        cartItemMapper.delete(
            new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getUserId, userId)
        );
    }
}
```
</details>

---

### 题目6：未登录/已登录购物车合并

#### 📝 用户故事

> 作为一个**用户**，我希望在登录后，登录前添加到购物车的商品能够自动合并到我的账户中，不会丢失。

#### 🎯 业务场景描述

用户在未登录状态下添加了商品到购物车，随后登录账号。系统需要：
1. 识别临时购物车和用户购物车
2. 合并相同商品（数量累加）
3. 删除临时购物车
4. 返回合并后的购物车

#### 🧠 实现思维链路

```
用户登录
    │
    ▼
┌───────────────────┐
│ 获取临时购物车Key │
│ (Cookie中的UUID)  │
└───────────────────┘
    │
    ▼
┌───────────────────┐
│ 临时购物车是否为空?│
└───────────────────┘
    │
    ├─ 是 ─▶ 跳过合并
    │
    └─ 否 ─▶ 继续
           │
           ▼
    ┌───────────────────┐
    │ 获取用户购物车    │
    └───────────────────┘
           │
           ▼
    ┌───────────────────┐
    │ 遍历临时购物车商品 │
    └───────────────────┘
           │
           ▼
    ┌───────────────────┐
    │ 判断用户购物车是否 │
    │ 已有该商品        │
    └───────────────────┘
           │
     ┌─────┴─────┐
     │           │
   已存在       不存在
     │           │
     ▼           ▼
  数量累加     直接添加
     │           │
     └─────┬─────┘
           │
           ▼
    ┌───────────────────┐
    │ 删除临时购物车    │
    └───────────────────┘
           │
           ▼
    ┌───────────────────┐
    │ 清除临时Cookie    │
    └───────────────────┘
           │
           ▼
      合并完成
```

#### 💻 具体代码实现

<details>
<summary><b>📁 CartMergeController.java</b></summary>

```java
@Operation(summary = "登录后合并购物车")
@PostMapping("/merge")
@PreAuthorize("hasAuthority('user')")
public Result<CartVO> mergeCart(
        HttpServletRequest request,
        HttpServletResponse response,
        @AuthenticationPrincipal UserDetails userDetails) {

    // 1. 获取临时购物车Key
    String tempCartKey = getTempCartKey(request);

    // 2. 获取用户购物车Key
    String userCartKey = "user_" + userDetails.getUsername();

    // 3. 执行合并
    CartVO cartVO = cartService.mergeCart(tempCartKey, userCartKey);

    // 4. 清除临时购物车Cookie
    clearTempCartCookie(response);

    return Result.success(cartVO);
}
```
</details>

<details>
<summary><b>📁 CartServiceImpl.java - 合并逻辑</b></summary>

```java
@Override
@Transactional(rollbackFor = Exception.class)
public CartVO mergeCart(String tempCartKey, String userCartKey) {
    // 1. 检查临时购物车是否为空
    String tempRedisKey = CART_PREFIX + tempCartKey;
    BoundHashOperations<String, String, String> tempHashOps =
            redisTemplate.boundHashOps(tempRedisKey);

    List<String> tempValues = tempHashOps.values();
    if (tempValues.isEmpty()) {
        // 临时购物车为空，直接返回用户购物车
        return getCartWithLatestInfo(userCartKey);
    }

    // 2. 解析临时购物车商品
    List<CartItemVO> tempItems = tempValues.stream()
            .map(json -> JsonUtils.toObject(json, CartItemVO.class))
            .collect(Collectors.toList());

    // 3. 获取用户购物车
    String userRedisKey = CART_PREFIX + userCartKey;
    BoundHashOperations<String, String, String> userHashOps =
            redisTemplate.boundHashOps(userRedisKey);

    // 4. 合并商品
    for (CartItemVO tempItem : tempItems) {
        String skuIdStr = tempItem.getSkuId().toString();

        if (userHashOps.hasKey(skuIdStr)) {
            // 4.1 用户购物车已有该商品，数量累加
            String existJson = userHashOps.get(skuIdStr);
            CartItemVO existItem = JsonUtils.toObject(existJson, CartItemVO.class);
            existItem.setNum(existItem.getNum() + tempItem.getNum());
            userHashOps.put(skuIdStr, JsonUtils.toJson(existItem));
        } else {
            // 4.2 用户购物车没有该商品，直接添加
            userHashOps.put(skuIdStr, JsonUtils.toJson(tempItem));
        }
    }

    // 5. 删除临时购物车
    redisTemplate.delete(tempRedisKey);

    // 6. 同步到MySQL
    Long userId = Long.parseLong(userCartKey.replace("user_", ""));
    syncCartToMySQL(userId, userHashOps.values());

    // 7. 返回合并后的购物车
    return getCartWithLatestInfo(userCartKey);
}

/**
 * 同步购物车到MySQL
 */
private void syncCartToMySQL(Long userId, List<String> cartItems) {
    // 先清空用户购物车
    cartItemMapper.delete(
        new LambdaQueryWrapper<CartItem>()
            .eq(CartItem::getUserId, userId)
    );

    // 批量插入
    List<CartItem> items = cartItems.stream()
            .map(json -> JsonUtils.toObject(json, CartItemVO.class))
            .map(vo -> {
                CartItem item = new CartItem();
                item.setUserId(userId);
                item.setSkuId(vo.getSkuId());
                item.setNum(vo.getNum());
                item.setChecked(vo.getChecked());
                return item;
            })
            .collect(Collectors.toList());

    cartItemMapper.insertBatch(items);
}
```
</details>

#### 🔬 技术原理深挖

<details>
<summary><b>合并策略详解</b></summary>

```
┌─────────────────────────────────────────────────────────────────┐
│                     购物车合并策略对比                           │
├─────────────────────────────────────────────────────────────────┤
│                                                                 │
│  场景：临时购物车有商品A(数量2)，用户购物车有商品A(数量3)          │
│                                                                 │
│  ┌─────────────────────────────────────────────────────────────┐│
│  │ 策略1：数量累加（推荐）                                       ││
│  │ 合并后：商品A数量 = 2 + 3 = 5                                ││
│  │ 适用场景：普通商品，用户可能在不同设备添加                     ││
│  └─────────────────────────────────────────────────────────────┘│
│                                                                 │
│  ┌─────────────────────────────────────────────────────────────┐│
│  │ 策略2：取最大值                                              ││
│  │ 合并后：商品A数量 = max(2, 3) = 3                            ││
│  │ 适用场景：限购商品，避免超过限购数量                          ││
│  └─────────────────────────────────────────────────────────────┘│
│                                                                 │
│  ┌─────────────────────────────────────────────────────────────┐│
│  │ 策略3：以用户购物车为准                                       ││
│  │ 合并后：商品A数量 = 3（忽略临时购物车）                       ││
│  │ 适用场景：用户购物车优先级更高                                ││
│  └─────────────────────────────────────────────────────────────┘│
│                                                                 │
│  ┌─────────────────────────────────────────────────────────────┐│
│  │ 策略4：提示用户选择                                           ││
│  │ 检测冲突时弹窗让用户选择合并策略                              ││
│  │ 适用场景：数据敏感性高的场景                                  ││
│  └─────────────────────────────────────────────────────────────┘│
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
```
</details>

#### ❓ 面试官提问

<details>
<summary><b>点击展开面试问答</b></summary>

**Q1: 合并购物车时如何处理商品失效问题？**

> **答**：
> 1. 合并前校验商品状态（是否下架）
> 2. 合并前校验库存是否充足
> 3. 失效商品可以添加到"失效商品列表"供用户查看
> 4. 合并后提示用户哪些商品已失效

**Q2: 合并购物车操作是否需要事务？**

> **答**：
> - Redis操作本身不需要事务（单线程执行）
> - 但涉及MySQL操作需要事务保证一致性
> - 可以使用分布式事务或最终一致性方案

**Q3: 如何处理合并时的并发问题？**

> **答**：
> 1. 使用Redis分布式锁锁定用户购物车
> 2. 使用乐观锁版本号校验
> 3. 合并操作幂等设计

</details>

---

### 题目7：购物车商品选中/全选功能

#### 📝 用户故事

> 作为一个**用户**，我希望能够选择购物车中哪些商品参与结算，方便我分批购买。

#### 💻 具体代码实现

<details>
<summary><b>📁 CartController.java</b></summary>

```java
@Operation(summary = "选中/取消选中商品")
@PutMapping("/items/check")
public Result<CartVO> checkItems(
        @RequestBody CartCheckDTO checkDTO,
        HttpServletRequest request,
        HttpServletResponse response,
        @AuthenticationPrincipal UserDetails userDetails) {

    String cartKey = getCartKey(request, response, userDetails);
    CartVO cartVO = cartService.checkItems(cartKey, checkDTO);

    return Result.success(cartVO);
}

@Operation(summary = "全选/取消全选")
@PutMapping("/check/all")
public Result<CartVO> checkAll(
        @RequestParam Boolean checked,
        HttpServletRequest request,
        HttpServletResponse response,
        @AuthenticationPrincipal UserDetails userDetails) {

    String cartKey = getCartKey(request, response, userDetails);
    CartVO cartVO = cartService.checkAll(cartKey, checked);

    return Result.success(cartVO);
}
```
</details>

<details>
<summary><b>📁 CartServiceImpl.java</b></summary>

```java
@Override
public CartVO checkItems(String cartKey, CartCheckDTO checkDTO) {
    String redisKey = CART_PREFIX + cartKey;
    BoundHashOperations<String, String, String> hashOps = redisTemplate.boundHashOps(redisKey);

    // 更新商品选中状态
    for (Long skuId : checkDTO.getSkuIds()) {
        String skuIdStr = skuId.toString();
        if (hashOps.hasKey(skuIdStr)) {
            String json = hashOps.get(skuIdStr);
            CartItemVO item = JsonUtils.toObject(json, CartItemVO.class);
            item.setChecked(checkDTO.getChecked());
            hashOps.put(skuIdStr, JsonUtils.toJson(item));
        }
    }

    // 同步到MySQL
    if (isUserCart(cartKey)) {
        Long userId = Long.parseLong(cartKey.replace("user_", ""));
        cartItemMapper.updateChecked(userId, checkDTO.getSkuIds(), checkDTO.getChecked());
    }

    return getCartWithLatestInfo(cartKey);
}

@Override
public CartVO checkAll(String cartKey, Boolean checked) {
    String redisKey = CART_PREFIX + cartKey;
    BoundHashOperations<String, String, String> hashOps = redisTemplate.boundHashOps(redisKey);

    // 获取所有商品并更新选中状态
    List<String> values = hashOps.values();
    for (String json : values) {
        CartItemVO item = JsonUtils.toObject(json, CartItemVO.class);
        item.setChecked(checked);
        hashOps.put(item.getSkuId().toString(), JsonUtils.toJson(item));
    }

    // 同步到MySQL
    if (isUserCart(cartKey)) {
        Long userId = Long.parseLong(cartKey.replace("user_", ""));
        cartItemMapper.updateAllChecked(userId, checked);
    }

    return getCartWithLatestInfo(cartKey);
}
```
</details>

---

### 题目8：购物车价格实时计算

#### 📝 用户故事

> 作为一个**用户**，我希望购物车能实时显示商品总金额、优惠金额和应付金额。

#### 🎯 业务场景描述

购物车需要展示：
1. 商品原价总额
2. 优惠金额（满减、折扣、优惠券）
3. 运费
4. 应付金额

#### 💻 具体代码实现

<details>
<summary><b>📁 CartPriceService.java</b></summary>

```java
@Service
public class CartPriceService {

    @Autowired
    private PromotionFeignClient promotionFeignClient;

    /**
     * 计算购物车价格
     */
    public CartPriceVO calculatePrice(List<CartItemVO> items) {
        CartPriceVO priceVO = new CartPriceVO();

        // 1. 计算商品原价总额
        BigDecimal originalAmount = items.stream()
                .filter(CartItemVO::getChecked)
                .map(item -> item.getPrice().multiply(new BigDecimal(item.getNum())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        priceVO.setOriginalAmount(originalAmount);

        // 2. 计算优惠金额
        BigDecimal discountAmount = calculateDiscount(items, originalAmount);
        priceVO.setDiscountAmount(discountAmount);

        // 3. 计算运费
        BigDecimal freight = calculateFreight(originalAmount.subtract(discountAmount));
        priceVO.setFreight(freight);

        // 4. 计算应付金额
        BigDecimal payAmount = originalAmount.subtract(discountAmount).add(freight);
        priceVO.setPayAmount(payAmount);

        return priceVO;
    }

    /**
     * 计算优惠金额
     */
    private BigDecimal calculateDiscount(List<CartItemVO> items, BigDecimal originalAmount) {
        BigDecimal discount = BigDecimal.ZERO;

        // 查询适用的优惠活动
        List<PromotionDTO> promotions = promotionFeignClient.getAvailablePromotions(items);

        for (PromotionDTO promotion : promotions) {
            switch (promotion.getType()) {
                case FULL_REDUCTION: // 满减
                    discount = discount.add(calculateFullReduction(originalAmount, promotion));
                    break;
                case DISCOUNT: // 折扣
                    discount = discount.add(calculateDiscount(originalAmount, promotion));
                    break;
                case COUPON: // 优惠券
                    discount = discount.add(calculateCoupon(originalAmount, promotion));
                    break;
            }
        }

        return discount;
    }

    /**
     * 计算满减优惠
     */
    private BigDecimal calculateFullReduction(BigDecimal amount, PromotionDTO promotion) {
        // 满100减10，满200减25，满300减40
        if (amount.compareTo(new BigDecimal("300")) >= 0) {
            return new BigDecimal("40");
        } else if (amount.compareTo(new BigDecimal("200")) >= 0) {
            return new BigDecimal("25");
        } else if (amount.compareTo(new BigDecimal("100")) >= 0) {
            return new BigDecimal("10");
        }
        return BigDecimal.ZERO;
    }

    /**
     * 计算运费
     */
    private BigDecimal calculateFreight(BigDecimal amount) {
        // 满99包邮
        if (amount.compareTo(new BigDecimal("99")) >= 0) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal("10"); // 默认运费10元
    }
}
```
</details>

<details>
<summary><b>📁 CartPriceVO.java</b></summary>

```java
@Data
@Schema(description = "购物车价格信息")
public class CartPriceVO {

    @Schema(description = "商品原价总额")
    private BigDecimal originalAmount;

    @Schema(description = "优惠金额")
    private BigDecimal discountAmount;

    @Schema(description = "运费")
    private BigDecimal freight;

    @Schema(description = "应付金额")
    private BigDecimal payAmount;

    @Schema(description = "优惠明细列表")
    private List<DiscountDetailVO> discountDetails;
}
```
</details>

---

### 题目9：购物车商品库存校验

#### 📝 用户故事

> 作为一个**用户**，我希望在购物车中能够看到商品的库存状态，避免下单时发现库存不足。

#### 💻 具体代码实现

<details>
<summary><b>📁 库存校验服务</b></summary>

```java
@Service
public class CartStockService {

    @Autowired
    private ProductFeignClient productFeignClient;

    @Autowired
    private StringRedisTemplate redisTemplate;

    private static final String STOCK_KEY_PREFIX = "product:stock:";

    /**
     * 批量校验库存
     */
    public Map<Long, StockStatus> batchCheckStock(List<CartItemVO> items) {
        Map<Long, StockStatus> result = new HashMap<>();

        for (CartItemVO item : items) {
            StockStatus status = checkStock(item.getSkuId(), item.getNum());
            result.put(item.getSkuId(), status);
        }

        return result;
    }

    /**
     * 校验单个商品库存
     */
    public StockStatus checkStock(Long skuId, Integer num) {
        // 1. 先从Redis缓存获取库存
        String cacheKey = STOCK_KEY_PREFIX + skuId;
        String cacheStock = redisTemplate.opsForValue().get(cacheKey);

        Integer stock;
        if (cacheStock != null) {
            stock = Integer.parseInt(cacheStock);
        } else {
            // 2. 缓存没有，查询数据库
            SkuInfoDTO skuInfo = productFeignClient.getSkuInfo(skuId);
            stock = skuInfo.getStock();

            // 3. 写入缓存
            redisTemplate.opsForValue().set(cacheKey, stock.toString(), 1, TimeUnit.MINUTES);
        }

        // 4. 判断库存状态
        StockStatus status = new StockStatus();
        status.setSkuId(skuId);
        status.setTotalStock(stock);
        status.setRequested(num);
        status.setSufficient(stock >= num);

        return status;
    }
}
```
</details>

---

### 题目10：购物车商品失效处理

#### 📝 用户故事

> 作为一个**用户**，我希望能够清楚看到哪些商品已经失效（下架、无库存），并方便清理。

#### 💻 具体代码实现

<details>
<summary><b>📁 失效商品处理服务</b></summary>

```java
@Service
public class CartInvalidService {

    /**
     * 获取失效商品列表
     */
    public List<CartItemVO> getInvalidItems(String cartKey) {
        String redisKey = CART_PREFIX + cartKey;
        BoundHashOperations<String, String, String> hashOps = redisTemplate.boundHashOps(redisKey);

        List<CartItemVO> invalidItems = new ArrayList<>();

        List<String> values = hashOps.values();
        for (String json : values) {
            CartItemVO item = JsonUtils.toObject(json, CartItemVO.class);

            // 检查商品状态
            SkuInfoDTO skuInfo = productFeignClient.getSkuInfo(item.getSkuId());

            if (skuInfo == null || skuInfo.getStatus() == 1 || skuInfo.getStock() <= 0) {
                // 商品下架或无库存
                item.setInvalid(true);
                item.setInvalidReason(determineInvalidReason(skuInfo));
                invalidItems.add(item);
            }
        }

        return invalidItems;
    }

    /**
     * 清理失效商品
     */
    public void clearInvalidItems(String cartKey) {
        List<CartItemVO> invalidItems = getInvalidItems(cartKey);

        if (!invalidItems.isEmpty()) {
            List<Long> skuIds = invalidItems.stream()
                    .map(CartItemVO::getSkuId)
                    .collect(Collectors.toList());

            // 删除失效商品
            cartService.deleteItems(cartKey, skuIds);
        }
    }

    private String determineInvalidReason(SkuInfoDTO skuInfo) {
        if (skuInfo == null) return "商品已下架";
        if (skuInfo.getStatus() == 1) return "商品已下架";
        if (skuInfo.getStock() <= 0) return "商品已售罄";
        return "商品不可用";
    }
}
```
</details>

---

### 题目11-20：复杂场景与优化

<details>
<summary><b>题目11：购物车优惠计算（满减/折扣）</b></summary>

详细实现见题目8，主要扩展点：
- 多种优惠叠加规则
- 最优优惠组合算法
- 优惠券选择策略

</details>

<details>
<summary><b>题目12：购物车商品分组展示</b></summary>

按店铺、按活动分组展示购物车商品：

```java
/**
 * 按店铺分组
 */
public Map<Long, List<CartItemVO>> groupByShop(List<CartItemVO> items) {
    // 获取商品所属店铺信息
    List<Long> skuIds = items.stream().map(CartItemVO::getSkuId).collect(Collectors.toList());
    Map<Long, Long> skuShopMap = productFeignClient.getShopBySkuIds(skuIds);

    return items.stream().collect(Collectors.groupingBy(item -> skuShopMap.get(item.getSkuId())));
}

/**
 * 按活动分组
 */
public Map<Long, List<CartItemVO>> groupByPromotion(List<CartItemVO> items) {
    // 获取商品参与的活动
    Map<Long, List<PromotionDTO>> promotionMap = promotionFeignClient.getPromotionBySkuIds(
        items.stream().map(CartItemVO::getSkuId).collect(Collectors.toList())
    );

    Map<Long, List<CartItemVO>> result = new HashMap<>();
    for (CartItemVO item : items) {
        List<PromotionDTO> promotions = promotionMap.get(item.getSkuId());
        if (promotions != null && !promotions.isEmpty()) {
            Long promotionId = promotions.get(0).getId();
            result.computeIfAbsent(promotionId, k -> new ArrayList<>()).add(item);
        } else {
            result.computeIfAbsent(-1L, k -> new ArrayList<>()).add(item); // 无活动商品
        }
    }

    return result;
}
```
</details>

<details>
<summary><b>题目13：购物车数据同步策略</b></summary>

```
┌─────────────────────────────────────────────────────────────────┐
│                    购物车数据同步架构                            │
├─────────────────────────────────────────────────────────────────┤
│                                                                 │
│                        ┌─────────────┐                          │
│                        │   Browser   │                          │
│                        └──────┬──────┘                          │
│                               │                                 │
│              ┌────────────────┼────────────────┐                │
│              │                │                │                │
│              ▼                ▼                ▼                │
│        ┌──────────┐    ┌──────────┐    ┌──────────┐            │
│        │   APP    │    │   Web    │    │ MiniProg │            │
│        └────┬─────┘    └────┬─────┘    └────┬─────┘            │
│             │               │               │                   │
│             └───────────────┼───────────────┘                   │
│                             │                                   │
│                             ▼                                   │
│                      ┌──────────────┐                           │
│                      │  Redis Cluster│ ◀── 主存储               │
│                      └──────┬───────┘                           │
│                             │                                   │
│              ┌──────────────┼──────────────┐                    │
│              │              │              │                    │
│              ▼              ▼              ▼                    │
│        ┌──────────┐  ┌──────────┐  ┌──────────┐                │
│        │   MQ     │  │  Canal   │  │ Scheduler │                │
│        │ 异步同步  │  │ binlog   │  │ 定时对账  │                │
│        └────┬─────┘  └────┬─────┘  └────┬─────┘                │
│             │             │             │                       │
│             └─────────────┼─────────────┘                       │
│                           │                                     │
│                           ▼                                     │
│                    ┌──────────────┐                             │
│                    │    MySQL     │ ◀── 持久化存储              │
│                    └──────────────┘                             │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
```

**同步策略**：
1. **写操作**：先写Redis，异步写MySQL（最终一致性）
2. **读操作**：优先读Redis，miss则读MySQL并回写
3. **对账机制**：定时任务比对Redis和MySQL差异
4. **补偿机制**：消息队列重试失败操作

</details>

<details>
<summary><b>题目14：购物车缓存一致性保证</b></summary>

```java
/**
 * 缓存一致性保证方案
 */
@Service
public class CartCacheConsistencyService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private CartItemMapper cartItemMapper;

    /**
     * 分布式锁保证一致性
     */
    public void updateCartWithLock(Long userId, Long skuId, Integer num) {
        String lockKey = "cart:lock:" + userId;

        try {
            // 1. 获取分布式锁
            Boolean locked = redisTemplate.opsForValue()
                    .setIfAbsent(lockKey, "1", 10, TimeUnit.SECONDS);

            if (Boolean.TRUE.equals(locked)) {
                // 2. 更新Redis
                updateRedis(userId, skuId, num);

                // 3. 更新MySQL
                updateMySQL(userId, skuId, num);
            } else {
                throw new BusinessException("操作过于频繁，请稍后重试");
            }
        } finally {
            // 4. 释放锁
            redisTemplate.delete(lockKey);
        }
    }

    /**
     * 使用Redisson实现更可靠的分布式锁
     */
    @Autowired
    private RedissonClient redissonClient;

    public void updateCartWithRedissonLock(Long userId, Long skuId, Integer num) {
        RLock lock = redissonClient.getLock("cart:lock:" + userId);

        try {
            // 等待5秒，锁自动释放时间10秒
            boolean locked = lock.tryLock(5, 10, TimeUnit.SECONDS);

            if (locked) {
                updateRedis(userId, skuId, num);
                updateMySQL(userId, skuId, num);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
```
</details>

<details>
<summary><b>题目15：购物车商品超卖处理</b></summary>

使用Redis Lua脚本保证库存扣减原子性：

```java
@Service
public class CartStockDeductService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    // Lua脚本：检查库存并扣减
    private static final String DEDUCT_STOCK_SCRIPT =
        "local stock = redis.call('get', KEYS[1]) " +
        "if not stock then " +
        "    return -1 " +  // 库存数据不存在
        "end " +
        "stock = tonumber(stock) " +
        "if stock < tonumber(ARGV[1]) then " +
        "    return 0 " +   // 库存不足
        "end " +
        "redis.call('decrby', KEYS[1], ARGV[1]) " +
        "return 1";         // 扣减成功

    /**
     * 使用Lua脚本扣减库存
     */
    public boolean deductStock(Long skuId, Integer num) {
        String stockKey = "product:stock:" + skuId;

        DefaultRedisScript<Long> script = new DefaultRedisScript<>(DEDUCT_STOCK_SCRIPT, Long.class);

        Long result = redisTemplate.execute(
            script,
            Collections.singletonList(stockKey),
            num.toString()
        );

        if (result == null) {
            throw new BusinessException("库存数据异常");
        }

        switch (result.intValue()) {
            case -1:
                throw new BusinessException("商品库存数据不存在");
            case 0:
                throw new BusinessException("商品库存不足");
            case 1:
                return true;
            default:
                throw new BusinessException("库存扣减异常");
        }
    }
}
```
</details>

<details>
<summary><b>题目16：购物车并发修改冲突</b></summary>

使用乐观锁解决并发问题：

```java
/**
 * 带版本号的购物车项
 */
@Data
@TableName("cart_item")
public class CartItem {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private Long skuId;
    private Integer num;
    private Boolean checked;

    @Version  // 乐观锁版本号
    private Integer version;

    private LocalDateTime updateTime;
}

/**
 * 更新时自动检查版本
 */
@Service
public class CartOptimisticLockService {

    @Autowired
    private CartItemMapper cartItemMapper;

    /**
     * 乐观锁更新
     */
    public boolean updateWithOptimisticLock(CartItem item) {
        int retry = 3;

        while (retry > 0) {
            try {
                // MyBatis-Plus自动处理版本号
                int rows = cartItemMapper.updateById(item);

                if (rows > 0) {
                    return true;
                }

                // 更新失败，可能是版本号冲突
                retry--;

                if (retry > 0) {
                    // 重新获取最新数据
                    item = cartItemMapper.selectById(item.getId());
                    Thread.sleep(100);
                }
            } catch (Exception e) {
                log.error("更新购物车失败", e);
                retry--;
            }
        }

        return false;
    }
}
```
</details>

<details>
<summary><b>题目17-20：更多场景实现</b></summary>

**题目17：购物车数据丢失恢复**
- MySQL数据恢复到Redis
- 数据备份与还原机制

**题目18：购物车懒加载与分页**
- 虚拟滚动加载
- 分页查询优化

**题目19：购物车热点数据处理**
- 本地缓存+Redis多级缓存
- 热点商品识别与预热

**题目20：购物车分享功能**
- 生成分享链接
- 分享内容加密
- 分享有效期控制

</details>

---

## 附录

### A. 数据库表设计

```sql
-- 购物车表
CREATE TABLE `cart_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `sku_id` bigint NOT NULL COMMENT '商品SKU ID',
  `num` int NOT NULL DEFAULT '1' COMMENT '商品数量',
  `checked` tinyint(1) NOT NULL DEFAULT '1' COMMENT '是否选中',
  `version` int DEFAULT '0' COMMENT '乐观锁版本号',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_sku` (`user_id`, `sku_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='购物车表';
```

### B. Redis Key设计规范

| Key Pattern | 说明 | 过期时间 |
|-------------|------|----------|
| `cart:{uuid}` | 临时购物车 | 30天 |
| `cart:user_{userId}` | 用户购物车 | 永久 |
| `product:stock:{skuId}` | 商品库存缓存 | 1分钟 |
| `cart:lock:{userId}` | 购物车分布式锁 | 10秒 |

### C. 常见问题FAQ

<details>
<summary><b>常见问题解答</b></summary>

**Q: 购物车商品数量限制是多少？**
A: 建议单个购物车最多100种商品，每种商品最多99件。

**Q: 购物车数据什么时候同步到MySQL？**
A: 采用异步同步策略，用户登录状态下操作会在500ms内同步到MySQL。

**Q: 如何处理商品价格变动？**
A: 每次查询购物车时实时获取最新价格，下单前再次校验。

**Q: 购物车合并有什么限制？**
A: 合并时会校验库存，库存不足的商品数量会自动调整到最大可用数量。

</details>

---

## 参考资料

- [Spring Boot官方文档](https://spring.io/projects/spring-boot)
- [Redis官方文档](https://redis.io/documentation)
- [MyBatis-Plus官方文档](https://baomidou.com/)
- [mall电商项目](https://github.com/macrozheng/mall)

---

*文档版本: v1.0*
*最后更新: 2026-06-17*
