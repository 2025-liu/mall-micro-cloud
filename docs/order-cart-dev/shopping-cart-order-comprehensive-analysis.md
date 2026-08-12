# 云商城购物车与订单服务 — 全面剖析

> **文档版本**: v1.0 | **最后更新**: 2026-07-25 | **作者**: Yjson  
> **项目**: mall-micro-cloud | **技术栈**: Spring Boot 3.3.2 + MyBatis-Plus + MongoDB + Nacos + Sentinel + OpenFeign + Spring Cloud Gateway

---

## 目录

- [1. 项目全景概览](#1-项目全景概览)
- [2. 用户故事驱动](#2-用户故事驱动)
- [3. 需求提取与分析](#3-需求提取与分析)
- [4. 业务逻辑设计](#4-业务逻辑设计)
- [5. 详细设计编码实现](#5-详细设计编码实现)
- [6. 数据流全链路追踪](#6-数据流全链路追踪)
- [7. 面试题精选](#7-面试题精选)
- [8. 深入原理剖析](#8-深入原理剖析)
- [9. 编程思维链](#9-编程思维链)
- [10. 附录](#10-附录)

---

## 1. 项目全景概览

### 1.1 微服务架构图

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                          客户端 (Browser/App/MiniProgram)                     │
└────────────────────────────────┬────────────────────────────────────────────┘
                                 │ HTTP/HTTPS
                                 ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                        Spring Cloud Gateway (端口: 9000)                      │
│  ┌───────────────────────────────────────────────────────────────────────┐  │
│  │  AuthGatewayFilterFactory  —  JWT 鉴权 + Token 刷新 + 白名单放行          │  │
│  │  RtGlobalFilter           —  请求耗时监控 + 日志记录                      │  │
│  └───────────────────────────────────────────────────────────────────────┘  │
└────────────────────────────────┬────────────────────────────────────────────┘
                                 │ 路由分发 (lb://)
                                 ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                                                                             │
│  ┌──────────────────┐  ┌──────────────────┐  ┌──────────────────┐          │
│  │  mall-cart-service│  │ mall-order-service│  │mall-product-service│        │
│  │  (端口: 9003)     │  │  (端口: 9004)     │  │  (端口: 9001)     │        │
│  │  MongoDB 存储     │  │  MySQL 存储       │  │  MySQL 存储       │        │
│  │  购物车数据       │  │  订单主表+明细表  │  │  SKU库存管理      │        │
│  └────────┬─────────┘  └────────┬─────────┘  └────────┬─────────┘          │
│           │                     │                     │                      │
│           │    OpenFeign        │                     │                      │
│           └─────────────────────┼─────────────────────┘                      │
│                                 │                                             │
│  ┌──────────────────┐  ┌──────────────────┐  ┌──────────────────┐          │
│  │  mall-user-service│  │  mall-oss-service │  │  mall-test-service│        │
│  │  (端口: 9002)     │  │  (端口: 9005)     │  │  (端口: 9006)     │        │
│  │  用户/地址管理    │  │  阿里云OSS        │  │  Feign通信测试    │        │
│  └──────────────────┘  └──────────────────┘  └──────────────────┘          │
│                                                                             │
└────────────────────────────────┬────────────────────────────────────────────┘
                                 │ 注册/配置
                                 ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│  ┌───────────────────────────────────────────────────────────────────────┐  │
│  │                    Nacos (192.168.150.101:8848)                        │  │
│  │  ● 服务注册与发现 ● 配置中心 (mongodb.yml, mysql.yml, sentinel.yml...)  │  │
│  └───────────────────────────────────────────────────────────────────────┘  │
│  ┌───────────────────────────────────────────────────────────────────────┐  │
│  │  Sentinel (熔断降级 + 流量控制 + Nacos 规则持久化)                       │  │
│  └───────────────────────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 1.2 模块依赖关系

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                           模块依赖树                                          │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  mall-micro-cloud (父 POM)                                                   │
│  ├── mall-common              ← 公共工具(Result, JsonUtils, JwtUtil, 异常)   │
│  ├── mall-api                 ← Feign 接口 + DTO 定义                       │
│  │   ├── cart                 ← CartFeignClient, CartDTO, CartCreateDTO     │
│  │   ├── order                ← OrderFeignClient, OrderDTO, OrderCreateDTO  │
│  │   ├── product              ← ProductFeignClient, SkuInfoFeignClient      │
│  │   ├── user                 ← LoginFeignClient, ShippingAddressFeignClient│
│  │   ├── config               ← FeignAutoScanConfig                         │
│  │   └── interceptor          ← HeaderInterceptor (请求头透传)              │
│  ├── mall-services (聚合 POM)                                                │
│  │   ├── mall-cart-service    ← 购物车服务 (MongoDB)                        │
│  │   ├── mall-order-service   ← 订单服务 (MySQL + MyBatis-Plus)             │
│  │   ├── mall-product-service ← 商品服务 (MySQL + MyBatis-Plus)             │
│  │   ├── mall-user-service    ← 用户服务                                    │
│  │   ├── mall-oss-service     ← 阿里云OSS                                   │
│  │   └── mall-test-service    ← 测试服务                                    │
│  ├── mall-gateway             ← Spring Cloud Gateway                        │
│  └── mall-exercise            ← 练习模块 (AOP/反射/集合/MP练习)             │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 1.3 技术栈汇总

| 技术 | 版本 | 用途 |
|------|------|------|
| Spring Boot | 3.3.2 | 微服务基础框架 |
| Spring Cloud | 2023.0.1 | 微服务治理体系 |
| Spring Cloud Alibaba | 2023.0.1.0 | 阿里云原生组件 |
| Spring Cloud Gateway | - | API 网关 |
| Spring Cloud OpenFeign | - | 声明式远程调用 |
| Nacos | - | 注册中心 + 配置中心 |
| Sentinel | - | 熔断降级 + 流量控制 |
| MyBatis-Plus | 3.5.15 | ORM 框架 (订单服务) |
| MongoDB | - | 文档数据库 (购物车服务) |
| MySQL 8.0 | - | 关系型数据库 |
| Druid | 1.2.20 | 数据库连接池 |
| Knife4j | 4.5.0 | API 文档 (OpenAPI3) |
| Lombok | - | 简化代码 |
| Fastjson2 | 2.0.61 | JSON 序列化 |
| JJWT | - | JWT Token 鉴权 |

---

## 2. 用户故事驱动

### 2.1 购物车用户故事

| ID | 角色 | 用户故事 | 对应接口 |
|----|------|---------|---------|
| UC-01 | 用户 | 我希望将商品加入购物车，以便后续统一结算 | `POST /cart/add` |
| UC-02 | 用户 | 我希望批量添加商品到购物车，方便一次性操作 | `POST /cart/addBatch` |
| UC-03 | 用户 | 我希望查看我的购物车列表，了解已选商品 | `GET /cart/list/{userId}` |
| UC-04 | 用户 | 我希望分页查询购物车，按条件筛选商品 | `GET /cart/page` |
| UC-05 | 用户 | 我希望修改购物车中商品的数量 | `PUT /cart/updateQuantity` |
| UC-06 | 用户 | 我希望删除购物车中不需要的商品 | `DELETE /cart/delete/{id}` |
| UC-07 | 用户 | 我希望批量删除购物车中的商品 | `DELETE /cart/deleteBatch` |

### 2.2 订单用户故事

| ID | 角色 | 用户故事 | 对应接口 |
|----|------|---------|---------|
| UO-01 | 用户 | 我希望从购物车中选择商品并提交订单 | `POST /order/create` |
| UO-02 | 用户 | 我希望查看我的订单列表，按状态筛选 | `GET /order/page` |
| UO-03 | 用户 | 下单后商品库存能自动扣减 | 远程调用 `POST /skuInfo/deductStock` |
| UO-04 | 用户 | 下单后购物车中已购买商品能自动清空 | 远程调用 `DELETE /cart/deleteBatch` |

---

## 3. 需求提取与分析

### 3.1 功能需求

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                          功能需求矩阵                                        │
├──────────────┬──────────────────────────────────────────────────────────────┤
│   模块       │  功能点                                                      │
├──────────────┼──────────────────────────────────────────────────────────────┤
│  购物车服务   │  ● 添加购物车 (单商品/批量)                                    │
│              │  ● 查询购物车列表 (按用户ID)                                   │
│              │  ● 分页条件查询 (按用户ID/商品名/价格区间)                      │
│              │  ● 更新购物车数量 (下限保护: 数量≥1)                           │
│              │  ● 删除购物车 (单条/批量)                                      │
│              │  ● 购物车数据持久化 (MongoDB)                                  │
│              │  ● 购物车ID策略: userId + skuId 组合唯一键                      │
├──────────────┼──────────────────────────────────────────────────────────────┤
│  订单服务     │  ● 创建订单 (业务编排: 订单+明细+库存+购物车)                   │
│              │  ● 订单编号生成 (雪花算法分布式唯一ID)                          │
│              │  ● 金额计算 (单价×数量=小计, 汇总=总金额)                       │
│              │  ● 分页查询订单 (按用户ID/状态筛选)                             │
│              │  ● 订单明细查询 (关联订单ID)                                   │
│              │  ● 订单状态管理 (0待付款→1待发货→2已发货→3已完成→4已关闭)       │
│              │  ● 订单数据持久化 (MySQL + MyBatis-Plus)                       │
├──────────────┼──────────────────────────────────────────────────────────────┤
│  远程调用     │  ● 订单→商品: 扣减库存 (Feign)                                │
│              │  ● 订单→购物车: 清空已购商品 (Feign)                           │
│              │  ● 请求头透传: 网关密钥/用户ID/Token (HeaderInterceptor)       │
│              │  ● 熔断降级: Sentinel + FallbackFactory                       │
├──────────────┼──────────────────────────────────────────────────────────────┤
│  网关         │  ● JWT Token 校验 (白名单放行/Token过期拦截/自动续期)          │
│              │  ● 请求路由分发 (lb://微服务名)                                 │
│              │  ● 请求耗时监控 (RtGlobalFilter)                               │
│              │  ● 跨域配置 (CORS)                                            │
├──────────────┼──────────────────────────────────────────────────────────────┤
│  基础设施     │  ● Nacos 服务注册与发现                                        │
│              │  ● Nacos 配置中心 (MongoDB/MySQL/日志/Sentinel配置)            │
│              │  ● Sentinel 熔断降级 (Feign 集成)                              │
│              │  ● Knife4j 接口文档                                            │
└──────────────┴──────────────────────────────────────────────────────────────┘
```

### 3.2 非功能需求

| 需求类别 | 具体要求 | 实现方式 |
|---------|---------|---------|
| **高可用** | 单个服务宕机不影响整体 | Nacos 健康检查 + Sentinel 熔断降级 |
| **数据一致性** | 库存扣减与订单创建一致 | 事务回滚 + BusinessException 控制 |
| **安全性** | 接口需登录鉴权 | Gateway JWT 校验 + Token 续期 |
| **可维护性** | 统一错误码和响应格式 | Result + ResultCodeEnum 标准化 |
| **可扩展性** | 新增微服务不影响现有 | Nacos 注册发现 + OpenFeign 解耦 |
| **性能** | 分布式唯一ID高效生成 | 雪花算法 (IdWorker) |

---

## 4. 业务逻辑设计

### 4.1 购物车核心业务流程

```
用户操作               购物车服务 (MongoDB)          商品服务 (MySQL)
    │                       │                           │
    │ 1. 添加商品到购物车      │                           │
    │──────────────────────▶  │                           │
    │                       │ 2. 生成购物车ID             │
    │                       │   (userId + "-" + skuId)    │
    │                       │                           │
    │                       │ 3. 查询购物车是否已有该商品  │
    │                       │   ├─ 已有 → 更新数量(累加)  │
    │                       │   └─ 没有 → 新增购物车记录  │
    │                       │                           │
    │                       │ 4. 保存到 MongoDB           │
    │                       │   (cart集合)               │
    │                       │                           │
    │ 5. 查询购物车列表       │                           │
    │──────────────────────▶  │                           │
    │                       │ 6. 按 userId 查询 MongoDB   │
    │                       │   返回购物车商品列表         │
    │◀──────────────────────│                           │
    │                       │                           │
    │ 7. 更新商品数量        │                           │
    │──────────────────────▶  │                           │
    │                       │ 8. 校验数量≥1, 更新MongoDB  │
    │◀──────────────────────│                           │
    │                       │                           │
    │ 9. 删除购物车商品      │                           │
    │──────────────────────▶  │                           │
    │                       │ 10. 按ID删除MongoDB文档    │
    │◀──────────────────────│                           │
```

### 4.2 订单核心业务流程

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                        订单创建全流程 (业务编排)                               │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  用户提交订单 → OrderController → OrderServiceImpl.create()                   │
│                                                                             │
│  Step 1: 分离数据                                                           │
│  ├── 订单主表数据 → OrderInfo                                                │
│  ├── 订单明细数据 → List<OrderItems>                                         │
│  └── 购物车ID集合 → List<String> cartIds                                     │
│                                                                             │
│  Step 2: 生成订单编号                                                       │
│  └── IdWorker.getIdStr()  → 雪花算法分布式唯一ID                              │
│                                                                             │
│  Step 3: 计算金额                                                           │
│  └── 遍历订单明细: 小计 = 单价 × 数量, 汇总 = 总金额                          │
│                                                                             │
│  Step 4: 保存订单数据                                                       │
│  ├── orderItemsService.saveBatch()   → 保存订单明细表                        │
│  └── orderInfoService.save()         → 保存订单主表                          │
│                                                                             │
│  Step 5: 远程扣减库存 (Feign)                                               │
│  ├── 构建扣减Map: Map<skuId, quantity>                                       │
│  ├── skuInfoFeignClient.deductStock()  → 调用商品服务                        │
│  └── 失败 → 抛出BusinessException, 回滚订单数据                              │
│                                                                             │
│  Step 6: 远程清空购物车 (Feign)                                             │
│  ├── cartFeignClient.removeCart(cartIds)  → 调用购物车服务                   │
│  └── 失败 → 抛出BusinessException, 回滚订单数据                              │
│                                                                             │
│  结果: 订单创建成功 ← 库存扣减成功 ← 购物车清空成功                           │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 4.3 订单状态机

```
                    ┌──────────┐
                    │  待付款   │
                    │  (0)     │
                    └────┬─────┘
                         │
              ┌──────────┼──────────┐
              │ 支付成功  │          │ 超时取消
              ▼          │          ▼
        ┌──────────┐     │    ┌──────────┐
        │  待发货   │     │    │  已关闭   │
        │  (1)     │     │    │  (4)     │
        └────┬─────┘     │    └──────────┘
             │           │
             ▼           │
        ┌──────────┐     │
        │  已发货   │     │
        │  (2)     │     │
        └────┬─────┘     │
             │           │
             ▼           │
        ┌──────────┐     │
        │  已完成   │     │
        │  (3)     │     │
        └──────────┘     │
                         │
                    ┌──────────┐
                    │  无效订单 │
                    │  (5)     │
                    └──────────┘
```

**状态流转规则**:
- 0(待付款) → 1(待发货): 用户支付成功
- 0(待付款) → 4(已关闭): 超时未支付
- 1(待发货) → 2(已发货): 商家发货
- 2(已发货) → 3(已完成): 用户确认收货
- 任何状态 → 5(无效订单): 系统异常处理

### 4.4 数据库实体关系

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                        购物车(订单)数据库关系                                  │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  MongoDB: cart 集合                                                          │
│  ┌──────────────────────────────────────────────────────┐                  │
│  │ {                                                    │                  │
│  │   _id: "userId-skuId",        ← 组合主键              │                  │
│  │   user_id: "116",             ← 用户ID               │                  │
│  │   sku_id: "1",                ← 商品SKU ID           │                  │
│  │   sku_name: "商品名称",        ← 商品名称              │                  │
│  │   price: 100.0,               ← 单价                 │                  │
│  │   image: "url",               ← 图片                 │                  │
│  │   quantity: 2,                ← 数量                 │                  │
│  │   create_time: ISODate(...)   ← 创建时间              │                  │
│  │ }                                                    │                  │
│  └──────────────────────────────────────────────────────┘                  │
│                                                                             │
│  MySQL 关系型数据库:                                                         │
│  ┌────────────────────────────┐    ┌────────────────────────────┐          │
│  │      order_info           │    │      order_items           │          │
│  │  ┌──────────────────────┐  │    │  ┌──────────────────────┐  │          │
│  │  │ order_id (PK)       │  │1   │  │ id (PK, AUTO)       │  │          │
│  │  │ user_id             │──┼──┼──▶│ order_id (FK)        │  │          │
│  │  │ total_amount        │  │    │  │ sku_id              │  │          │
│  │  │ pay_type            │  │    │  │ sku_name            │  │          │
│  │  │ status              │  │    │  │ price               │  │          │
│  │  │ order_type          │  │    │  │ quantity            │  │          │
│  │  │ address_id          │  │    │  │ image               │  │          │
│  │  │ create_time         │  │    │  │ amount              │  │          │
│  │  │ ...                 │  │    │  └──────────────────────┘  │          │
│  │  └──────────────────────┘  │    └────────────────────────────┘          │
│  └────────────────────────────┘                                            │
│                                                                             │
│  MySQL: sku_info (商品服务)                                                   │
│  ┌────────────────────────────┐                                            │
│  │  id (PK)                  │  ← 被 order_items.sku_id 引用               │
│  │  num                      │  ← 库存数量, 下单时扣减                     │
│  │  price, sku_name, ...     │                                              │
│  └────────────────────────────┘                                            │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## 5. 详细设计编码实现

### 5.1 购物车服务 (mall-cart-service)

#### 5.1.1 启动类 — CartServiceApplication.java

```java
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
public class CartServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CartServiceApplication.class, args);
    }
}
```

> **设计要点**: `exclude = DataSourceAutoConfiguration.class` 排除数据源自动配置。因为购物车服务使用 MongoDB 而非 MySQL，如果不禁用会自动寻找数据源配置导致启动失败。

#### 5.1.2 实体类 — Cart.java

```java
@Data
@Document(collection = "cart")
public class Cart {
    @Id
    private String id;              // 编号: userId + "-" + skuId
    @Field("user_id")
    private String userId;          // 用户ID
    @Field("sku_name")
    private String skuName;         // 商品名称
    private Double price;           // 价格
    private String image;           // 图片
    @Field("sku_id")
    private String skuId;           // 商品ID
    private Integer quantity;       // 数量
    @Field("create_time")
    private LocalDateTime createTime; // 创建时间
}
```

> **设计要点**:
> - `@Document(collection = "cart")` — 映射到 MongoDB 的 cart 集合
> - `@Id` — MongoDB 自动生成 _id，但这里使用组合主键 `userId-skuId`
> - `@Field("user_id")` — 自定义 MongoDB 字段名（下划线命名风格）

#### 5.1.3 服务接口 — ICartService.java

```java
public interface ICartService {
    void addToCart(CartCreateDTO cartCreateDTO);           // 添加购物车
    void addToCart(List<CartCreateDTO> cartCreateDTOs);    // 批量添加
    void updateQuantity(CartUpdateDTO cartDTO);            // 更新数量
    Page<CartDTO> page(CartQueryDTO cartQueryDTO);         // 分页查询
    List<CartDTO> list(String userId);                     // 用户购物车列表
    void removeCart(String id);                             // 删除
    void removeCart(List<String> ids);                      // 批量删除
}
```

#### 5.1.4 核心实现 — CartServiceImpl.java

**添加购物车 (addToCart)**:

```java
@Override
public void addToCart(CartCreateDTO cartCreateDTO) {
    // 1. DTO → Entity 转换
    Cart cart = new Cart();
    cart.setId(cartCreateDTO.getUserId() + "-" + cartCreateDTO.getSkuId()); // 组合主键
    cart.setUserId(cartCreateDTO.getUserId());
    cart.setSkuId(cartCreateDTO.getSkuId());
    cart.setSkuName(cartCreateDTO.getSkuName());
    cart.setPrice(cartCreateDTO.getPrice());
    cart.setImage(cartCreateDTO.getImage());
    cart.setCreateTime(LocalDateTime.now());
    cart.setQuantity(cartCreateDTO.getQuantity() == null ? 1 : cartCreateDTO.getQuantity());

    // 2. 查询是否已存在 → 数量累加
    Cart old = mongoTemplate.findById(cart.getId(), Cart.class);
    if (old != null) {
        int oldQty = old.getQuantity() == null ? 0 : old.getQuantity();
        cart.setQuantity(oldQty + cart.getQuantity());
    }

    // 3. 保存到 MongoDB
    mongoTemplate.save(cart);
}
```

> **编程思维链**:
> ① **业务输入**: 用户点击"加入购物车" → 前端发送 `CartCreateDTO`（userId, skuId, skuName, price, quantity）
> ② **主键策略**: 用 `userId + "-" + skuId` 作为 MongoDB 文档 ID，天然去重
> ③ **幂等设计**: 先查后改，已存在则累加数量，不存在则新增
> ④ **空值保护**: `quantity == null ? 1 : ...` 避免 NPE
> ⑤ **数据持久化**: `mongoTemplate.save()` — 有则更新，无则插入

**更新购物车数量 (updateQuantity)**:

```java
@Override
public void updateQuantity(CartUpdateDTO cart) {
    Cart old = mongoTemplate.findById(cart.getId(), Cart.class);
    if (old == null) return;

    // 下限保护：数量不能小于1
    Integer qty = cart.getQuantity();
    old.setQuantity(qty == null || qty < 0 ? 0 : qty);
    mongoTemplate.save(old);
}
```

> **业务约束**: 通过 `qty < 0 ? 0 : qty` 实现数量下限保护，防止恶意传负数

**分页查询 (page)**:

```java
@Override
public Page<CartDTO> page(CartQueryDTO cartQueryDTO) {
    // 1. 构建动态条件 (用户ID/商品名/价格区间)
    Criteria criteria = new Criteria();
    if (cartQueryDTO.getUserId() != null)
        criteria.and("user_id").is(cartQueryDTO.getUserId());
    if (cartQueryDTO.getSkuName() != null)
        criteria.and("sku_name").regex(cartQueryDTO.getSkuName()); // 模糊匹配
    if (cartQueryDTO.getMinPrice() != null)
        criteria.and("price").gt(cartQueryDTO.getMinPrice());
    if (cartQueryDTO.getMaxPrice() != null)
        criteria.and("price").lt(cartQueryDTO.getMaxPrice());

    // 2. 先 count 再查询 (分页参数分离)
    long total = mongoTemplate.count(Query.query(criteria), Cart.class);
    Query query = Query.query(criteria)
            .skip((long) (cartQueryDTO.getPageNum() - 1) * cartQueryDTO.getPageSize())
            .limit(cartQueryDTO.getPageSize())
            .with(Sort.by(Sort.Direction.DESC, "createTime"));

    List<Cart> carts = mongoTemplate.find(query, Cart.class);

    // 3. 封装分页结果
    Page<CartDTO> pageResult = new Page<>(cartQueryDTO.getPageNum(), cartQueryDTO.getPageSize(), total);
    pageResult.setRecords(JsonUtils.toList(JsonUtils.toJson(carts), CartDTO.class));
    return pageResult;
}
```

> **MongoDB 分页要点**: 由于 MongoDB 没有 MyBatis-Plus 的 Page 插件，需要手动实现 `count` + `skip` + `limit`

#### 5.1.5 控制器 — CartController.java

```java
@Tag(name = "购物车接口")
@RestController
@RequestMapping("/cart")
public class CartController {
    @Autowired
    private ICartService cartService;

    @Operation(summary = "添加购物车")
    @PostMapping("/add")
    public Result addToCar(@RequestBody CartCreateDTO cartCreateDTO) {
        cartService.addToCart(cartCreateDTO);
        return Result.success();
    }

    @Operation(summary = "批量添加购物车")
    @PostMapping("/addBatch")
    public Result addToCar(@RequestBody List<CartCreateDTO> cartCreateDTOs) {
        cartService.addToCart(cartCreateDTOs);
        return Result.success();
    }

    @Operation(summary = "更新购物车数量")
    @PutMapping("/updateQuantity")
    public Result updateQuantity(@RequestBody CartUpdateDTO cartUpdateDTO) {
        cartService.updateQuantity(cartUpdateDTO);
        return Result.success();
    }

    @Operation(summary = "获取购物车列表")
    @GetMapping("/page")
    public Page<CartDTO> page(CartQueryDTO cartQueryDTO) {
        return cartService.page(cartQueryDTO);
    }

    @Operation(summary = "获取用户购物车列表")
    @GetMapping("/list/{userId}")
    public Result<List<CartDTO>> list(@PathVariable String userId) {
        return Result.success(cartService.list(userId));
    }

    @Operation(summary = "删除购物车")
    @DeleteMapping("/delete/{id}")
    public Result removeCart(@PathVariable String id) {
        cartService.removeCart(id);
        return Result.success();
    }

    @Operation(summary = "批量删除购物车")
    @DeleteMapping("/deleteBatch")
    public Result removeCart(@RequestBody List<String> ids) {
        cartService.removeCart(ids);
        return Result.success();
    }
}
```

### 5.2 订单服务 (mall-order-service)

#### 5.2.1 启动类 — OrderServiceApplication.java

```java
@SpringBootApplication(scanBasePackages = "itcast.cloud.mall")
@MapperScan("itcast.cloud.mall.services.order.mapper")
public class OrderServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }
}
```

> **关键配置**: `scanBasePackages = "itcast.cloud.mall"` 扫描全部包，确保 Feign 客户端和通用组件能被注入

#### 5.2.2 实体类

**OrderInfo.java — 订单主表**:

```java
@Data
@TableName("order_info")
public class OrderInfo implements Serializable {
    @TableId("order_id")
    private String orderId;           // 订单编号 (雪花算法生成)

    @TableField("create_time")
    private LocalDateTime createTime; // 提交时间

    @TableField("user_id")
    private Long userId;              // 用户帐号

    @TableField("total_amount")
    private Double totalAmount;       // 订单总金额

    @TableField("pay_type")
    private Integer payType;          // 支付方式: 0未支付 1支付宝 2微信 3银行卡

    @TableField("status")
    private Integer status;           // 订单状态: 0待付款 1待发货 2已发货 3已完成 4已关闭 5无效

    @TableField("order_type")
    private Integer orderType;        // 订单类型: 0正常 1秒杀

    @TableField("address_id")
    private Long addressId;           // 收货人地址编号

    @TableField("transaction_id")
    private String transactionId;     // 交易流水号

    @TableField("confirm_status")
    private Integer confirmStatus;    // 确认收货: 0未确认 1已确认

    @TableField("payment_time")
    private LocalDateTime paymentTime; // 支付时间

    @TableField("delivery_time")
    private LocalDateTime deliveryTime; // 发货时间

    @TableField("receive_time")
    private LocalDateTime receiveTime; // 收货时间

    @TableField("update_time")
    private LocalDateTime updateTime;  // 修改时间
}
```

**OrderItems.java — 订单明细表**:

```java
@Data
@TableName("order_items")
public class OrderItems implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;                  // 主键 (自增)

    @TableField("order_id")
    private String orderId;           // 订单ID

    @TableField("price")
    private Double price;             // 销售价格

    @TableField("quantity")
    private Integer quantity;         // 购买数量

    @TableField("sku_id")
    private Long skuId;               // 商品SKU_ID

    @TableField("sku_name")
    private String skuName;           // 商品名称

    @TableField("image")
    private String image;             // 图片地址

    @TableField("amount")
    private Double amount;            // 金额合计
}
```

#### 5.2.3 Mapper 层

```java
// OrderInfoMapper.java
public interface OrderInfoMapper extends BaseMapper<OrderInfo> { }

// OrderItemsMapper.java
public interface OrderItemsMapper extends BaseMapper<OrderItems> { }
```

> **设计要点**: 继承 `BaseMapper<T>` 即可获得 MyBatis-Plus 提供的全套 CRUD 方法，无需编写 XML

#### 5.2.4 服务层 — 订单编排核心

**IOrderService.java — 服务接口**:

```java
public interface IOrderService {
    void create(OrderCreateDTO orderCreateDTO) throws Exception;  // 创建订单
    Page<OrderDTO> page(OrderQueryDTO query);                     // 分页查询
}
```

**OrderServiceImpl.java — 核心业务编排**:

```java
@Service
public class OrderServiceImpl implements IOrderService {

    @Autowired
    private IOrderInfoService orderInfoService;
    @Autowired
    private IOrderItemsService orderItemsService;
    @Autowired
    private SkuInfoFeignClient skuInfoFeignClient;     // 远程: 商品服务
    @Autowired
    private CartFeignClient cartFeignClient;            // 远程: 购物车服务

    /**
     * 创建订单 — 核心业务编排
     * 步骤: 分离数据 → 生成ID → 计算金额 → 保存订单 → 扣减库存 → 清空购物车
     */
    @Override
    public void create(OrderCreateDTO orderCreateDTO) throws Exception {
        // ========== 1. 分离数据 ==========
        OrderInfo orderInfo = JsonUtils.toObj(JsonUtils.toJson(orderCreateDTO), OrderInfo.class);
        List<OrderItems> orderItemsList = JsonUtils.toList(
                JsonUtils.toJson(orderCreateDTO.getOrderItemsList()), OrderItems.class);
        List<String> cartIds = JsonUtils.toList(
                JsonUtils.toJson(orderCreateDTO.getCartIds()), String.class);

        // ========== 2. 生成订单编号 (雪花算法) ==========
        String orderId = IdWorker.getIdStr();

        // ========== 3. 计算金额 ==========
        double totalAmount = 0.0;
        for (OrderItems item : orderItemsList) {
            double amount = item.getQuantity() * item.getPrice();
            item.setAmount(amount);
            item.setOrderId(orderId);
            totalAmount += amount;
        }

        // ========== 4. 保存订单数据 ==========
        orderItemsService.saveBatch(orderItemsList);  // 批量保存明细
        orderInfo.setOrderId(orderId);
        orderInfo.setTotalAmount(totalAmount);
        orderInfoService.save(orderInfo);              // 保存主表

        // ========== 5. 远程扣减库存 ==========
        Map<Long, Integer> deductMap = orderItemsList.stream().collect(
                Collectors.toMap(OrderItems::getSkuId, OrderItems::getQuantity));
        Result stockResult = skuInfoFeignClient.deductStock(deductMap);
        if (!stockResult.getCode().equals(ResultCodeEnum.SUCCESS.getCode())) {
            throw new BusinessException(stockResult.getCode(), stockResult.getMsg());
        }

        // ========== 6. 远程清空购物车 ==========
        Result cartResult = cartFeignClient.removeCart(cartIds);
        if (!cartResult.getCode().equals(ResultCodeEnum.SUCCESS.getCode())) {
            throw new BusinessException(cartResult.getCode(), cartResult.getMsg());
        }
        // ========== 订单创建完成 ==========
    }

    /**
     * 分页查询订单 (含订单明细)
     */
    @Override
    public Page<OrderDTO> page(OrderQueryDTO query) {
        Page<OrderDTO> result = orderInfoService.page(query);
        List<OrderDTO> records = result.getRecords().stream().map(order -> {
            List<OrderItemsDTO> orderItems = orderItemsService.listByOrderId(order.getOrderId());
            order.setOrderItemsList(orderItems);
            return order;
        }).collect(Collectors.toList());
        result.setRecords(records);
        return result;
    }
}
```

> **编程思维链 — 业务编排的 6 步设计**:
>
> **Step 1 分离数据**: 前端一次性传入 `OrderCreateDTO`，包含订单信息 + 明细列表 + 购物车ID。先按职责拆分为 `OrderInfo`(主表)、`OrderItems`(明细)、`cartIds`(购物车)，各自进入不同的处理流程。
>
> **Step 2 生成ID**: 使用 `IdWorker.getIdStr()` 生成雪花算法分布式唯一ID。订单主表和明细表共享同一个 `orderId`，通过 `order_id` 字段关联。
>
> **Step 3 金额计算**: 遍历明细逐项计算 `amount = quantity × price`，同时累加 `totalAmount`。这是纯内存计算，无 I/O 开销。
>
> **Step 4 保存订单**: 先保存明细再保存主表。明细用 `saveBatch` 批量插入，主表单条保存。顺序重要: 明细先保存以便外键约束不冲突。
>
> **Step 5 远程扣减库存**: 通过 `SkuInfoFeignClient` 远程调用商品服务。如果库存不足，商品服务抛出 `BusinessException(STOCK_SHORTAGE)`，Feign 将异常传递回来，订单服务也抛出异常 → 回滚订单数据。
>
> **Step 6 远程清空购物车**: 通过 `CartFeignClient` 远程调用购物车服务。同样，失败则回滚。
>
> **关键设计**: 整个 `create()` 方法**没有** `@Transactional` 注解！这意味着如果 Step 5 或 Step 6 失败，Step 4 保存的订单数据不会被自动回滚（MySQL 层面的本地事务会提交）。这是当前实现的**事务边界问题**，需要引入分布式事务（如 Seata）或手动补偿机制来解决。

**OrderInfoServiceImpl.java — 订单信息查询**:

```java
@Service
public class OrderInfoServiceImpl extends ServiceImpl<OrderInfoMapper, OrderInfo>
        implements IOrderInfoService {

    @Override
    public Page<OrderDTO> page(OrderQueryDTO query) {
        LambdaQueryChainWrapper<OrderInfo> queryWrapper = new LambdaQueryChainWrapper<>(baseMapper);
        // 动态条件: 用户ID + 订单状态
        if (query.getUserId() != null)
            queryWrapper.eq(OrderInfo::getUserId, query.getUserId());
        if (query.getStatus() != null)
            queryWrapper.eq(OrderInfo::getStatus, query.getStatus());
        queryWrapper.orderByDesc(OrderInfo::getCreateTime);  // 最新在前
        queryWrapper.select(OrderInfo::getOrderId, OrderInfo::getCreateTime,
                OrderInfo::getTotalAmount);  // 只查需要的字段

        Page page = new Page<>(query.getPageNum(), query.getPageSize());
        Page result = page(page, queryWrapper);
        result.setRecords(JsonUtils.toList(JsonUtils.toJson(result.getRecords()), OrderDTO.class));
        return result;
    }
}
```

**OrderItemsServiceImpl.java — 订单明细查询**:

```java
@Service
public class OrderItemsServiceImpl extends ServiceImpl<OrderItemsMapper, OrderItems>
        implements IOrderItemsService {

    @Override
    public List<OrderItemsDTO> listByOrderId(Long orderId) {
        List<OrderItems> list = new LambdaQueryChainWrapper(baseMapper)
                .eq(OrderItems::getOrderId, orderId)
                .select(OrderItems::getSkuName, OrderItems::getImage,
                        OrderItems::getPrice, OrderItems::getQuantity)
                .list();
        return JsonUtils.toList(JsonUtils.toJson(list), OrderItemsDTO.class);
    }
}
```

#### 5.2.5 控制器 — OrderController.java

```java
@Tag(name = "订单服务")
@RestController
@RequestMapping("/order")
public class OrderController {
    @Autowired
    private IOrderService orderService;

    @Operation(summary = "创建订单")
    @PostMapping("/create")
    public Result create(@RequestBody OrderCreateDTO orderCreateDTO) throws Exception {
        orderService.create(orderCreateDTO);
        return Result.success();
    }

    @Operation(summary = "分页查询订单")
    @GetMapping("/page")
    public Result<Page<OrderDTO>> page(OrderQueryDTO query) {
        return Result.success(orderService.page(query));
    }
}
```

### 5.3 OpenFeign 远程调用

#### 5.3.1 购物车 Feign 客户端 — CartFeignClient.java

```java
@FeignClient(name = "mall-cart-service", contextId = "cart-feign")
public interface CartFeignClient {

    @DeleteMapping("/cart/delete/{id}")
    Result removeCart(@PathVariable String id);

    @DeleteMapping("/cart/deleteBatch")
    Result removeCart(@RequestBody List<String> ids);
}
```

> **Feign 调用原理**: 订单服务无需知道购物车服务的 IP 和端口，只需声明 `@FeignClient(name = "mall-cart-service")`。Feign 会通过 Nacos 发现 `mall-cart-service` 的实例列表，然后使用负载均衡策略选择一个实例发起 HTTP 请求。

#### 5.3.2 商品服务 Feign 客户端 — SkuInfoFeignClient.java

```java
@FeignClient(name = "mall-product-service", contextId = "skuInfo-feign")
public interface SkuInfoFeignClient {
    @PostMapping("/skuInfo/deductStock")
    Result deductStock(@RequestBody Map<Long, Integer> deductMap);
}
```

#### 5.3.3 Feign 自动扫描配置 — FeignAutoScanConfig.java

```java
@Configuration
@EnableFeignClients(basePackages = "itcast.cloud.mall.api")
public class FeignAutoScanConfig {
    // 在 mall-api 模块统一开启 Feign 扫描，全局生效
}
```

> **设计要点**: 将 `@EnableFeignClients` 放在公共模块 `mall-api` 中，所有微服务只需引入 `mall-api` 依赖即可自动扫描到所有 Feign 客户端，无需每个服务重复配置。

#### 5.3.4 请求头透传 — HeaderInterceptor.java

```java
@Slf4j
@Component
@Setter
@ConfigurationProperties(prefix = "header")
public class HeaderInterceptor implements RequestInterceptor {

    private Set<String> alloweds = new HashSet<>();

    @PostConstruct
    public void init() {
        if (alloweds.isEmpty()) {
            // 默认白名单: 认证和用户信息
            alloweds.add("Authorization");
            alloweds.add("X-User-Id");
            alloweds.add("X-User-Role");
            alloweds.add("X-Trace-Id");
            alloweds.add("X-Gateway-Secret");
        }
    }

    @Override
    public void apply(RequestTemplate requestTemplate) {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) return;

        HttpServletRequest request = attributes.getRequest();
        Enumeration<String> headerNames = request.getHeaderNames();
        if (headerNames == null) return;

        while (headerNames.hasMoreElements()) {
            String headerName = headerNames.nextElement().toLowerCase();
            alloweds.stream()
                    .map(String::toLowerCase)
                    .filter(headerName::equals)
                    .forEach(e -> {
                        Enumeration<String> headerValues = request.getHeaders(headerName);
                        while (headerValues.hasMoreElements()) {
                            String headerValue = headerValues.nextElement();
                            if (StrUtil.isNotBlank(headerValue)) {
                                requestTemplate.header(headerName, headerValue);
                            }
                        }
                    });
        }
    }
}
```

> **核心价值**: 在微服务间调用时，通过 Feign 拦截器自动将上游请求的 Header（如登录 Token、用户ID、网关密钥）透传到下游服务，确保认证链路不断裂。
>
> **白名单机制**: 只透传配置的 Header 白名单，避免敏感信息泄露。

### 5.4 商品服务 — 库存扣减

#### 5.4.1 控制器 — SkuInfoController.java

```java
@Tag(name = "SKU商品模块")
@RestController
@RequestMapping("/skuInfo")
public class SkuInfoController {
    @Autowired
    private ISkuInfoService skuInfoService;

    @Operation(summary = "扣减库存")
    @PostMapping("/deductStock")
    public Result deductStock(@RequestBody Map<Long, Integer> deductMap) {
        skuInfoService.decreaseStock(deductMap);
        return Result.success();
    }
}
```

#### 5.4.2 核心实现 — SkuInfoServiceImpl.java

```java
@Service
public class SkuInfoServiceImpl extends ServiceImpl<SkuInfoMapper, SkuInfo>
        implements ISkuInfoService {

    @Override
    public void decreaseStock(Map<Long, Integer> deductMap) {
        // 1. 安全检查
        if (deductMap == null || deductMap.isEmpty()) {
            throw new BusinessException(ResultCodeEnum.NO_VALID_PRODUCT_FASTENER_DATA);
        }

        // 2. 批量查询库存
        List<Long> skuIds = deductMap.keySet().stream().collect(Collectors.toList());
        List<SkuInfo> skuInfos = baseMapper.selectByIds(skuIds);

        // 3. 逐项校验并扣减
        List<SkuInfo> updateList = new ArrayList<>();
        for (SkuInfo skuInfo : skuInfos) {
            if (skuInfo.getNum() < deductMap.get(skuInfo.getId())) {
                throw new BusinessException(ResultCodeEnum.STOCK_SHORTAGE); // 库存不足
            }
            skuInfo.setNum(skuInfo.getNum() - deductMap.get(skuInfo.getId()));
            updateList.add(skuInfo);
        }

        // 4. 批量更新
        baseMapper.updateById(updateList);
    }
}
```

> **编程思维链**:
> 1. **参数校验**: 先做安全校验，空Map直接抛出 NO_VALID_PRODUCT_FASTENER_DATA 异常
> 2. **查询库存**: 批量查询，避免逐个查询的 N+1 问题
> 3. **逐项校验**: 遍历查询结果，每个 SKU 检查库存是否充足
> 4. **批量更新**: 收集所有需要更新的记录，一次 `updateById` 批量更新
>
> **缺陷分析**: 此处的库存扣减存在**并发安全问题**。在高并发场景下，两个请求同时读取到库存为 10，各自扣减 5，最终库存应为 0 但实际为 5（丢失更新）。生产环境需要使用 `UPDATE ... SET num = num - #{quantity} WHERE id = #{id} AND num >= #{quantity}` 的乐观锁 SQL 或 Redis Lua 脚本保证原子性。

### 5.5 Gateway 网关

#### 5.5.1 路由配置 — application.yml

```yaml
spring:
  cloud:
    gateway:
      default-filters:
        - Auth=/api/user/login,/api/user/userInfo/register,/api/product/**,...
      routes:
        - id: mall-order-service
          uri: lb://mall-order-service
          predicates:
            - Path=/api/order/**
          filters:
            - StripPrefix=1
        - id: mall-cart-service
          uri: lb://mall-cart-service
          predicates:
            - Path=/api/cart/**
          filters:
            - StripPrefix=1
        - id: mall-product-service
          uri: lb://mall-product-service
          predicates:
            - Path=/api/product/**
          filters:
            - StripPrefix=1
```

> **路由规则**: `lb://mall-order-service` 表示使用 Nacos 负载均衡发现 `mall-order-service` 服务实例。`StripPrefix=1` 去掉 `/api` 前缀再转发给微服务。

#### 5.5.2 JWT 认证过滤器 — AuthGatewayFilterFactory.java

```java
@Component
public class AuthGatewayFilterFactory extends AbstractGatewayFilterFactory<AuthGatewayFilterFactory.Config> {

    @Autowired
    private JwtUtil jwtUtil;

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();
            ServerHttpResponse response = exchange.getResponse();
            String path = request.getURI().getPath();

            // 1. 白名单放行 (登录/注册/接口文档/商品浏览)
            for (String pattern : config.getPatterns()) {
                if (PATH_MATCHER.match(pattern, path)) {
                    // 注入网关密钥，供下游 Feign 调用使用
                    ServerHttpRequest newRequest = request.mutate()
                            .header("X-Gateway-Secret", "mall-micro-8080")
                            .build();
                    return chain.filter(exchange.mutate().request(newRequest).build());
                }
            }

            // 2. Token 校验
            String token = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (token == null || token.isEmpty())
                return writeErrorResponse(response, ResultCodeEnum.UNAUTHORIZED);
            if (!jwtUtil.validateToken(token))
                return writeErrorResponse(response, ResultCodeEnum.TOKEN_EXPIRED);

            // 3. 解析 Token → 传递用户信息到下游
            Claims claims = jwtUtil.parseToken(token);
            ServerHttpRequest newRequest = request.mutate()
                    .header("X-User-Id", claims.getSubject())
                    .header("X-Gateway-Secret", "mall-micro-8080")
                    .build();

            // 4. Token 自动续期 (无感知刷新)
            String newToken = jwtUtil.createToken(Long.parseLong(claims.getSubject()), claims);
            return chain.filter(exchange.mutate().request(newRequest).build())
                    .then(Mono.fromRunnable(() ->
                            response.getHeaders().set(HttpHeaders.AUTHORIZATION, newToken)));
        };
    }
}
```

> **四步过滤逻辑**:
> 1. **白名单匹配**: 登录/注册/商品浏览等公开接口直接放行，同时注入 `X-Gateway-Secret`
> 2. **Token 校验**: 从 `Authorization` 头提取 Token，验证有效性
> 3. **用户信息透传**: 解析 Token 中的 `userId`，以 `X-User-Id` 请求头传递给下游微服务
> 4. **Token 续期**: 每次请求都生成新 Token 放入响应头，实现无感知续期

#### 5.5.3 请求耗时监控 — RtGlobalFilter.java

```java
@Component
public class RtGlobalFilter implements GlobalFilter, Ordered {
    @Override
    public int getOrder() { return 0; }  // 最高优先级

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startTime = System.currentTimeMillis();
        return chain.filter(exchange).doFinally(signalType -> {
            long duration = System.currentTimeMillis() - startTime;
            HttpStatusCode statusCode = exchange.getResponse().getStatusCode();
            // 4xx/5xx 用 warn 级别，其他用 info
            if (statusCode != null && (statusCode.is4xxClientError() || statusCode.is5xxServerError()))
                log.warn("请求结束 [{}] 状态码: {} 耗时: {}ms", requestInfo, statusCode.value(), duration);
            else
                log.info("请求结束 [{}] 状态码: {} 耗时: {}ms", requestInfo, statusCode.value(), duration);
        });
    }
}
```

### 5.6 Nacos & Sentinel 集成

#### 5.6.1 Nacos 配置中心

**订单服务配置 (application-dev.yml)**:
```yaml
server:
  port: 9004
spring:
  config:
    import:
      - nacos:mysql.yml?group=ORDER_GROUP    # MySQL 配置
      - nacos:mybatis.yml                      # MyBatis 配置
      - nacos:log.yml                          # 日志配置
      - nacos:knife4j.yml                      # 文档配置
      - nacos:sentinel.yml                     # Sentinel 配置
```

**购物车服务配置 (application-dev.yml)**:
```yaml
server:
  port: 9003
spring:
  config:
    import:
      - nacos:mongodb.yml?group=CART_GROUP   # MongoDB 配置
      - nacos:log.yml                         # 日志配置
```

#### 5.6.2 Sentinel 熔断降级

**Feign + Sentinel 集成**:

```xml
<!-- 引入 Sentinel 依赖 -->
<dependency>
    <groupId>com.alibaba.cloud</groupId>
    <artifactId>spring-cloud-starter-alibaba-sentinel</artifactId>
</dependency>
<dependency>
    <groupId>com.alibaba.csp</groupId>
    <artifactId>sentinel-datasource-nacos</artifactId>
</dependency>
```

**熔断降级工厂 — ProductFallbackFactory.java**:

```java
@Slf4j
@Component
public class ProductFallbackFactory implements FallbackFactory<ProductFeignClient> {

    @Override
    public ProductFeignClient create(Throwable cause) {
        log.error("【熔断降级】商品服务远程调用失败: {}", cause.getMessage(), cause);

        return new ProductFeignClient() {
            @Override
            public Result<Page<ProductDTO>> page(ProductQueryDTO queryDTO) {
                log.warn("【降级】分页查询商品失败，返回空分页");
                return Result.success(new Page<>());
            }

            @Override
            public Result<ProductDetailDTO> getBySpuId(Long spuId) {
                log.warn("【降级】获取商品详情失败 spuId={}", spuId);
                return Result.success(null);
            }

            @Override
            public Result<List<CategoryDTO>> listAllCategories() {
                log.warn("【降级】获取全部分类失败，返回空列表");
                return Result.success(Collections.emptyList());
            }
            // ... 其他降级方法
        };
    }
}
```

**配送地址降级工厂 — ShippingAddressFallbackFactory.java**:

```java
@Slf4j
@Component
public class ShippingAddressFallbackFactory
        implements FallbackFactory<ShippingAddressFeignClient> {

    @Override
    public ShippingAddressFeignClient create(Throwable cause) {
        log.error("【熔断降级】用户服务远程调用失败: {}", cause.getMessage(), cause);

        return new ShippingAddressFeignClient() {
            @Override
            public Result<List<ShippingAddressDTO>> listByUserId(String userId) {
                log.warn("【降级】查询用户地址失败，返回空列表 userId={}", userId);
                // 降级策略: 返回兜底地址，不阻塞业务流程
                List<ShippingAddressDTO> fallbackList = new ArrayList<>();
                ShippingAddressDTO fallback = new ShippingAddressDTO();
                fallback.setId(0L);
                fallback.setShippingAddress("地址服务暂不可用，请稍后重试");
                fallback.setName("降级兜底-配送地址");
                fallbackList.add(fallback);
                return Result.success(fallbackList);
            }
        };
    }
}
```

> **FallbackFactory vs Fallback**:
> - `Fallback`: 无法获取远程调用失败的具体原因
> - `FallbackFactory`: 可以拿到 `Throwable cause`，便于日志排查和分级降级策略

### 5.7 通用组件

#### 5.7.1 统一响应 — Result.java

```java
@Data
public class Result<T> {
    private Integer code;
    private String msg;
    private T data;

    public static <T> Result<T> success() {
        return build(ResultCodeEnum.SUCCESS.getCode(), ResultCodeEnum.SUCCESS.getMsg(), null);
    }
    public static <T> Result<T> success(T data) {
        return build(ResultCodeEnum.SUCCESS.getCode(), ResultCodeEnum.SUCCESS.getMsg(), data);
    }
    public static <T> Result<T> fail(Integer code, String msg) {
        return build(code, msg, null);
    }
    public static <T> Result<T> fail(ResultCodeEnum enums) {
        return build(enums.getCode(), enums.getMsg(), null);
    }
}
```

#### 5.7.2 统一异常码 — ResultCodeEnum.java

```java
@Getter
public enum ResultCodeEnum {
    // HTTP 标准码 (1~999)
    SUCCESS(200, "操作成功"),
    UNAUTHORIZED(401, "未登录，请先登录"),
    TOKEN_EXPIRED(4001, "登录令牌已过期，请重新登录"),

    // 业务异常码 (5000~5999)
    STOCK_SHORTAGE(5001, "商品库存不足"),
    NO_VALID_PRODUCT_FASTENER_DATA(5002, "没有有效的商品扣减数据");
}
```

#### 5.7.3 业务异常 — BusinessException.java

```java
@Getter
public class BusinessException extends RuntimeException {
    private final Integer code;

    public BusinessException(ResultCodeEnum codeEnum) {
        super(codeEnum.getMsg());
        this.code = codeEnum.getCode();
    }
    public BusinessException(Integer code, String msg) {
        super(msg);
        this.code = code;
    }
}
```

### 5.8 测试用例覆盖

#### 5.8.1 购物车服务测试 — ICartServiceTest.java

```java
@SpringBootTest
class ICartServiceTest {
    @Autowired
    private ICartService cartService;

    @Test
    public void testAddToCart() {
        // 测试单个添加 + 批量添加
        CartCreateDTO cart = new CartCreateDTO();
        cart.setUserId("1");
        cart.setSkuName("测试商品");
        cart.setPrice(10.0);
        cart.setSkuId("1");
        cart.setQuantity(2);
        cartService.addToCart(cart);
        // ... 批量添加测试
    }

    @Test
    public void testPage() {
        // 测试分页查询 + 条件筛选
        CartQueryDTO query = new CartQueryDTO();
        query.setUserId("1");
        query.setPageNum(1);
        query.setPageSize(2);
        Page<CartDTO> page = cartService.page(query);
    }

    @Test
    public void testRemoveCart() {
        // 测试单个删除 + 批量删除
        cartService.removeCart("1-1");
        cartService.removeCart(List.of("1-2", "1-3"));
    }
}
```

#### 5.8.2 订单编排测试 — OrderServiceTest.java

```java
@SpringBootTest
public class OrderServiceTest {
    @Autowired
    private IOrderService orderService;

    @BeforeEach
    void setUp() {
        // 模拟 Web 请求上下文 (Feign HeaderInterceptor 需要)
        MockHttpServletRequest mockRequest = new MockHttpServletRequest();
        mockRequest.addHeader("X-Gateway-Secret", "mall-micro-8080");
        mockRequest.addHeader("Authorization", "Bearer test-token");
        mockRequest.addHeader("X-User-Id", "116");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(mockRequest));
    }

    @Test
    public void testCreate() throws Exception {
        // 完整测试: 创建订单 → 库存扣减 → 购物车清理
        OrderCreateDTO orderCreateDTO = new OrderCreateDTO();
        orderCreateDTO.setUserId(116L);
        // 构建订单明细...
        orderCreateDTO.setOrderItemsList(orderItemsList);
        orderCreateDTO.setCartIds(List.of("116-4", "116-13"));

        orderService.create(orderCreateDTO);
        // 验证: 订单已入库, 金额正确, 明细数量正确
    }

    @Test
    public void testCreateWithInsufficientStock() {
        // 测试库存不足场景
        // 设置极大数量 → 必然触发 STOCK_SHORTAGE 异常
        assertThrows(Exception.class, () -> orderService.create(orderCreateDTO));
    }
}
```

---

## 6. 数据流全链路追踪

### 6.1 从"加入购物车"到"提交订单"的完整链路

```
┌─────────────────────────────────────────────────────────────────────────────────────┐
│                        购物车→订单 全链路数据流                                       │
├─────────────────────────────────────────────────────────────────────────────────────┤
│                                                                                     │
│  Step 1: 用户浏览商品 → 加入购物车                                                    │
│  ─────────────────────────────────────────────────────────────────────────────────── │
│  客户端                          Gateway             Cart-Service                    │
│    │                               │                     │                           │
│    │ POST /api/cart/add            │                     │                           │
│    │ Body: {userId,skuId,price,qty}│                     │                           │
│    │ Authorization: Bearer xxx     │                     │                           │
│    │──────────────────────────────▶│                     │                           │
│    │                               │ JWT校验 → 放行      │                           │
│    │                               │ StripPrefix: /api   │                           │
│    │                               │────────────────────▶│                           │
│    │                               │                     │ CartController.addToCart() │
│    │                               │                     │ CartServiceImpl.addToCart()│
│    │                               │                     │   ├─ 生成ID: userId-skuId  │
│    │                               │                     │   ├─ 查重: findById()      │
│    │                               │                     │   ├─ 数量累加              │
│    │                               │                     │   └─ MongoDB save()        │
│    │◀──────────────────────────────│─────────────────────│                           │
│    │ 200 {code:200, msg:"操作成功"} │                     │                           │
│                                                                                     │
│  Step 2: 用户提交订单（核心编排）                                                      │
│  ─────────────────────────────────────────────────────────────────────────────────── │
│  客户端              Gateway           Order-Service    Product-Service   Cart-Service│
│    │                   │                   │                 │                │      │
│    │ POST /api/order/  │                   │                 │                │      │
│    │ create            │                   │                 │                │      │
│    │──────────────────▶│                   │                 │                │      │
│    │                   │ JWT校验 → 放行    │                 │                │      │
│    │                   │ StripPrefix: /api │                 │                │      │
│    │                   │──────────────────▶│                 │                │      │
│    │                   │                   │ OrderController.create()         │      │
│    │                   │                   │ OrderServiceImpl.create()        │      │
│    │                   │                   │   ├─ 1.分离数据                  │      │
│    │                   │                   │   ├─ 2.IdWorker生成ID            │      │
│    │                   │                   │   ├─ 3.计算金额(totalAmount)     │      │
│    │                   │                   │   ├─ 4.保存订单(MySQL)           │      │
│    │                   │                   │   │  ├─ saveBatch(明细)          │      │
│    │                   │                   │   │  └─ save(主表)               │      │
│    │                   │                   │   │                              │      │
│    │                   │                   │   ├─ 5.远程扣减库存              │      │
│    │                   │                   │   │  ──────────────────────────▶│      │
│    │                   │                   │   │   POST /skuInfo/deductStock  │      │
│    │                   │                   │   │   Body: {1:2, 2:1}          │      │
│    │                   │                   │   │   (Feign + HeaderInterceptor)│      │
│    │                   │                   │   │                              │      │
│    │                   │                   │   │   │  SkuInfoController       │      │
│    │                   │                   │   │   │  SkuInfoServiceImpl      │      │
│    │                   │                   │   │   │   ├─ 参数校验             │      │
│    │                   │                   │   │   │   ├─ 查询库存             │      │
│    │                   │                   │   │   │   ├─ 库存充足? 扣减       │      │
│    │                   │                   │   │   │   └─ UPDATE sku_info      │      │
│    │                   │                   │   │◀────────────────────────────│      │
│    │                   │                   │   │   200 {code:200}             │      │
│    │                   │                   │   │                              │      │
│    │                   │                   │   ├─ 6.远程清空购物车            │      │
│    │                   │                   │   │  ──────────────────────────────────▶│
│    │                   │                   │   │   DELETE /cart/deleteBatch    │      │
│    │                   │                   │   │   Body: ["116-4","116-13"]   │      │
│    │                   │                   │   │                              │      │
│    │                   │                   │   │   │  CartController          │      │
│    │                   │                   │   │   │  CartServiceImpl         │      │
│    │                   │                   │   │   │   ├─ Query.query(ids)    │      │
│    │                   │                   │   │   │   └─ mongoTemplate.remove│      │
│    │                   │                   │   │◀────────────────────────────────────│
│    │                   │                   │   │   200 {code:200}             │      │
│    │                   │                   │                                  │      │
│    │◀──────────────────│───────────────────│                                  │      │
│    │ 200 {code:200}    │                   │                                  │      │
│    │ "操作成功"        │                   │                                  │      │
│                                                                                     │
│  Step 3: 用户查询订单列表                                                             │
│  ─────────────────────────────────────────────────────────────────────────────────── │
│  客户端              Gateway           Order-Service                               │
│    │                   │                   │                                        │
│    │ GET /api/order/   │                   │                                        │
│    │ page?userId=116   │                   │                                        │
│    │──────────────────▶│                   │                                        │
│    │                   │──────────────────▶│                                        │
│    │                   │                   │ OrderController.page()                  │
│    │                   │                   │ OrderServiceImpl.page()                  │
│    │                   │                   │   ├─ OrderInfoService.page() 分页查询    │
│    │                   │                   │   └─ 遍历: OrderItemsService.listByOrderId│
│    │                   │                   │        (1+N → 需要优化)                  │
│    │◀──────────────────│───────────────────│                                        │
│    │ 200 + Page<OrderDTO>                │                                        │
│                                                                                     │
└─────────────────────────────────────────────────────────────────────────────────────┘
```

### 6.2 微服务调用链时序

```
用户                  Gateway              Order-Service        Product-Service     Cart-Service
 │                     │                      │                     │                  │
 │ 下单请求             │                      │                     │                  │
 │────────────────────▶│                      │                     │                  │
 │                     │ ① JWT鉴权             │                     │                  │
 │                     │ ② Token续期           │                     │                  │
 │                     │ ③ 路由转发             │                     │                  │
 │                     │──────────────────────▶│                     │                  │
 │                     │                      │ ④ 生成订单编号       │                  │
 │                     │                      │ ⑤ 保存订单数据       │                  │
 │                     │                      │                     │                  │
 │                     │                      │ ⑥ 扣减库存(Feign)    │                  │
 │                     │                      │────────────────────▶│                  │
 │                     │                      │                     │ ⑦ 校验库存       │
 │                     │                      │                     │ ⑧ 扣减库存       │
 │                     │                      │◀────────────────────│                  │
 │                     │                      │                     │                  │
 │                     │                      │ ⑨ 清空购物车(Feign) │                  │
 │                     │                      │───────────────────────────────────────▶│
 │                     │                      │                     │                  │
 │                     │                      │◀───────────────────────────────────────│
 │                     │◀─────────────────────│                     │                  │
 │◀────────────────────│                      │                     │                  │
 │                     │                      │                     │                  │
 │ 查询订单             │                      │                     │                  │
 │────────────────────▶│──────────────────────▶│                     │                  │
 │                     │                      │ ⑩ 分页查询订单      │                  │
 │                     │                      │ ⑪ 查询订单明细      │                  │
 │◀────────────────────│──────────────────────│                     │                  │
```

### 6.3 数据流中涉及的组件价值

| 组件 | 在链路中的角色 | 核心价值 |
|------|--------------|---------|
| **Gateway** | 请求入口、路由分发、JWT鉴权 | 统一入口、安全防护、Token 续期 |
| **Nacos** | 服务注册与发现 | 服务实例动态管理，Feign 通过 Nacos 找到目标服务 |
| **OpenFeign** | 订单服务→商品服务、订单服务→购物车服务 | 声明式远程调用，解耦微服务间通信 |
| **HeaderInterceptor** | Feign 请求头透传 | 认证信息跨服务传递，保持调用链完整性 |
| **Sentinel** | 熔断降级 | 商品服务不可用时，返回兜底数据，避免雪崩 |
| **MongoDB** | 购物车数据存储 | 灵活文档模型，适合购物车这种非结构化数据 |
| **MySQL** | 订单数据存储 | 事务支持，保证订单数据强一致性 |
| **MyBatis-Plus** | ORM 框架 | 简化 CRUD 开发，Lambda 查询链式 API |

---

## 7. 面试题精选

### 7.1 购物车相关面试题

**Q1: 为什么购物车服务选择 MongoDB 而非 MySQL？**

> **答**: 购物车数据具有以下特点，适合 MongoDB 文档型数据库：
> 1. **数据结构灵活**: 购物车商品可能会有动态属性（如促销信息、赠品），MongoDB 无 Schema 约束，易于扩展
> 2. **读写频繁**: 购物车操作高频（添加/修改/删除），MongoDB 内存映射引擎提供高吞吐
> 3. **数据关联简单**: 购物车主要是单表操作，无需复杂 JOIN
> 4. **天然 JSON**: 前后端交互常用 JSON，MongoDB 的 BSON 格式天然契合
> 5. **水平扩展**: MongoDB 原生支持分片集群，适合海量购物车数据

**Q2: 购物车 ID 为什么用 `userId + "-" + skuId` 作为组合主键？**

> **答**: 这是**去重+幂等**的设计策略：
> 1. **天然去重**: 同一个用户添加同一个商品，ID 相同，`mongoTemplate.save()` 会覆盖而非新增
> 2. **快速查询**: 按用户查询购物车直接 `find({user_id: userId})`，无需额外字段索引
> 3. **唯一约束**: MongoDB 的 `_id` 自带唯一索引，保证同一用户不会重复添加同一商品
> 4. **业务语义**: ID 本身包含用户和商品信息，便于排查问题

**Q3: 购物车数量更新的下限保护为什么设为 1 而非 0？**

> **答**: 
> 1. **业务语义**: 购物车中数量为 0 的商品没有意义，应该直接删除而非保留
> 2. **用户体验**: 用户在购物车中将数量减到 0，通常意味着想删除该商品
> 3. **数据简洁**: 避免存储大量数量为 0 的无效数据
> 4. **实现策略**: 可以用软删除（标记为 0 但保留记录）或硬删除（直接删除文档），当前采用更新到 0 的方式

**Q4: 如何实现购物车价格实时更新？**

> **答**: 当前项目中购物车在添加时保存了当时的 `price`，但更优的方案是：
> 1. **查询时实时获取**: 每次查询购物车列表时，远程调用商品服务获取最新价格
> 2. **缓存价格**: 使用 Redis 缓存商品价格，设置较短过期时间（如 1 分钟）
> 3. **下单时再校验**: 在提交订单时再次校验价格，避免价格不一致

**Q5: 未登录用户和已登录用户的购物车如何设计？**

> **答**: 本项目采用 MongoDB 统一存储，但更完整的方案是：
> - **未登录用户**: 使用 Cookie 中的临时 key（UUID）作为购物车标识，数据存 Redis（临时，30 天过期）
> - **已登录用户**: 使用 userId 作为购物车标识，数据存 MongoDB（永久持久化）
> - **登录合并**: 用户登录后，将临时购物车数据合并到用户购物车中（相同商品数量累加，不同商品直接添加），然后删除临时购物车

**Q6: 如何防止购物车超卖？**

> **答**: 购物车本身不涉及超卖问题（超卖发生在下单扣库存时）。但购物车可以做的预防措施：
> 1. **添加时校验**: 添加购物车时校验商品是否还有库存（无库存商品不能加入购物车）
> 2. **库存不足提示**: 购物车列表查询时，实时检查库存，标记库存不足的商品
> 3. **数量限制**: 限制单个商品加入购物车的最大数量（如 99 件）

**Q7: 购物车分页查询如何实现条件筛选？**

> **答**: 使用 MongoDB 的 `Criteria` 动态构建查询条件：
> ```java
> Criteria criteria = new Criteria();
> if (userId != null) criteria.and("user_id").is(userId);
> if (skuName != null) criteria.and("sku_name").regex(skuName);  // 模糊匹配
> if (minPrice != null) criteria.and("price").gt(minPrice);       // 价格区间
> ```
> 先 `count` 再 `skip + limit` 实现分页，按 `createTime` 降序排列。

**Q8: MongoDB 的 save 和 insert 有什么区别？**

> **答**: 
> - `save()`: 如果文档 ID 已存在则更新，不存在则插入（upsert 语义）
> - `insert()`: 如果文档 ID 已存在则抛出 `DuplicateKeyException`
> 购物车使用 `save()` 实现"有则更新数量，无则新增"的业务逻辑。

**Q9: 批量添加购物车时，先删除再插入的设计有什么问题？**

> **答**: 当前实现为：
> ```java
> mongoTemplate.remove(query, Cart.class);  // 先删除
> mongoTemplate.insertAll(cartList);        // 再插入
> ```
> 问题：**非原子操作**。如果删除成功但插入失败，会导致数据丢失。应使用 `save()` 逐个覆盖，或在事务中执行（MongoDB 4.0+ 支持事务）。

**Q10: 购物车数据量大了怎么办？**

> **答**: 
> 1. **MongoDB 分片**: 按 `user_id` 进行分片，分散数据到多个节点
> 2. **TTL 索引**: 对 `create_time` 设置 TTL 索引，自动清理超过 N 天的购物车记录
> 3. **冷热分离**: 近期活跃的购物车存在 MongoDB，历史数据归档到 HBase 或 ES
> 4. **Redis 缓存**: 热点用户的购物车缓存到 Redis，减少 MongoDB 压力

### 7.2 订单相关面试题

**Q1: 订单创建涉及多个微服务，如何保证数据一致性？**

> **答**: 当前实现存在**分布式事务问题**（缺少 `@Transactional` 注解）。生产环境推荐方案：
> 1. **Seata AT 模式**: 使用 `@GlobalTransactional` 注解，框架自动实现两阶段提交
> 2. **TCC 模式**: Try-Confirm-Cancel，每个服务实现预定资源、确认、回滚三个接口
> 3. **本地消息表**: 订单服务保存订单的同时插入消息表，异步确保库存扣减和购物车清理
> 4. **最大努力通知**: 定期重试失败的远程调用，配合幂等设计保证最终一致性

**Q2: 为什么使用雪花算法生成订单 ID 而不是数据库自增 ID？**

> **答**: 
> 1. **分布式唯一**: 雪花算法在分布式环境下生成的 ID 全局唯一，不依赖数据库
> 2. **趋势递增**: 生成的 ID 是趋势递增的，利于 MySQL InnoDB 聚簇索引的性能
> 3. **高可用**: 不依赖数据库生成 ID，避免数据库单点故障影响全局
> 4. **信息含量**: 64 位 Long 型包含时间戳、机器 ID、序列号，可以反解出订单生成时间
> 5. **高性能**: 单机每秒可生成 26 万+ ID，毫秒级响应

**Q3: 订单金额计算为什么要在服务端进行而不是信任客户端？**

> **答**: 
> 1. **安全**: 客户端数据不可信，用户可能篡改价格
> 2. **一致性**: 价格可能变动（促销、调价），服务端需使用最新价格
> 3. **计算规则**: 满减、优惠券、运费等计算逻辑在服务端统一执行
> 4. **审计日志**: 服务端记录完整的金额计算过程，便于对账和审计

**Q4: 库存扣减的并发安全问题如何解决？**

> **答**: 当前实现使用 `select → 判断 → update` 存在并发问题。优化方案：
> 1. **乐观锁 SQL**: 
>    ```sql
>    UPDATE sku_info SET num = num - #{quantity} 
>    WHERE id = #{skuId} AND num >= #{quantity}
>    ```
>    检查受影响行数，为 0 表示库存不足
> 2. **Redis Lua 脚本**: 利用 Redis 单线程模型，Lua 脚本保证原子性
> 3. **分布式锁**: 扣减前获取 Redis 分布式锁，扣减后释放
> 4. **消息队列**: 串行化库存扣减请求，避免并发

**Q5: 订单状态应该如何管理？**

> **答**: 推荐使用**状态机模式**进行订单状态管理：
> 1. 定义 `OrderStatusEnum` 枚举，包含所有状态和流转规则
> 2. 每个状态定义可转换的目标状态列表 `getNextStatuses()`
> 3. 所有状态变更通过 `OrderStateMachine.transition()` 统一处理
> 4. 转换时校验合法性，记录操作历史，触发后置事件
> 5. 避免在业务代码中直接 `order.setStatus()` 修改状态

**Q6: 如何实现订单超时自动取消？**

> **答**: 推荐方案（当前项目未实现，但设计文档中有方案）：
> 1. **RabbitMQ 延迟消息**: 创建订单时发送 30 分钟延迟消息，消费时检查订单状态，如果仍为"待付款"则自动取消
> 2. **定时任务扫描**: 使用 `@Scheduled` 定时扫描超时未支付订单（每分钟一次）
> 3. **Redis 过期监听**: 订单创建时写入 Redis 并设置过期时间，监听过期事件触发取消

**Q7: 分页查询订单时，为什么会出现 1+N 问题？如何优化？**

> **答**: 当前实现中：
> ```java
> orderList.stream().map(order -> {
>     List<OrderItemsDTO> items = orderItemsService.listByOrderId(order.getOrderId());  // N次查询
>     return order;
> })
> ```
> 查询 N 个订单时，需要执行 N 次订单明细查询。优化方案：
> 1. **批量查询**: 先收集所有订单 ID，一次 `IN` 查询所有明细，再在内存中分组
> 2. **MyBatis-Plus 关联查询**: 使用 `@One` 或 `@Many` 注解实现懒加载
> 3. **数据冗余**: 在订单主表中冗余商品快照信息，避免关联查询

**Q8: 订单创建接口的幂等性如何保证？**

> **答**: 
> 1. **Token 机制**: 下单前先获取幂等 Token，下单时携带 Token，服务端校验并消费
> 2. **唯一索引**: `order_sn` 字段设置唯一索引，重复创建会报 DuplicateKeyException
> 3. **分布式锁**: 同一用户同一时间只能创建一个订单
> 4. **状态机幂等**: 已取消的订单再次取消操作不产生副作用

**Q9: 如何设计一个订单号生成策略？**

> **答**: 推荐组合方案：`时间戳 + 用户ID后4位 + 随机数`
> ```
> 格式: 20260617153025 + 0001 + 5238
>       └─14位时间戳─┘ └4位用户┘ └4位随机┘
> ```
> 优点: 可读性强、区分度高、冲突概率低（同一用户同一秒 1/10000）
> 生产环境推荐使用**美团 Leaf 号段模式**或**雪花算法**。

**Q10: 订单拆分（按店铺）如何实现？**

> **答**: 多店铺电商系统中，一个订单可能包含多个店铺的商品：
> 1. 创建订单时，根据商品 SKU 查询所属店铺
> 2. 按店铺 ID 分组，一个店铺一个子订单
> 3. 子订单共享父订单的部分信息（地址、支付方式）
> 4. 每个子订单独立计算金额、独立发货
> 5. 子订单通过 `parent_order_id` 建立父子关系

---

## 8. 深入原理剖析

### 8.1 雪花算法 (Snowflake) 原理

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                     雪花算法 64位 ID 结构 (本项目使用 IdWorker)                │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│   1bit     41bit 时间戳          10bit 工作机器ID       12bit 序列号          │
│  ┌─────┐┌──────────────────────┐┌──────────────────┐┌────────────────────┐│
│  │  0  ││  毫秒级时间戳差值     ││  工作机器 ID      ││  同一毫秒内序列号   ││
│  └─────┘└──────────────────────┘└──────────────────┘└────────────────────┘│
│    │            │                       │                    │              │
│    │            │                       │                    ▼              │
│    │            │                       │           0~4095 自增            │
│    │            │                       │            (同一毫秒内)           │
│    │            │                       ▼                                    │
│    │            │              分布式部署时区分不同机器                         │
│    │            ▼                                                           │
│    │   从固定起始时间计数，可用约 69 年                                       │
│    │                                                                         │
│    ▼                                                                         │
│  固定为0，表示正数，避免负数的坑                                              │
│                                                                             │
│  MyBatis-Plus IdWorker 实现要点:                                            │
│  - 默认使用数据中心ID=1, 机器ID=1                                           │
│  - 支持自定义 workId 和 dataCenterId                                        │
│  - 提供 getId() 返回 Long, getIdStr() 返回 String                           │
│  - 时钟回拨处理: 等待直到时间追上                                            │
│                                                                             │
│  优点: 全局唯一、趋势递增、高性能、不依赖数据库                                │
│  缺点: 依赖系统时钟，时钟回拨可能导致 ID 重复                                │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

**项目中应用**:
```java
// MyBatis-Plus 内置 IdWorker
String orderId = IdWorker.getIdStr();
// 生成长度为 19 位的数字字符串，如 "1884567890123456789"
```

### 8.2 OpenFeign 远程调用原理

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                   OpenFeign 远程调用完整流程                                  │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  订单服务 (调用方)                       商品服务 (被调用方)                   │
│                                                                             │
│  ┌──────────────────────────┐          ┌──────────────────────────┐         │
│  │ @FeignClient(name=       │          │ @RestController           │         │
│  │   "mall-product-service")│          │ @RequestMapping("/skuInfo")│        │
│  │                          │          │                          │         │
│  │ 接口: deductStock(Map)   │          │ @PostMapping("/deductStock")│       │
│  └────────────┬─────────────┘          │ public Result deductStock │         │
│               │                        └────────────┬─────────────┘         │
│               │                                    │                         │
│  ┌────────────▼─────────────┐                       │                         │
│  │ 1. JDK 动态代理          │                        │                         │
│  │   Feign 为接口生成代理类  │                        │                         │
│  └────────────┬─────────────┘                        │                         │
│               │                                      │                         │
│  ┌────────────▼─────────────┐                        │                         │
│  │ 2. 构建请求              │                        │                         │
│  │   MethodMetadata → URL   │                        │                         │
│  │   POST /skuInfo/deduct   │                        │                         │
│  │   Body: JSON 序列化      │                        │                         │
│  └────────────┬─────────────┘                        │                         │
│               │                                      │                         │
│  ┌────────────▼─────────────┐                        │                         │
│  │ 3. HeaderInterceptor     │                        │                         │
│  │   从当前请求上下文提取    │                        │                         │
│  │   白名单Header → 透传    │                        │                         │
│  │   Authorization / X-User │                        │                         │
│  └────────────┬─────────────┘                        │                         │
│               │                                      │                         │
│  ┌────────────▼─────────────┐                        │                         │
│  │ 4. Nacos 服务发现        │                        │                         │
│  │   mall-product-service   │                        │                         │
│  │   → 负载均衡选取实例     │                        │                         │
│  │   → http://10.0.1.5:9001 │                        │                         │
│  └────────────┬─────────────┘                        │                         │
│               │                                      │                         │
│  ┌────────────▼─────────────┐    HTTP 请求           │                         │
│  │ 5. Sentinel 保护         │───────────────────────▶│                         │
│  │   熔断/降级/限流检查     │                        │                         │
│  └────────────┬─────────────┘                        │                         │
│               │                                      │                         │
│               │◀────────────────────────────────────│                         │
│               │   HTTP 响应 (JSON)                   │                         │
│               │                                      │                         │
│  ┌────────────▼─────────────┐                        │                         │
│  │ 6. 响应解码              │                        │                         │
│  │   JSON → Result 对象     │                        │                         │
│  └──────────────────────────┘                        │                         │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 8.3 Gateway 过滤器链原理

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                  Spring Cloud Gateway 过滤器链执行流程                        │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  请求进入                                                                     │
│    │                                                                         │
│    ▼                                                                         │
│  ┌──────────────────────────────────────────────────────────────────────┐   │
│  │                   Pre Filters (请求到达目标服务之前)                     │   │
│  ├──────────────────────────────────────────────────────────────────────┤   │
│  │                                                                      │   │
│  │  ① RtGlobalFilter (Order=0)                                          │   │
│  │    └─ 记录请求开始时间 + 日志                                          │   │
│  │                                                                      │   │
│  │  ② AuthGatewayFilterFactory (default-filters)                        │   │
│  │    ├─ 白名单匹配 → 放行 + 注入网关密钥                                  │   │
│  │    ├─ Token 为空 → 返回 401                                           │   │
│  │    ├─ Token 过期 → 返回 4001                                          │   │
│  │    ├─ Token 有效 → 解析 Claims → 注入 X-User-Id                      │   │
│  │    └─ 生成新 Token → 放入响应头 (续期)                                 │   │
│  │                                                                      │   │
│  │  ③ 路由过滤器 (StripPrefix=1)                                        │   │
│  │    └─ 去掉 /api 前缀 → 转发到微服务                                    │   │
│  │                                                                      │   │
│  └──────────────────────────────────────────────────────────────────────┘   │
│                                    │                                         │
│                                    ▼                                         │
│                         ┌──────────────────────┐                            │
│                         │   目标微服务处理请求    │                            │
│                         │   (购物车/订单/商品)   │                            │
│                         └──────────────────────┘                            │
│                                    │                                         │
│                                    ▼                                         │
│  ┌──────────────────────────────────────────────────────────────────────┐   │
│  │                   Post Filters (目标服务响应之后)                       │   │
│  ├──────────────────────────────────────────────────────────────────────┤   │
│  │                                                                      │   │
│  │  ④ RtGlobalFilter (doFinally)                                       │   │
│  │    └─ 计算耗时 + 记录结束日志                                          │   │
│  │                                                                      │   │
│  └──────────────────────────────────────────────────────────────────────┘   │
│                                    │                                         │
│                                    ▼                                         │
│                              响应返回客户端                                    │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 8.4 Nacos 服务发现与配置管理原理

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                    Nacos 服务注册与配置管理流程                                │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  服务注册:                                                                   │
│  ┌──────────┐      ┌──────────┐      ┌──────────┐                          │
│  │ 订单服务  │─────▶│  Nacos   │◀─────│ 购物车服务│                          │
│  │ 启动时    │      │ Server   │      │ 启动时    │                          │
│  │ 注册自己  │      │ 192.168. │      │ 注册自己  │                          │
│  └──────────┘      │ 150.101  │      └──────────┘                          │
│                    │ :8848    │                                            │
│  ┌──────────┐      └────┬─────┘      ┌──────────┐                          │
│  │ 商品服务  │─────▶─────┼───────────│ 用户服务  │                          │
│  └──────────┘           │            └──────────┘                          │
│                         │                                                   │
│  服务发现:                                                                   │
│  ┌──────────┐           │             ┌──────────┐                          │
│  │ 订单服务  │◀──────────┼────────────│  Nacos   │                          │
│  │ 需要调用  │           │            │ 返回实例  │                          │
│  │ 商品服务  │           │            │ 列表     │                          │
│  └──────────┘           │            └──────────┘                          │
│       │                 │                                                   │
│       │  Ribbon 负载均衡 │                                                   │
│       ▼                 │                                                   │
│  ┌──────────┐           │                                                   │
│  │ 商品服务  │◀──── HTTP │                                                   │
│  │ 实例1     │           │                                                   │
│  └──────────┘           │                                                   │
│                                                                             │
│  配置中心:                                                                   │
│  ┌──────────┐      ┌──────────┐      ┌──────────┐                          │
│  │ 订单服务  │─────▶│  Nacos   │      │ Data ID:  │                         │
│  │ 启动时从  │      │  Config  │      │ mysql.yml  │                         │
│  │ Nacos拉取 │      │  Server  │      │ Group:     │                         │
│  │ 配置     │◀─────│          │      │ ORDER_GROUP│                         │
│  └──────────┘      └──────────┘      └──────────┘                          │
│                                                                             │
│  配置热更新: 配置变更 → Nacos 推送 → 监听器刷新 Bean                          │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 8.5 Sentinel 熔断降级原理

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                      Sentinel 熔断降级流程                                   │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  正常调用:                                                                   │
│  订单服务 ──── Feign ────▶ 商品服务 ──── 正常响应 ────▶ 订单服务              │
│                                                                             │
│  熔断触发:                                                                   │
│  订单服务 ──── Feign ────▶ 商品服务 ──── 超时/异常 ──▶ Sentinel 统计         │
│                                                                             │
│  熔断开启:                                                                   │
│  订单服务 ──── Sentinel ──▶ 直接返回降级数据 (不调用商品服务)                  │
│                        ProductFallbackFactory:                              │
│                        "商品服务暂不可用，请稍后重试"                           │
│                                                                             │
│  半开恢复:                                                                   │
│  Sentinel 定时允许少量请求通过 → 商品服务恢复 → 关闭熔断                      │
│                                                                             │
│  FallbackFactory vs Fallback:                                               │
│  - Fallback: 无法获取异常原因                                               │
│  - FallbackFactory: 可获取 Throwable，支持分级降级策略                       │
│                                                                             │
│  规则持久化: Sentinel 规则 → Nacos 配置中心 → 热加载                         │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## 9. 编程思维链

### 9.1 从抽象业务到具体编码 — 购物车添加

```
抽象业务: "用户把商品放进购物车"
    │
    ▼
需求分析: 
  ├─ 确定用户身份 (谁在加?)
  ├─ 确定商品信息 (加什么? 多少钱? 多少个?)
  ├─ 确定存储位置 (放哪里? 怎么存?)
  └─ 确定业务规则 (已有怎么办? 数量怎么算?)
    │
    ▼
数据模型设计:
  ├─ 购物车实体: Cart {id, userId, skuId, skuName, price, quantity, ...}
  ├─ 主键策略: userId + "-" + skuId (组合唯一)
  ├─ 存储选型: MongoDB (灵活文档, 高并发读写)
  └─ 字段映射: @Field("user_id") 保持下划线命名风格
    │
    ▼
接口设计:
  ├─ 请求: POST /api/cart/add
  ├─ 参数: CartCreateDTO {userId, skuId, skuName, price, quantity}
  └─ 响应: Result (统一包装)
    │
    ▼
控制器层 (CartController):
  ├─ @RestController — 声明 REST 控制器
  ├─ @RequestMapping("/cart") — 基础路径
  ├─ @PostMapping("/add") — POST 方法
  ├─ @RequestBody CartCreateDTO — 自动反序列化
  └─ 调用 service.addToCart() — 业务下沉
    │
    ▼
服务层 (CartServiceImpl):
  ├─ 1. DTO → Entity 转换 (属性拷贝)
  ├─ 2. 生成组合主键 (userId + "-" + skuId)
  ├─ 3. 查询已有记录 (mongoTemplate.findById)
  │     ├─ 存在 → 数量累加 (oldQty + newQty)
  │     └─ 不存在 → 设置默认数量 (1)
  ├─ 4. 空值保护 (quantity == null ? 1 : ...)
  └─ 5. 持久化 (mongoTemplate.save)
    │
    ▼
数据层 (MongoDB):
  ├─ cart 集合
  ├─ _id: "116-1" (组合主键)
  ├─ user_id: "116", sku_id: "1", quantity: 2
  └─ create_time: ISODate(...)
    │
    ▼
测试验证:
  ├─ 新商品: 添加 → 查询 → 确认存在
  ├─ 重复添加: 数量累加 → 确认正确
  ├─ 批量添加: 多条记录 → 确认全部写入
  └─ 删除: 删除后查询 → 确认不存在
```

### 9.2 从抽象业务到具体编码 — 订单创建

```
抽象业务: "用户提交订单并完成购买"
    │
    ▼
需求分析:
  ├─ 订单数据: 谁买的? 多少钱? 什么状态?
  ├─ 商品数据: 买了什么? 多少钱? 多少个?
  ├─ 库存扣减: 库存够不够? 怎么扣?
  ├─ 购物车清理: 买完要不要清空购物车?
  └─ 数据一致性: 失败怎么办? 回滚谁?
    │
    ▼
数据模型设计:
  ├─ 订单主表: OrderInfo {orderId, userId, totalAmount, status, ...}
  ├─ 订单明细表: OrderItems {id, orderId, skuId, price, quantity, amount}
  ├─ 主键策略: 雪花算法 (分布式唯一ID)
  ├─ 存储选型: MySQL + MyBatis-Plus (事务支持)
  └─ 表关联: order_info.order_id = order_items.order_id (1:N)
    │
    ▼
接口设计:
  ├─ 请求: POST /api/order/create
  ├─ 参数: OrderCreateDTO {userId, orderItemsList, cartIds, ...}
  └─ 响应: Result (统一包装)
    │
    ▼
控制器层 (OrderController):
  ├─ @RestController
  ├─ @RequestMapping("/order")
  ├─ @PostMapping("/create")
  └─ 调用 service.create() — 业务编排
    │
    ▼
服务层 (OrderServiceImpl) — 6步编排法:
  │
  ├─ Step 1: 分离数据
  │   ├─ OrderInfo (主表数据)
  │   ├─ List<OrderItems> (明细数据)
  │   └─ List<String> cartIds (购物车ID)
  │   思维: 前端传来的是"大对象", 需要按职责拆解
  │
  ├─ Step 2: 生成订单编号
  │   ├─ IdWorker.getIdStr() — 雪花算法
  │   └─ 订单主表和明细表共享同一 orderId
  │   思维: 分布式环境不能用自增ID, 需要全局唯一
  │
  ├─ Step 3: 计算金额
  │   ├─ 遍历明细: amount = quantity × price
  │   └─ 汇总: totalAmount = Σ amount
  │   思维: 金额计算必须在服务端, 不能信任客户端
  │
  ├─ Step 4: 保存订单数据
  │   ├─ saveBatch(明细) — 批量插入
  │   └─ save(主表) — 单条插入
  │   思维: 先明细后主表, 避免外键约束冲突
  │
  ├─ Step 5: 远程扣减库存 (Feign)
  │   ├─ 构建 Map<skuId, quantity>
  │   ├─ skuInfoFeignClient.deductStock()
  │   └─ 失败 → BusinessException → 回滚
  │   思维: 远程调用可能失败, 需要异常处理
  │
  └─ Step 6: 远程清空购物车 (Feign)
      ├─ cartFeignClient.removeCart(cartIds)
      └─ 失败 → BusinessException → 回滚
      思维: 下单后清理购物车是"打扫战场"
    │
    ▼
远程调用层 (Feign Clients):
  ├─ SkuInfoFeignClient → 商品服务扣库存
  ├─ CartFeignClient → 购物车服务清理
  └─ HeaderInterceptor → 请求头透传 (认证信息)
    │
    ▼
数据层 (MySQL):
  ├─ order_info 表: 插入订单主记录
  ├─ order_items 表: 批量插入明细
  └─ sku_info 表: 扣减库存 (商品服务)
    │
    ▼
测试验证:
  ├─ 正常下单: 订单入库 → 库存扣减 → 购物车清空
  ├─ 库存不足: 抛出异常 → 订单回滚
  ├─ 金额计算: 100×1 + 200×2 = 500
  └─ 空购物车: 正确处理空列表
```

### 9.3 架构设计决策思维导图

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                     架构设计决策树                                           │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  Q: 购物车数据存在哪里？                                                     │
│  ├─ 选项A: MySQL (关系型, 事务强)                                            │
│  ├─ 选项B: MongoDB (文档型, 灵活, 高并发) ✓                                  │
│  └─ 选项C: Redis (缓存型, 高性能, 易丢失)                                    │
│    理由: 购物车数据结构灵活 + 读写频繁 + 不需要复杂JOIN                        │
│                                                                             │
│  Q: 订单数据存在哪里？                                                       │
│  ├─ 选项A: MySQL (关系型, 事务强) ✓                                          │
│  ├─ 选项B: MongoDB (文档型, 灵活)                                            │
│  └─ 选项C: PostgreSQL (混合型)                                               │
│    理由: 订单要求强一致性 + 复杂查询 + 事务支持                                │
│                                                                             │
│  Q: 订单ID怎么生成？                                                         │
│  ├─ 选项A: 数据库自增ID (简单, 但分布式不唯一)                                │
│  ├─ 选项B: UUID (唯一, 但无序, 索引性能差)                                    │
│  ├─ 选项C: 雪花算法 (唯一, 趋势递增, 高性能) ✓                                │
│  └─ 选项D: Redis INCR (唯一, 递增, 依赖Redis)                                │
│    理由: 分布式唯一 + 趋势递增利于MySQL索引 + 高性能                           │
│                                                                             │
│  Q: 微服务间怎么通信？                                                       │
│  ├─ 选项A: RestTemplate (手动拼接URL, 繁琐)                                  │
│  ├─ 选项B: OpenFeign (声明式, 负载均衡, 集成Sentinel) ✓                      │
│  ├─ 选项C: Dubbo (RPC, 高性能, 但协议不同)                                   │
│  └─ 选项D: 消息队列 (异步, 解耦, 但复杂度高)                                 │
│    理由: 声明式调用 + 集成Nacos/Sentinel + 适合同步场景                        │
│                                                                             │
│  Q: 怎么保证跨服务数据一致性？                                               │
│  ├─ 选项A: Seata AT (强一致, 但性能损失)                                     │
│  ├─ 选项B: TCC (性能好, 但开发复杂)                                          │
│  ├─ 选项C: 本地消息表 (最终一致, 可靠)                                       │
│  └─ 选项D: 当前无事务 (简单, 但有风险) ✓ (待优化)                            │
│    理由: 当前项目为教学演示, 未实现分布式事务; 生产环境推荐Seata               │
│                                                                             │
│  Q: 认证鉴权在哪里做？                                                       │
│  ├─ 选项A: 每个微服务单独做 (重复代码)                                       │
│  ├─ 选项B: Gateway统一做JWT校验 ✓                                            │
│  └─ 选项C: 独立认证中心 (更安全, 但架构复杂)                                  │
│    理由: 统一入口鉴权 + 减少重复代码 + 方便维护                               │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## 10. 附录

### 10.1 API 接口清单

| 模块 | 方法 | 路径 | 说明 | 认证 |
|------|------|------|------|------|
| 购物车 | POST | `/api/cart/add` | 添加购物车 | 需要 |
| 购物车 | POST | `/api/cart/addBatch` | 批量添加 | 需要 |
| 购物车 | PUT | `/api/cart/updateQuantity` | 更新数量 | 需要 |
| 购物车 | GET | `/api/cart/page` | 分页查询 | 需要 |
| 购物车 | GET | `/api/cart/list/{userId}` | 用户购物车列表 | 需要 |
| 购物车 | DELETE | `/api/cart/delete/{id}` | 删除购物车 | 需要 |
| 购物车 | DELETE | `/api/cart/deleteBatch` | 批量删除 | 需要 |
| 订单 | POST | `/api/order/create` | 创建订单 | 需要 |
| 订单 | GET | `/api/order/page` | 分页查询订单 | 需要 |
| 商品 | POST | `/api/skuInfo/deductStock` | 扣减库存 | Feign 内部 |

### 10.2 数据库表设计

```sql
-- 订单主表 (MySQL)
CREATE TABLE `order_info` (
  `order_id` VARCHAR(64) NOT NULL COMMENT '订单编号(雪花算法)',
  `user_id` BIGINT NOT NULL COMMENT '用户帐号',
  `total_amount` DECIMAL(12,2) DEFAULT '0.00' COMMENT '订单总金额',
  `pay_type` TINYINT DEFAULT NULL COMMENT '支付方式:0未支付1支付宝2微信3银行卡',
  `status` TINYINT DEFAULT '0' COMMENT '订单状态:0待付款1待发货2已发货3已完成4已关闭5无效',
  `order_type` TINYINT DEFAULT '0' COMMENT '订单类型:0正常1秒杀',
  `address_id` BIGINT DEFAULT NULL COMMENT '收货人地址编号',
  `transaction_id` VARCHAR(64) DEFAULT NULL COMMENT '交易流水号',
  `confirm_status` TINYINT DEFAULT '0' COMMENT '确认收货:0未确认1已确认',
  `payment_time` DATETIME DEFAULT NULL COMMENT '支付时间',
  `delivery_time` DATETIME DEFAULT NULL COMMENT '发货时间',
  `receive_time` DATETIME DEFAULT NULL COMMENT '收货时间',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  PRIMARY KEY (`order_id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_status` (`status`),
  KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单表';

-- 订单明细表 (MySQL)
CREATE TABLE `order_items` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_id` VARCHAR(64) NOT NULL COMMENT '订单id',
  `price` DECIMAL(12,2) DEFAULT NULL COMMENT '销售价格',
  `quantity` INT DEFAULT NULL COMMENT '购买数量',
  `sku_id` BIGINT DEFAULT NULL COMMENT '商品SKU_ID',
  `sku_name` VARCHAR(200) DEFAULT NULL COMMENT '商品名称',
  `image` VARCHAR(500) DEFAULT NULL COMMENT '图片地址',
  `amount` DECIMAL(12,2) DEFAULT NULL COMMENT '金额合计',
  PRIMARY KEY (`id`),
  KEY `idx_order_id` (`order_id`),
  CONSTRAINT `fk_order_id` FOREIGN KEY (`order_id`) REFERENCES `order_info`(`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单中所包含的商品';

-- 商品库存表 (商品服务, MySQL)
CREATE TABLE `sku_info` (
  `id` BIGINT NOT NULL COMMENT '商品id',
  `spu_id` BIGINT DEFAULT NULL COMMENT 'SPUID',
  `price` DECIMAL(12,2) DEFAULT NULL COMMENT '价格',
  `sku_name` VARCHAR(200) DEFAULT NULL COMMENT 'sku名称',
  `num` INT DEFAULT '0' COMMENT '库存数量',
  `sku_default_img` VARCHAR(500) DEFAULT NULL COMMENT '默认图片',
  `status` TINYINT DEFAULT '0' COMMENT '商品状态:0正常1下架',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT DEFAULT '0' COMMENT '逻辑删除:0正常1删除',
  PRIMARY KEY (`id`),
  KEY `idx_spu_id` (`spu_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品表';
```

### 10.3 MongoDB 集合设计

```javascript
// cart 集合 (购物车)
db.cart.createIndex({ "user_id": 1 });           // 按用户ID查询
db.cart.createIndex({ "create_time": -1 });      // 按创建时间排序

// 文档结构
{
  "_id": "116-1",              // 组合主键: userId + "-" + skuId
  "user_id": "116",            // 用户ID
  "sku_id": "1",               // 商品SKU ID
  "sku_name": "华为Mate60 Pro", // 商品名称
  "price": 6999.00,            // 价格
  "image": "https://...",      // 图片
  "quantity": 2,               // 数量
  "create_time": ISODate("2026-07-25T10:30:00Z")  // 创建时间
}
```

### 10.4 错误码速查表

| 错误码 | 含义 | 触发场景 |
|--------|------|---------|
| 200 | 操作成功 | 正常响应 |
| 400 | 请求参数校验失败 | 参数缺失/格式错误 |
| 401 | 未登录，请先登录 | 请求头无 Token |
| 403 | 访问受限，权限不足 | 无权限访问接口 |
| 500 | 服务器内部异常 | 系统级异常 |
| 4001 | 登录令牌已过期 | Token 过期/无效 |
| 4002 | 非法Token | Token 被篡改 |
| 4003 | 账号不存在或已禁用 | 登录校验 |
| 4004 | 密码错误 | 登录校验 |
| 5001 | 商品库存不足 | 库存扣减时库存不够 |
| 5002 | 没有有效的商品扣减数据 | 扣减库存时 Map 为空 |

### 10.5 关键技术点总结

| 技术点 | 项目中的应用 | 关键要点 |
|--------|------------|---------|
| 雪花算法 | 订单编号生成 | 全局唯一、趋势递增、高性能 |
| MongoDB | 购物车数据存储 | 灵活文档模型、高并发读写 |
| MyBatis-Plus | 订单数据 ORM | Lambda 查询链、自动 CRUD |
| OpenFeign | 微服务间通信 | 声明式调用、负载均衡、Header 透传 |
| Gateway | API 网关 | 统一入口、JWT 鉴权、路由分发 |
| Nacos | 注册中心 + 配置中心 | 服务发现、配置管理、热更新 |
| Sentinel | 熔断降级 | 服务保护、Fallback 兜底 |
| Jackson/Fastjson2 | JSON 序列化 | DTO ↔ Entity 转换 |
| Knife4j | API 文档 | OpenAPI3 规范、接口调试 |
| Lombok | 简化代码 | @Data/@Getter/@Setter 减少样板代码 |

---

*本文档由 mall-micro-cloud 项目源码深度分析生成，覆盖购物车和订单服务的完整业务链路、代码实现和架构设计原理。*

*文档版本: v1.0 | 最后更新: 2026-07-25 | 作者: Yjson*