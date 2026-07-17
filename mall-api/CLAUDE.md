# mall-api OpenFeign 调用规范

> 适用范围：`mall-api` 模块及所有通过 Feign 调用远程服务的消费者模块
> 最后更新：2026-07-17

---

## 零、Feign 接口清单

### product 包（mall-product-service）
| Feign 接口 | contextId | 说明 |
|-----------|-----------|------|
| `ProductFeignClient` | `product-feign` | 商品分页查询、商品详情、类目查询 |
| `BrandFeignClient` | `brand-feign` | 品牌查询（全量/按类目） |
| `CategoryBrandFeignClient` | `category-brand-feign` | 类目品牌关联查询 |

### user 包（mall-user-service）
| Feign 接口 | contextId | 说明 |
|-----------|-----------|------|
| `LoginFeignClient` | `login-feign` | 用户登录 |
| `UserInfoFeignClient` | `user-info-feign` | 用户注册/信息修改 |
| `ShippingAddressFeignClient` | `shipping-address-feign` | 配送地址查询/保存 |

### 其他包
| Feign 接口 | contextId | 说明 |
|-----------|-----------|------|
| `CartFeignClient` | — | 购物车（待实现） |
| `OrderFeignClient` | — | 订单（待实现） |
| `OssFeignClient` | `oss-feign` | 文件上传 |

---

## 一、架构约定

### 1.1 调用链路
```
consumer-controller → consumer-service(IFeignService) → FeignClient(api模块) → provider-controller
         ↑                                                      │
         └─ Result<具体类型> 直接透传                             └─ 必须配置 fallbackFactory
```

### 1.2 关键规则
- **api 模块只定义 Feign 接口 + DTO**，不含业务逻辑
- **Feign 接口返回值必须是 `Result<T>` 或 `T`（裸类型）**，与服务端 Controller 返回值一致。服务器端有 `GlobalResponseAdvice` 统一包装 `Result`，Feign 拿到的就是被包装后的 `Result<T>`
- **消费者 Controller 返回值直接等于 Feign 调用返回值**，不要做二次包装
- **分页返回值禁止用 `IPage` 接口**，必须用 `com.baomidou.mybatisplus.extension.plugins.pagination.Page`（Jackson 无法反序列化接口）

---

## 二、Feign 接口注解规范

### 2.1 `@FeignClient` 注解

```java
@FeignClient(
    name = "mall-product-service",           // 必填：服务名（注册中心名称）
    contextId = "product-page-detail-feign", // 必填：同服务多客户端时唯一标识，避免 Bean 冲突
    configuration = HeaderInterceptor.class, // 需要透传头时必填
    fallbackFactory = XxxFallbackFactory.class  // 强烈推荐：Sentinel 熔断降级
)
```

### 2.2 请求方法注解 — 必须与 provider 完全一致

| 注解 | 用途 | 注意事项 |
|------|------|---------|
| `@GetMapping` | 查询 | |
| `@PostMapping` | 新增/复杂查询 | POST+RequestBody不受URL长度限制 |
| `@PutMapping` | 修改 | |
| `@DeleteMapping` | 删除 | |

### 2.3 参数注解

| 注解 | 适用场景 | 规则 |
|------|---------|------|
| `@PathVariable("xxx")` | URL 路径参数 | **必须**指定 value，不可省略 |
| `@RequestParam("xxx")` | 简单参数（1-3个） | **必须**指定 value |
| `@SpringQueryMap` | GET 请求多字段 DTO | 参数为 DTO 时必用，支持分页查询 |
| `@RequestBody` | POST/PUT 传输 JSON | DTO 不加 `@SpringQueryMap` |

### 2.4 返回值类型

```java
// ✅ 正确 — 和 provider Controller 返回类型一致
Result<Page<ProductDTO>> page(@SpringQueryMap ProductQueryDTO queryDTO);
Result<ProductDetailDTO> getBySpuId(@PathVariable("spuId") Long spuId);
Result<List<ShippingAddressDTO>> listByUserId(@PathVariable("userId") String userId);

// ❌ 错误 — IPage 是接口
Result<IPage<ProductDTO>> page(...);
```

---

## 三、Swagger/Knife4j 文档注解规范

### 3.1 Feign 接口上的文档注解
```java
@Operation(summary = "分页查询商品", description = "根据条件分页查询商品列表")
@GetMapping("/product/product/page")
Result<Page<ProductDTO>> page(@SpringQueryMap ProductQueryDTO queryDTO);

@Operation(
    summary = "获取商品详情",
    description = "根据SPU ID获取商品详情，包含属性和SKU列表",
    parameters = {
        @Parameter(name = "spuId", description = "SPU ID", example = "1")
    }
)
@GetMapping("/product/product/detail/{spuId}")
Result<ProductDetailDTO> getBySpuId(@PathVariable("spuId") Long spuId);
```

### 3.2 DTO 上的文档注解
```java
@Schema(description = "商品返回对象")
@Data
public class ProductDTO implements Serializable {
    @Schema(description = "商品ID")
    private Long id;

    @Schema(description = "商品名称")
    private String skuName;
}
```

### 3.3 Controller 上的文档注解（服务端）
```java
@Tag(name = "商品模块", description = "商品查询接口")  // 类级别
@RestController
@RequestMapping("/product/product")
public class ProductController {

    @Operation(summary = "分页查询商品")   // 方法级别
    @GetMapping("/page")
    public Result<IPage<ProductDTO>> page(ProductQueryDTO queryDTO) { ... }

    @Operation(summary = "获取商品详情",
        parameters = { @Parameter(name = "spuId", description = "SPU ID") })
    @GetMapping("/detail/{spuId}")
    public Result<ProductDetailDTO> getBySpuId(@PathVariable Long spuId) { ... }
}
```

---

## 四、Fallback 熔断降级规范

### 4.1 推荐使用 FallbackFactory（非 Fallback）
```java
@Slf4j
@Component
public class ShippingAddressFallbackFactory
        implements FallbackFactory<ShippingAddressFeignClient> {

    @Override
    public ShippingAddressFeignClient create(Throwable cause) {
        log.error("【熔断降级】服务调用失败: {}", cause.getMessage(), cause);
        return new ShippingAddressFeignClient() {
            @Override
            public Result<List<ShippingAddressDTO>> listByUserId(String userId) {
                log.warn("【降级】查询失败 userId={}，返回空列表", userId);
                List<ShippingAddressDTO> fallbackList = new ArrayList<>();
                return Result.success(fallbackList);  // 空列表兜底
            }
        };
    }
}
```

### 4.2 降级策略原则
- 查询类接口 → 返回空列表/空对象
- 写入类接口 → 返回失败 Result，由调用方处理
- 日志用 `【熔断降级】` + `【降级】` 前缀，便于告警检索

### 4.3 必要配置
```yaml
feign:
  sentinel:
    enabled: true    # 开启 Feign + Sentinel 整合
```

---

## 五、Header 透传规范

### 5.1 白名单配置
```yaml
# application.yml
header:
  alloweds:
    - Authorization
    - X-User-Id
    - X-Trace-Id
    - X-Gateway-Secret
    - X-Request-Source
```

### 5.2 使用方式
```java
@FeignClient(
    name = "mall-user-service",
    contextId = "shipping-address-feign",
    configuration = HeaderInterceptor.class  // 加上即可透传 Header
)
```

### 5.3 注意
- `HeaderInterceptor` 基于 `RequestContextHolder`，非 Web 请求（MQ/定时任务）不会透传
- 白名单为空时会自动加载默认值：`Authorization`、`X-User-Id`、`X-User-Role`、`X-Trace-Id`、`X-Gateway-Secret`

---

## 六、消费者端 Service 调用规范

```java
@Service
public class FeignServiceImpl implements IFeignService {

    @Autowired
    private ShippingAddressFeignClient shippingAddressFeignClient;

    @Override
    public List<ShippingAddressDTO> listAddressByUserId(String userId) {
        Result<List<ShippingAddressDTO>> result = shippingAddressFeignClient.listByUserId(userId);
        // Feign 返回值已经是 Result<T>，直接取 data
        if (result == null || result.getData() == null) {
            return Collections.emptyList();
        }
        return result.getData();
    }

    @Override
    public Result<Page<ProductDTO>> page(ProductQueryDTO queryDTO) {
        // 直接透传，Controller 需要 Result 包装
        return productFeignClient.page(queryDTO);
    }
}
```

### 规范要点
- 接口用 `IFeignService`，实现用 `FeignServiceImpl`
- 最终 Controller 怎么返回决定了 Service 是取 `result.getData()` 还是透传 `Result<T>`
- 需要空值防护：`result == null || result.getData() == null`

---

## 七、常见坑

| 问题 | 原因 | 解决 |
|------|------|------|
| `ClassNotFoundException: NacosDataSource` | 配了 Sentinel Nacos datasource 但没加依赖 | 加 `sentinel-datasource-nacos` 或删除 datasource 配置 |
| `Cannot construct instance of IPage` | Feign 返回值用了 `IPage` 接口 | 改用 `Page` 具体类 |
| Bean 冲突 `XXXFeignClient already defined` | 同一服务多 Feign 接口未设 contextId | 每个 `@FeignClient` 加唯一的 `contextId` |
| Feign 调用返回 null | 没有加 `feign.sentinel.enabled=true` | application.yml 加配置 |
