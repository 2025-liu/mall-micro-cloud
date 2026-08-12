# 第四章 云商城商品服务的设计与实现 面试题库

> 基于江西农业大学云商城实训项目 mall-product-service（商品服务）+ MyBatis-Plus 实战代码蒸馏而成
> 题库覆盖：SPU/SKU 商品模型、MyBatis-Plus 核心注解与插件（@TableName/@TableId/@TableField/@TableLogic、IdType、自动填充、逻辑删除）、BaseMapper/IService 通用 CRUD、Wrapper 条件构造器、分页、FastJSON2、Knife4j、Controller 参数绑定、统一返回 Result、ResponseBodyAdvice、全局异常、CORS、Thymeleaf 静态化、Docker 部署
> 共 **35 道选择题 + 8 道简答题 = 43 题**，每题附带答案、解析、思维链、真实源码印证

---

## 📊 难度分布（选择题）

| 难度 | 数量 | 占比 |
|---|---|---|
| ★ 基础 | 5 | 15% |
| ★★ 进阶 | 16 | 45% |
| ★★★ 深入 | 14 | 40% |
| **合计** | **35** | **100%** |

## 📌 项目源码位置速查

- 商品服务：`mall-micro-cloud/mall-services/mall-product-service/`
- API DTO：`mall-micro-cloud/mall-api/.../product/dto/`
- 公共模块：`mall-micro-cloud/mall-common/`（MyBatisPlusConfig、GlobalResponseAdvice、GlobalExceptionHandler、Result）

---

## 一、选择题

### 选择题 4.1（难度：★）— 知识点：SPU 与 SKU 概念

**场景**：云商城商品服务中设计了两张表 `spu_info`（SPU 信息表）和 `sku_info`（SKU 库存表），商品详情接口 `/product/product/detail/{spuId}` 会同时返回 SPU 名称和 SKU 列表。假设上架商品"苹果15"。

下列哪一项最符合 **SKU（库存保有单位 Stock Keeping Unit）** 的概念？

A. "苹果15"这种不区分颜色、容量，作为商品标准定义的抽象商品
B. "苹果15 黑色 128G"这种具体到规格、直接对应库存数量 `num` 的商品
C. 商品的品牌名称，如"苹果（Apple）"
D. 商品所属的一级分类，如"手机通讯"

> **【答案】** B
> **【解析】** SKU 是库存保有单位，是"苹果15 黑色 128G"这种最细粒度、直接对应库存记录的规格商品；A 描述的是 SPU（标准产品单元，Standard Product Unit），在 `spu_info` 中仅存 spuName 抽象商品名；C 是品牌，D 是分类。SKU 实体中的 `num` 字段即为该规格的库存数量。
> **【思维链】** 看到"SKU / 对应库存" → 联想"具体规格 + 库存 num" → A 是 SPU 抽象概念 → C/D 是品牌分类 → 故选 B。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/SkuInfo.java:36-49`（skuName、skuAttribute 规格描述、num 库存数量）
> **【举一反三】** 追问变体："为什么库存挂在 SKU 上而不是 SPU 上？"——因为库存必须精确到规格维度，同一 SPU 不同规格（颜色/容量）库存各自独立。

---

### 选择题 4.2（难度：★）— 知识点：实体联系（分类多对一）

**场景**：分类实体 `Category` 包含 `id`、`name`、`parentId` 三个字段，一级分类的 `parentId` 为 `null`，如"手机通讯（13）"下面挂着"手机（61）"、"平板电视（86）"等三级分类。

问：分类与上级分类（parent）之间是什么关系？

A. 一对多
B. 多对一
C. 多对多
D. 一对一

> **【答案】** B
> **【解析】** 多个子分类的 `parentId` 同时指向同一个父分类，站在子分类的角度看是"多对一"。站在父分类角度看则是"一对多（一个父分类有多个子分类）"。这是典型的自关联外键设计，配合 `parentId` 字段实现无限级分类。
> **【思维链】** 看到"parentId 指向上级" → 多个子记录引用同一父记录 → 子到父是"多对一" → 选 B。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/Category.java:44-45`（`@TableField("parent_id") private Integer parentId`）
> **【举一反三】** 追问变体："一级分类如何查询？"——`parentId` 为 null，用 `query.isNull(Category::getParentId)` 实现。

---

### 选择题 4.3（难度：★）— 知识点：@TableName 注解

**场景**：品牌实体类 `Brand` 顶部标注 `@TableName("brand")`，而实体类名是 `Brand`，与表名 `brand` 大小写不一致。

问：`@TableName("brand")` 注解的作用是什么？

A. 指定实体类映射的数据库表名
B. 指定主键生成策略
C. 指定逻辑删除字段
D. 指定字段的自动填充时机

> **【答案】** A
> **【解析】** `@TableName` 用于建立"实体类 ↔ 数据库表"的映射关系。当实体类名与表名不一致（例如类名 `Brand`、表名 `brand`，或类名 `SkuInfo`、表名 `sku_info`）时，必须显式声明表名。
> **【思维链】** 看到"@TableName" → 直译"表名" → 实体与表的映射关系 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/Brand.java:24`（`@TableName("brand")`）、`.../domain/entity/SkuInfo.java:22`（`@TableName("sku_info")`）
> **【举一反三】** 配套三件套：`@TableName` 管表、`@TableId` 管主键、`@TableField` 管普通字段映射。

---

### 选择题 4.4（难度：★）— 知识点：IdType 主键策略（ASSIGN_ID）

**场景**：品牌实体主键配置为 `@TableId(value = "id", type = IdType.ASSIGN_ID)`。

问：`IdType.ASSIGN_ID` 表示采用哪种主键生成策略？

A. 数据库主键自增（AUTO_INCREMENT）
B. 雪花算法生成分布式唯一 ID
C. UUID 字符串
D. 由调用方手动传入（INPUT）

> **【答案】** B
> **【解析】** `IdType.ASSIGN_ID` 是 MyBatis-Plus 对"分配 ID"策略的默认实现——使用雪花算法生成全局唯一的 64 位 Long 型 ID。A 对应 `AUTO`，C 对应 `ASSIGN_UUID`，D 对应 `INPUT`。
> **【思维链】** 看到"ASSIGN_ID" → 联想到 MP 中该枚举的默认算法就是雪花算法 → 选 B。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/Brand.java:32-33`、`.../domain/entity/SpuInfo.java:32-33`
> **【举一反三】** IdType 全枚举：`AUTO`（DB 自增）、`NONE`（未设置，跟随全局默认）、`INPUT`（手动）、`ASSIGN_ID`（雪花）、`ASSIGN_UUID`（UUID）。雪花 ID 适合分布式场景、无需依赖数据库递增。

---

### 选择题 4.5（难度：★）— 知识点：@TableField 注解

**场景**：分类实体中 Java 字段名为 `parentId`，数据库列名为 `parent_id`，代码写成 `@TableField("parent_id") private Integer parentId;`。

问：该注解在此处的作用是什么？

A. 将 Java 属性 `parentId` 映射为数据库列 `parent_id`
B. 声明 `parentId` 为逻辑删除字段
C. 给 `parentId` 配置自动填充
D. 声明 `parentId` 为联合主键

> **【答案】** A
> **【解析】** `@TableField("parent_id")` 显式指定 Java 字段与数据库列的映射关系，解决驼峰命名与下划线命名不一致的问题。即便全局开启了驼峰转下划线，显式标注也能让映射意图一目了然。
> **【思维链】** 看到"字段名 parentId / 列名 parent_id" → 需要显式映射 → @TableField 是普通字段映射注解 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/Category.java:44-45`
> **【举一反三】** `@TableField` 还能配置 `FieldStrategy`（更新策略）与 `fill`（填充时机），见后面 FieldFill 相关题目。

---

### 选择题 4.6（难度：★★）— 知识点：逻辑删除 @TableLogic

**场景**：`SkuInfo` 实体的 `deleted` 字段标注了 `@TableLogic`，运营后台调用 `removeById(id)` 删除一件商品。

问：MP 实际执行的 SQL 是下列哪一条？

A. `DELETE FROM sku_info WHERE id = ?`
B. `UPDATE sku_info SET deleted = 1 WHERE id = ? AND deleted = 0`
C. `SELECT * FROM sku_info WHERE id = ?`
D. `ALTER TABLE sku_info DROP COLUMN deleted`

> **【答案】** B
> **【解析】** 标注 `@TableLogic` 后，MP 会把物理删除改写为逻辑删除 UPDATE：将 `deleted` 置 1，并自动追加 `AND deleted = 0` 条件（只允许删除未删除的数据）；同时所有查询 SQL 会自动拼接 `deleted = 0` 过滤掉已删除数据。
> **【思维链】** 看到"@TableLogic 逻辑删除" → 删除变 UPDATE、查询自动过滤 → 选 B。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/SkuInfo.java:124-126`（`@TableField(value="deleted",fill=FieldFill.INSERT)` + `@TableLogic private Integer deleted`）
> **【举一反三】** 逻辑删除的代价：所有查询多一个 `deleted=0` 条件，大数据量下建议给 `deleted` 建索引；手写 XML SQL 不会自动追加条件，需要自己拼接。

---

### 选择题 4.7（难度：★★★）— 知识点：自动填充 MetaObjectHandler

**场景**：新增 SKU 时没有手动设置 `createTime`，但在 `MyBatisPlusConfig` 中注册了实现 `MetaObjectHandler` 的 `AutoFieldFillHandler`。

问：下列哪个方法是"插入时自动填充创建时间"的关键调用？

A. `strictInsertFill(metaObject, "createTime", LocalDateTime.class, LocalDateTime.now())`
B. `strictUpdateFill(metaObject, "createTime", ...)`
C. `selectFill(metaObject, ...)`
D. `deleteFill(metaObject, ...)`

> **【答案】** A
> **【解析】** 实现 `MetaObjectHandler` 接口并重写 `insertFill` 方法，在方法内通过 `strictInsertFill` 指定字段名、目标类型与填充值，即可在每次 insert 时自动写入 `createTime`。`updateFill` 只负责更新场景（本项目只填充 updateTime）。
> **【思维链】** 看到"插入时自动填充" → 重写 insertFill + strictInsertFill → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-common/.../config/MyBatisPlusConfig.java:26-41`（`insertFill` 内 strictInsertFill 填充 createTime/updateTime/deleted/status/defaultStatus/payType）
> **【举一反三】** `strictInsertFill` 是"严格填充"：当实体中该字段本身有值时不会覆盖，避免用户手动传入的时间被框架冲掉。

---

### 选择题 4.8（难度：★★）— 知识点：BaseMapper 通用 CRUD（selectBatchIds）

**场景**：扣库存接口 `POST /skuInfo/deductStock` 的核心逻辑 `decreaseStock` 中，需要根据请求传入的多个 SKU 主键一次性查出所有库存信息。

问：应调用 BaseMapper 的哪个方法完成"按主键集合批量查询"？

A. `selectById(id)`
B. `selectBatchIds(ids)`
C. `selectOne(wrapper)`
D. `selectCount(wrapper)`

> **【答案】** B
> **【解析】** `selectBatchIds(List<?> idList)` 接收主键集合，生成 `WHERE id IN (...)` 一次查回多条记录。`selectById` 只能查单条，`selectOne` 要求查询结果唯一，`selectCount` 返回数量。
> **【思维链】** 看到"多个主键一次查出" → 批量查询方法 selectBatchIds → 选 B。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/SkuInfoServiceImpl.java:79-81`（`baseMapper.selectBatchIds(skuIds)`）
> **【举一反三】** 批量查询是避免 N+1 查询的经典手段：如果用 selectById 循环查 n 次，会产生 n 条 SQL，而 IN 查询只需一次。

---

### 选择题 4.9（难度：★★）— 知识点：IService 通用 Service

**场景**：扣库存最后调用 `this.updateBatchById(updateList)` 批量更新库存，`ISkuInfoService` 接口声明为 `extends IService<SkuInfo>`，实现类 `SkuInfoServiceImpl extends ServiceImpl<SkuInfoMapper, SkuInfo>`。

问：`updateBatchById` 方法由谁提供？

A. BaseMapper 接口
B. IService 接口 / ServiceImpl 实现类
C. 自定义 Mapper XML
D. JdbcTemplate

> **【答案】** B
> **【解析】** `updateBatchById` 是 `IService<T>` 接口提供的批量更新方法，由 `ServiceImpl<M, T>` 完成实现（内部依赖 SqlHelper 批量执行）。`BaseMapper` 只提供 `updateById` 单条更新。
> **【思维链】** 看到"this.updateBatchById" 出现在 ServiceImpl 中 → 属于 IService 通用方法 → 选 B。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/SkuInfoServiceImpl.java:95`（`this.updateBatchById(updateList)`）
> **【举一反三】** IService 常用方法盘点：`save` / `saveBatch` / `saveOrUpdate` / `removeByIds` / `getById` / `list` / `page` / `count` / `updateBatchById`，业务接口继承 IService 即免费获得全套 CRUD。

---

### 选择题 4.10（难度：★★★）— 知识点：ServiceImpl 泛型约束

**场景**：分类服务实现类声明为 `public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, Category> implements ICategoryService`。

问：关于 ServiceImpl 两个泛型参数，下列说法正确的是？

A. 第一个泛型必须是继承了 `BaseMapper<T>` 的 Mapper 接口，第二个是实体类型
B. 第一个泛型是实体类型，第二个是 Mapper
C. 两个泛型顺序可以互换
D. 第一个泛型必须是 Controller 类

> **【答案】** A
> **【解析】** `ServiceImpl` 的类签名是 `ServiceImpl<M extends BaseMapper<T>, T>`：`M` 是继承 `BaseMapper<T>` 的 Mapper 接口，`T` 是实体类型。泛型约束在编译期就保证了 Service 与 Mapper、实体三者类型一致。
> **【思维链】** 看到"ServiceImpl<Mapper, Entity>" → 泛型约束 M 继承 BaseMapper<T> → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/CategoryServiceImpl.java:23`、`.../service/impl/BrandServiceImpl.java:23`
> **【举一反三】** 若 Mapper 未继承 BaseMapper 会直接编译报错，这体现了 MP"无侵入"的设计——泛型在编译期兜住类型错误。

---

### 选择题 4.11（难度：★★）— 知识点：Lambda 条件构造器（类型安全）

**场景**：商品分页查询中，代码使用 `new LambdaQueryChainWrapper<>(skuInfoService.getBaseMapper())` 并链式调用 `.like(SkuInfo::getSkuName, name)` 拼接条件。

问：使用 Lambda 形式（`SkuInfo::getSkuName`）而不是原生字符串列名（`"sku_name"`）的核心优势是什么？

A. 方法引用具备编译期类型校验，字段写错直接编译报错，避免运行时才发现
B. 查询执行速度更快
C. 不需要数据库连接
D. 自动完成分页

> **【答案】** A
> **【解析】** Lambda 条件构造器用方法引用代替字符串列名，IDE 有代码提示、编译期校验，杜绝了"列名拼写错误"这类低级 bug；原生 `QueryWrapper` 传字符串只能在运行时抛异常。同时 `LambdaQueryChainWrapper` 天然支持链式调用。
> **【思维链】** 看到"Lambda / 方法引用" → 类型安全、编译期校验 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/ProductServiceImpl.java:49`、`:94`（`.like(SkuInfo::getSkuName, name.trim())`）
> **【举一反三】** Wrapper 家族：`QueryWrapper`（字符串）→ `LambdaQueryWrapper`（lambda）→ `LambdaQueryChainWrapper`（lambda + 链式）。生产推荐 lambda 系列。

---

### 选择题 4.12（难度：★★）— 知识点：分页插件 PaginationInnerInterceptor

**场景**：商品服务在 `MyBatisPlusConfig` 中注册了 `MybatisPlusInterceptor` 并 `addInnerInterceptor(new PaginationInnerInterceptor())`，业务代码用 `Page page = new Page<>(pageNum, pageSize)` + `query.page(page)` 分页。

问：分页 SQL 中 `LIMIT ...` 的自动拼接由谁完成？

A. `PaginationInnerInterceptor` 分页内置拦截器
B. Spring AOP 切面
C. 数据库触发器
D. 前端分页组件

> **【答案】** A
> **【解析】** `PaginationInnerInterceptor` 是 MyBatis-Plus 内置拦截器，会在 Executor 执行 SQL 前拦截，自动改写 SQL 追加 `LIMIT offset,size`，并顺带生成一条 `SELECT COUNT(*)` 统计总数填充进 `Page` 对象。
> **【思维链】** 看到"自动拼 LIMIT 分页" → 分页拦截器 PaginationInnerInterceptor → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-common/.../config/MyBatisPlusConfig.java:51-58`（`addInnerInterceptor(new PaginationInnerInterceptor())`）
> **【举一反三】** 经典坑：忘记注册分页拦截器时，`Page` 参数会被当普通对象忽略，返回全量数据——分页"假生效"。

---

### 选择题 4.13（难度：★★）— 知识点：分页参数默认值

**场景**：商品分页接口 `/product/product/page` 调用方可能不传 `pageNum` 和 `pageSize`，`ProductServiceImpl` 中做了空值兜底处理。

问：当调用方不传分页参数时，默认的页码和每页条数分别是多少？

A. 第 0 页，每页 10 条
B. 第 1 页，每页 10 条
C. 第 1 页，每页 20 条
D. 第 0 页，每页 20 条

> **【答案】** B
> **【解析】** 源码使用三元表达式兜底：`pageNum = queryDTO.getPageNum() != null ? pageNum : 1L`，`pageSize` 同理默认 `10L`。页码从 1 开始，符合人类直觉。
> **【思维链】** 看到"分页参数空值兜底" → 默认第 1 页、每页 10 条 → 选 B。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/ProductServiceImpl.java:79-81`
> **【举一反三】** 生产环境建议给 `pageSize` 加上限（如最大 100），防止恶意传超大页码拖垮数据库；超大 `pageNum * pageSize` 造成深分页变慢时可用游标/ID 分页优化。

---

### 选择题 4.14（难度：★★）— 知识点：FastJSON2 对象转换（实体转 DTO）

**场景**：分类服务查询出 `List<Category>` 实体后，用 `JsonUtils.toList(JsonUtils.toJson(list), CategoryDTO.class)` 转换为 DTO 列表返回给前端。

问：该转换方式的本质是什么？

A. 先把实体序列化为 JSON 字符串，再反序列化为 DTO，通过 JSON 中转实现深度拷贝
B. 数据库联表查询自动映射
C. 反射直接逐字段赋值
D. 由 MyBatis-Plus 的 ResultMap 自动完成

> **【答案】** A
> **【解析】** `JsonUtils.toJson` 底层是 FastJSON2 的 `JSON.toJSONString`，`toList` 底层是 `JSON.parseArray`，二者组合实现"实体 → JSON → DTO"的中转转换，字段同名自动拷贝，属于典型的"JSON 深度拷贝"。
> **【思维链】** 看到"toJson 再 toList" → JSON 字符串做中间态 → 深度转换 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-common/.../util/JsonUtils.java:17-41`（toJson / toObj / toList / toType）、`mall-micro-cloud/mall-services/mall-product-service/.../service/impl/CategoryServiceImpl.java:35`
> **【举一反三】** 局限：字段名不一致时需要 `@JSONField(name = "...")` 注解映射；对海量数据性能不如 `BeanUtils.copyProperties`。DTO 隔离了数据库实体与接口契约，避免把 `deleted` 等敏感字段暴露给前端。

---

### 选择题 4.15（难度：★★）— 知识点：统一返回 Result 结构

**场景**：商品服务所有 Controller 都返回 `Result<T>`，例如 `return Result.success(productService.page(queryDTO))`。

问：`Result<T>` 中封装了哪三个字段？

A. `code`、`msg`、`data`
B. `id`、`name`、`value`
C. `status`、`message`、`result`
D. `error`、`detail`、`response`

> **【答案】** A
> **【解析】** `Result<T>` 包含 `Integer code`（响应码）、`String msg`（提示信息）、`T data`（业务数据）三个字段，通过静态方法 `build` 统一装配。`Result.success(data)` 默认 code=200。
> **【思维链】** 看到"Result 统一返回" → code/msg/data 三要素 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-common/.../vo/Result.java:7-9`（三字段）、`:15-21`（build 方法）、`:24-36`（success/fail 重载）
> **【举一反三】** 响应码语义统一收敛在 `ResultCodeEnum` 枚举：200 成功、400 参数错误、404 资源不存在、500 服务异常、5001 库存不足、5002 无有效扣减数据。

---

### 选择题 4.16（难度：★★）— 知识点：@RestController 组合注解

**场景**：商品模块的 `ProductController` 类上标注 `@RestController`。

问：`@RestController` 相当于哪两个注解的组合？

A. `@Controller` + `@ResponseBody`
B. `@Component` + `@RequestMapping`
C. `@Service` + `@Controller`
D. `@Controller` + `@RequestBody`

> **【答案】** A
> **【解析】** `@RestController` = `@Controller`（组件注册 + MVC 能力）+ `@ResponseBody`（返回值直接写入 HTTP 响应体并序列化为 JSON），免去每个方法都标 `@ResponseBody` 的重复代码。
> **【思维链】** 看到"@RestController" → 组合注解 → Controller + ResponseBody → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../controller/ProductController.java:27`
> **【举一反三】** 对比 `ThymeleafController` 只用了 `@Controller`（返回视图名走模板引擎），而 `@RestController` 返回的是数据——一个是页面跳转，一个是接口响应。

---

### 选择题 4.17（难度：★★）— 知识点：@PathVariable 路径参数

**场景**：商品详情接口定义为 `@GetMapping("/detail/{spuId}")`，方法签名 `getBySpuId(@PathVariable Long spuId)`。

问：`@PathVariable` 注解的作用是？

A. 从 URL 路径中绑定 `{spuId}` 占位符到方法参数
B. 从查询字符串 `?key=value` 中绑定参数
C. 从请求体 JSON 中反序列化参数
D. 从请求头中读取 Token

> **【答案】** A
> **【解析】** `@PathVariable` 绑定 URL 路径中的 `{占位符}`；`@RequestParam` 绑定查询参数（`?pageNum=1`）；`@RequestBody` 绑定请求体 JSON。三者分工明确。
> **【思维链】** 看到"路径 /{spuId}" → 路径占位符 → @PathVariable → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../controller/ProductController.java:47-48`
> **【举一反三】** 三种参数注解对比记忆：路径（@PathVariable）、查询串（@RequestParam）、请求体（@RequestBody），面试常考三者如何区分。

---

### 选择题 4.18（难度：★★）— 知识点：@RequestBody 请求体绑定

**场景**：扣库存接口 `POST /skuInfo/deductStock` 的方法签名为 `deductStock(@RequestBody DeductStockDTO deductMap)`。

问：前端调用该接口时，请求体应是什么格式，框架如何处理？

A. 表单格式，Spring 自动做 URL 编码解析
B. JSON 格式，Spring 通过 HttpMessageConverter 自动反序列化为 `DeductStockDTO` 对象
C. XML 格式，Spring 自动解析
D. 纯文本，Spring 原样接收

> **【答案】** B
> **【解析】** `@RequestBody` 表示把 HTTP 请求体内容绑定到方法参数，默认要求 JSON，由 `HttpMessageConverter`（Jackson / FastJSON）反序列化为 POJO。该接口传入的是 `Map<SKU 主键, 扣减数量>` 结构。
> **【思维链】** 看到"@RequestBody + DTO" → 请求体 JSON 反序列化 → 选 B。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../controller/SkuInfoController.java:33-34`
> **【举一反三】** 扣库存请求体形如 `{"1001": 2, "1002": 1}`，前端必须设置 `Content-Type: application/json`，否则绑定失败返回 400。

---

### 选择题 4.19（难度：★★）— 知识点：Knife4j 接口文档访问

**场景**：商品服务集成 Knife4j + SpringDoc（OpenAPI3），`Knife4jConfig` 中通过 `GroupedOpenApi` 分组扫描 `itcast.cloud.mall.services.product.controller` 包。

问：在浏览器中访问商品服务接口文档的默认地址是？

A. `/swagger-ui/index.html`
B. `/doc.html`
C. `/api-docs`
D. `/knife4j.html`

> **【答案】** B
> **【解析】** Knife4j 增强版文档默认访问地址是 `/doc.html`，底层基于 OpenAPI3 规范，原始 JSON 文档在 `/v3/api-docs`。
> **【思维链】** 看到"Knife4j" → 特征地址 /doc.html → 选 B。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../config/Knife4jConfig.java:46-52`（GroupedOpenApi 分组 + packagesToScan）
> **【举一反三】** 注意 `GlobalResponseAdvice.isOpenApiRequest()` 专门放行了 `/v3/api-docs`、`/swagger-ui`、`/doc.html` 三个路径——否则文档 JSON 也会被统一返回包装污染。

---

### 选择题 4.20（难度：★★★）— 知识点：ResponseBodyAdvice 统一返回

**场景**：`GlobalResponseAdvice implements ResponseBodyAdvice<Object>`，其中 `supports` 方法决定是否执行统一包装。

问：下列哪种情况下 `supports` 返回 `false`（不进行 Result 包装）？

A. 方法返回值本身已经是 `Result` 类型
B. 方法返回值是 `String`
C. 方法返回值是 `Integer`
D. 方法返回值是 `List`

> **【答案】** A
> **【解析】** `supports` 返回 `!returnType.getParameterType().equals(Result.class) && !isOpenApiRequest()`。已返回 `Result` 的直接放行，避免"包装套包装"；OpenAPI 文档请求也放行。
> **【思维链】** 看到"supports 决定是否包装" → 已是 Result 不再包装（防重复） → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-common/.../advice/GlobalResponseAdvice.java:19-21`
> **【举一反三】** 若重复包装会变成 `Result<Result<IPage>>`，前端解析 `data.data` 才能取到值，属于典型事故点。

---

### 选择题 4.21（难度：★★★）— 知识点：ResponseBodyAdvice 对 String 的特殊处理

**场景**：`GlobalResponseAdvice.beforeBodyWrite` 中，对 `body instanceof String` 分支执行 `JSON.toJSONString(Result.success(body))`。

问：为什么要对 String 类型返回值做这种特殊处理？

A. Spring 默认用 `StringHttpMessageConverter` 直接写出 String，若返回 `Result` 对象会类型不匹配或丢失包装，必须先把包装结果序列化成 JSON 字符串
B. String 无法被序列化
C. String 类型不需要统一返回格式
D. 为了节省响应体积

> **【答案】** A
> **【解析】** 当方法返回 String 时，Spring 会用 `StringHttpMessageConverter` 直接把字符串写入响应体。若 `beforeBodyWrite` 返回的是 `Result` 对象，转换器会尝试把 Result 强转/按字符串处理而报错或乱序输出。因此先 `JSON.toJSONString(Result.success(body))`，让 String 转换器原样写出 JSON 字符串。
> **【思维链】** 看到"String 特殊处理" → String 有自己的消息转换器 → 先序列化再交给转换器 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-common/.../advice/GlobalResponseAdvice.java:27-29`
> **【举一反三】** 这是 ResponseBodyAdvice 最经典的坑，面试追问概率高；变体问法："你的统一返回对 String 类型怎么处理？"

---

### 选择题 4.22（难度：★★）— 知识点：全局异常 @ExceptionHandler

**场景**：`GlobalExceptionHandler` 标注 `@RestControllerAdvice`，其中定义了 `businessException` 方法处理 `BusinessException`（例如扣库存时抛出"商品库存不足"）。

问：绑定该异常处理方法的注解写法是？

A. `@ExceptionHandler(BusinessException.class)`
B. `@ExceptionHandler(Exception.class)`
C. `@Aspect(BusinessException.class)`
D. `@ControllerAdvice(BusinessException.class)`

> **【答案】** A
> **【解析】** `@ExceptionHandler` 用于声明该方法处理的异常类型，Spring 在异常抛出后按类型匹配最精确的处理方法。`@RestControllerAdvice` 是全局处理器载体，等价于 `@ControllerAdvice` + `@ResponseBody`。
> **【思维链】** 看到"绑定具体异常类型" → @ExceptionHandler(异常类型.class) → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-common/.../advice/GlobalExceptionHandler.java:22-26`（businessException）、`:31-36`（参数校验异常）、`:43-49`（Exception 兜底）
> **【举一反三】** 异常匹配遵循"就近原则"：有精确的 `BusinessException` 处理器就轮不到兜底的 `Exception` 处理器，业务异常不吞没。

---

### 选择题 4.23（难度：★★）— 知识点：三级分类树组装

**场景**：前端首页需要"手机通讯 → 手机 → 苹果15"这种三级分类树，`CategoryServiceImpl.listAll()` 先查一级分类，再遍历调用 `listChildren` 组装子树。

问：返回给前端的 `CategoryDTO` 树形结构是靠什么字段实现的？

A. `CategoryDTO` 内包含 `List<CategoryDTO> children` 递归嵌套
B. 返回扁平化 List 由前端自己拼树
C. 返回 `Map<分类ID, 分类名>`
D. 返回 SQL 自联结结果集

> **【答案】** A
> **【解析】** `CategoryDTO` 定义了 `children` 字段（`List<CategoryDTO>`），`listAll()` 通过"查一级 → 为每个一级查二级 → 为每个二级查三级"的方式逐层 `setChildren`，形成嵌套树结构。
> **【思维链】** 看到"三级分类树" → children 递归嵌套字段 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-api/.../product/dto/CategoryDTO.java:30`（`private List<CategoryDTO> children`）、`mall-micro-cloud/mall-services/mall-product-service/.../service/impl/CategoryServiceImpl.java:58-75`
> **【举一反三】** 递归逐层查是"N+1"查询（1 次一级 + N 次二级 + M 次三级），本项目分类层级浅、数据量小可接受；深层级可一次查出全量在内存中组装或用缓存。

---

### 选择题 4.24（难度：★★）— 知识点：CORS 同源策略

**场景**：前端商城部署在 `http://localhost:8080`，商品服务运行在 `http://localhost:9001`，浏览器发起跨域请求。

问：浏览器判定两个地址"同源"的标准是？

A. 协议、域名、端口三者完全一致
B. 只要域名一致
C. 只要 IP 地址一致
D. 只要端口一致

> **【答案】** A
> **【解析】** 同源策略（Same-Origin Policy）规定：协议（http/https）+ 域名 + 端口三者全部相同才算同源，任何一个不同即为跨域。8080 与 9001 端口不同，属于跨域，需要服务端配合 CORS 头放行。
> **【思维链】** 看到"同源判定" → 协议+域名+端口三位一体 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-common/.../config/WebConfig.java:45-58`（注释明确：CORS 已统一由网关 Gateway 处理，微服务端不可重复配置，否则报 multiple values 错误）
> **【举一反三】** 本项目实践：CORS 在网关统一配置（`allowedOriginPatterns` + OPTIONS 预检放行），微服务与网关"二者只能留一个"，否则 `Access-Control-Allow-Origin` 头重复导致浏览器报错。

---

### 选择题 4.25（难度：★★）— 知识点：Thymeleaf 模板引擎

**场景**：商品静态化服务 `PageServiceImpl` 中调用 `templateEngine.process("item-template", context)` 生成静态商品详情页。

问：该调用的核心作用是什么？

A. 把"模板 + 上下文数据"渲染成一段 HTML 字符串
B. 执行数据库查询
C. 上传文件到 OSS
D. 执行前端跳转

> **【答案】** A
> **【解析】** `TemplateEngine.process(templateName, context)` 是 Thymeleaf 的核心 API：读取模板文件（`item-template.html`），结合 `Context` 中放入的变量（`productDetail`），渲染出一段完整的 HTML 字符串。返回字符串后可以写文件、也可以直接上传 OSS。
> **【思维链】** 看到"templateEngine.process" → 模板 + 数据 = HTML 字符串 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/PageServiceImpl.java:43`（`String htmlContent = templateEngine.process("item-template", context)`）
> **【举一反三】** 本项目把渲染出的 HTML 字节数组通过 Feign 上传 OSS，并把 OSS URL 回写 `sku_info.html_url`，实现"详情页动静分离"。

---

### 选择题 4.26（难度：★★★）— 知识点：商品高级查询（一级分类下查所有三级 SKU）

**场景**：用户在搜索页只勾选一级分类"家用电器（3）"，未选二级、三级分类，`ProductServiceImpl.page()` 需要查出该一级分类下所有三级分类的商品。

问：`buildFirstCatCondition` 最终通过哪个 Wrapper 方法实现？

A. `wrapper.in(SkuInfo::getCategoryId, thirdIds)`
B. `wrapper.eq(SkuInfo::getCategoryId, categoryId)`
C. `wrapper.between(SkuInfo::getCategoryId, 0, categoryId)`
D. `wrapper.like(SkuInfo::getCategoryId, categoryId)`

> **【答案】** A
> **【解析】** 查询链路是"三级优先、二级其次、一级兜底"。选一级分类时，先通过 `categoryService.listChildren` 拿到该一级下所有二级分类，再 `flatMap` 拿所有二级下的三级分类 ID 集合，最后用 `in(SkuInfo::getCategoryId, thirdIds)` 生成 `category_id IN (...)` 匹配所有三级分类下的 SKU。
> **【思维链】** 看到"一级分类查所有下级三级" → 先收集所有三级 ID → in 批量匹配 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/ProductServiceImpl.java:123-130`（buildFirstCatCondition）、`:154-165`（getThirdIdsByFirstId）
> **【举一反三】** 项目还提供了 `CategoryRecursiveQuery` 工具类做通用递归查叶子节点 ID，并标注了递归的 N+1 与栈溢出风险，生产建议缓存或一次查全量。

---

### 选择题 4.27（难度：★★★）— 知识点：Stream flatMap 扁平化 + distinct 去重

**场景**：`CategoryBrandServiceImpl.listByFirstCategoryId` 按一级分类查品牌，代码把"每个二级分类下的品牌 List"合并成一个品牌列表。

问：代码中使用 `flatMap` 的作用是？

A. 把多个"品牌 List"摊平合并为一个品牌 Stream，再配合 `distinct` 去重
B. 对品牌进行排序
C. 把品牌转成 Map
D. 只保留第一个元素

> **【答案】** A
> **【解析】** `categoryService.listChildren(categoryId).stream().flatMap(cat -> listBySecondCategoryId(cat.getId()).stream())` 中，每个 `listBySecondCategoryId` 返回一个 `List<BrandDTO>`，`flatMap` 把这些嵌套 List 摊平成单个 `Stream<BrandDTO>`，随后 `distinct()` 按对象 equals 去重（同一品牌可能出现在多个分类下）。
> **【思维链】** 看到"多 List 合并 + 去重" → flatMap 扁平化 + distinct → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/CategoryBrandServiceImpl.java:47-55`（listByFirstCategoryId）
> **【举一反三】** 对应关系：`map` 是一对一映射（List→List），`flatMap` 是一对多摊平（List<List>→List）。二级查品牌 `listBySecondCategoryId` 用的是同样的 flatMap 结构。

---

### 选择题 4.28（难度：★★★）— 知识点：Collectors.groupingBy 封装属性 Map

**场景**：商品详情页需要展示 `{颜色=[陶瓷黑, 透明版], 容量=[8GB+128GB, 12GB+256GB]}` 这样的"销售属性名 → 属性值列表"结构，`SaleAttributeValueServiceImpl.listBySpuId` 负责封装。

问：该 Map 的封装采用的核心 Collectors 组合是？

A. `groupingBy(saleAttrName)` + `mapping(saleAttrValueName)` 收集成 Set 去重再转 List
B. `toMap` 键值一一对应
C. `partitioningBy` 按布尔分组
D. `joining` 字符串拼接

> **【答案】** A
> **【解析】** `Collectors.groupingBy(SaleAttributeValue::getSaleAttrName, Collectors.collectingAndThen(Collectors.mapping(SaleAttributeValue::getSaleAttrValueName, Collectors.toSet()), ArrayList::new))`：先按属性名分组，`mapping` 提取属性值名称，`toSet` 天然去重，最后 `collectingAndThen` 把 Set 转成 ArrayList，得到 `Map<属性名, List<属性值>>`。
> **【思维链】** 看到"属性名 → 属性值列表" → 分组 groupingBy + 提取 mapping + 去重 Set → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/SaleAttributeValueServiceImpl.java:71-77`（buildAttrMap）
> **【举一反三】** 结果直接注入 `ProductDetailDTO.attrMap`（`Map<String, List<String>>`），详见 `mall-micro-cloud/mall-api/.../product/dto/ProductDetailDTO.java:25`。

---

### 选择题 4.29（难度：★★★）— 知识点：逻辑删除底层实现机制

**场景**：`SkuInfo` 的 `deleted` 字段标注了 `@TableLogic`，商品列表、详情等所有查询都"自动"过滤掉了已删除数据，业务代码里并没有手动加 `deleted = 0`。

问：这个自动过滤条件的底层机制是？

A. MP 在 SQL 生成/解析阶段通过拦截器自动追加 `deleted = 0` 条件
B. 数据库视图自动过滤
C. 业务代码在 Service 层手动拼接
D. 数据库触发器

> **【答案】** A
> **【解析】** 标注 `@TableLogic` 后，MyBatis-Plus 会在 SQL 生成阶段自动为查询拼接 `AND deleted = 0`，为删除拼接 `UPDATE ... SET deleted = 1`，整个过程对业务代码透明，实现"逻辑删除"的声明式配置。
> **【思维链】** 看到"自动过滤，业务代码没手动写" → 框架层 SQL 拦截追加 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/SkuInfo.java:124-126`
> **【举一反三】** 注意：手写在 Mapper XML 里的原生 SQL 不会自动追加 `deleted=0`，自定义 SQL 必须自己补条件，这是逻辑删除落地最常见的坑。

---

### 选择题 4.30（难度：★★★）— 知识点：FieldFill 填充时机

**场景**：`SkuInfo` 的 `createTime` 标注 `@TableField(value="create_time", fill=FieldFill.INSERT)`，`updateTime` 标注 `fill=FieldFill.INSERT_UPDATE`；`AutoFieldFillHandler.updateFill` 方法中只调用了 `strictInsertFill(metaObject, "updateTime", ...)`。

问：执行 `updateById` 更新商品时，为什么 `createTime` 不会被改写？

A. `createTime` 只声明了 INSERT 填充时机，update 场景不参与填充
B. 数据库约束禁止修改 createTime
C. createTime 是主键字段
D. updateFill 方法不存在

> **【答案】** A
> **【解析】** `FieldFill.INSERT` 表示仅 insert 时自动填充；`FieldFill.INSERT_UPDATE` 表示 insert 和 update 都会填充。`updateFill` 只在 update 场景触发，且只处理标注了 UPDATE / INSERT_UPDATE 的字段，因此 `createTime`（INSERT）保持创建时值不变，`updateTime` 每次更新都被刷新。
> **【思维链】** 看到"createTime 是 INSERT、updateTime 是 INSERT_UPDATE" → 填充时机决定更新是否改写 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/SkuInfo.java:108-115`（createTime/updateTime 的 fill 配置）、`mall-micro-cloud/mall-common/.../config/MyBatisPlusConfig.java:43-47`（updateFill 只填 updateTime）
> **【举一反三】** FieldFill 全枚举：`DEFAULT`（不处理）、`INSERT`、`UPDATE`、`INSERT_UPDATE`。设计原则：创建时间只写一次，修改时间每次都写。

---

### 选择题 4.31（难度：★★★）— 知识点：@SentinelResource 熔断降级

**场景**：扣库存接口标注 `@SentinelResource(value = "/skuInfo/deductStock", fallback = "deductStockFallback")`，并定义了同名降级方法。

问：关于 `fallback` 降级方法的签名要求，下列说法正确的是？

A. 入参与原方法一致，可额外多一个 `Throwable` 参数，返回值类型与原方法一致
B. 必须是无参方法
C. 返回值必须是 void
D. 入参必须与原方法完全不同

> **【答案】** A
> **【解析】** Sentinel 的 fallback 方法要求：参数列表与原方法一致（可追加一个 `Throwable` 用于接收异常），返回值类型必须一致。源码中 `deductStockFallback(DeductStockDTO deductMap, Throwable e)` 完全符合，熔断后返回 `Result.fail(500, "库存服务被熔断，请稍后重试")`。
> **【思维链】** 看到"fallback 降级方法" → 原参数 + 可选 Throwable + 返回类型一致 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../controller/SkuInfoController.java:32`（@SentinelResource）、`:40-43`（deductStockFallback）
> **【举一反三】** 区分：`fallback` 兜业务异常/熔断降级；`blockHandler` 兜流控 `BlockException`（限流）。两者签名要求不同，混用时容易踩坑。

---

### 选择题 4.32（难度：★★★）— 知识点：IllegalSQLInnerInterceptor 非法 SQL 拦截

**场景**：`BrandServiceImpl.listAll()` 查询全部品牌时，代码特意加了 `.gt(Brand::getId, 0)`。

问：这样写法的真实目的是什么？

A. 绕过 `IllegalSQLInnerInterceptor` 对"无 where 条件全表操作"的校验
B. 提升查询速度
C. 避免主键重复
D. 配合分页插件使用

> **【答案】** A
> **【解析】** `IllegalSQLInnerInterceptor` 会拦截"全表更新/删除"等危险 SQL（防止误操作清空数据）。`listAll` 的本意就是查全量，`id > 0` 是一个恒真条件，让 SQL 带上 where 从而绕过校验器拦截，同时语义上仍是"全部品牌"。
> **【思维链】** 看到"gt(id, 0) + 全表查询" → 恒真条件绕过全表操作校验 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/BrandServiceImpl.java:32`（`.gt(Brand::getId, 0) // 绕过插件校验（禁止全表扫描）`）、`mall-micro-cloud/mall-common/.../config/MyBatisPlusConfig.java:56`（`addInnerInterceptor(new IllegalSQLInnerInterceptor())`）
> **【举一反三】** 生产上仍应避免无条件全表查询；该写法更多是演示"如何合法地表达全量查询意图"的兼容手法。

---

### 选择题 4.33（难度：★★★）— 知识点：ResponseBodyAdvice 对 Boolean 的处理

**场景**：`GlobalResponseAdvice.beforeBodyWrite` 中，对 `body instanceof Boolean` 分支返回 `Result.success()`（不带 data）。

问：项目这么处理的业务考量是什么？

A. 布尔返回值（如"删除是否成功"）的成功与否用 code 表达即可，统一返回空 data 的成功结果，避免前端对 data 产生歧义
B. Boolean 类型无法序列化为 JSON
C. 减少网络传输体积
D. 兼容旧版接口返回 null

> **【答案】** A
> **【解析】** 诸如 `boolean isDeleted` 这类接口，true/false 本身就是"操作结果"而非业务数据。统一包装为 `Result.success()`（code=200、data=null），前端只看 code 即可判断成败，契约更干净，也避免 `Result.success(true)` 带来的 `data: true` 与业务数据混用。
> **【思维链】** 看到"Boolean 返回空 data" → 布尔语义即成败 → code 表达结果 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-common/.../advice/GlobalResponseAdvice.java:29-31`
> **【举一反三】** 这是团队 API 规范层面的选择，另一种做法是保留 `data: true/false`。面试可说明两种方案的取舍。

---

### 选择题 4.34（难度：★★★）— 知识点：商品详情页静态化

**场景**：`PageServiceImpl.generateProductTemplate` 将渲染出的商品详情 HTML 字节数组通过 Feign 上传 OSS，并把 OSS 地址回写 `sku_info.html_url`。

问：商品详情页"静态化"的主要收益是？

A. 用户访问详情页不再查库动态渲染，Nginx/CDN 直接返回静态 HTML，扛高并发、减轻后端压力
B. 数据库表占用空间更小
C. 减少后端代码量
D. 提升接口鉴权安全性

> **【答案】** A
> **【解析】** 静态化把"每次请求都查库 + 模板渲染"的高频详情页，提前生成为纯静态 HTML 文件存放到 OSS/CDN，实现动静分离。用户请求命中静态资源即可返回，后端只承担低频的页面生成任务，显著提升并发承载能力。
> **【思维链】** 看到"静态化 + OSS + 动静分离" → 高频动态页面转静态资源扛并发 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/PageServiceImpl.java:43-55`（process 渲染 → uploadByte 上传 → updateBySpuId 回写 URL）
> **【举一反三】** 静态化代价：商品信息变更后需重新生成页面，否则展示旧数据——需结合商品上下架/编辑事件触发页面重建，本质是缓存一致性问题。

---

### 选择题 4.35（难度：★★★）— 知识点：@TableId 默认 IdType 策略

**场景**：`SkuInfo` 的主键只写了 `@TableId("id")`，没有指定 `type` 属性，字段类型为 `Long`。

问：此时主键生成策略实际是什么？

A. `IdType.NONE`（未显式设置，跟随 MP 全局默认配置，实际为雪花算法 ASSIGN_ID）
B. 数据库自增 `IdType.AUTO`
C. 手动输入 `IdType.INPUT`
D. `IdType.ASSIGN_UUID`

> **【答案】** A
> **【解析】** `@TableId` 不指定 `type` 时默认为 `IdType.NONE`，表示"交给全局配置"；MP 的全局默认 `id-type` 为 `assign_id`（雪花算法）。因此 `Long` 型主键实际走雪花算法生成分布式 ID。对比 `Brand`/`SpuInfo` 显式写了 `ASSIGN_ID`，效果一致。
> **【思维链】** 看到"@TableId 没指定 type" → NONE → 跟随全局默认雪花 → 选 A。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/SkuInfo.java:30-31`（`@TableId("id") private Long id`）、`.../domain/entity/SpuInfo.java:32-33`（显式 `IdType.ASSIGN_ID`）
> **【举一反三】** 注意：若数据库列是 AUTO_INCREMENT 而 MP 用了雪花策略，插入时 MP 会显式带 ID 导致自增失效或冲突——主键策略必须与建表语句对齐。

---

## 二、简答题

### 简答题 4.36（难度：★★）— 知识点：SPU 与 SKU 商品模型设计

**【STAR 场景】**
- **Situation**：云商城商品服务需要设计商品数据模型，要求能承载"苹果15"这种抽象商品，也能支撑不同颜色、容量的规格库存管理。
- **Task**：合理拆分为 SPU（标准产品单元）与 SKU（库存保有单位）两级模型，并设计销售属性体系。
- **Action**：设计 `spu_info`（spuId、spuName、description）与 `sku_info`（id、spuId、skuName、skuAttribute 规格描述、price、num 库存、brandId、categoryId）两张表；用 `sale_attribute`（销售属性：颜色/容量）与 `sale_attribute_value`（销售属性值：黑色/128G）支撑规格维度。
- **Result**：商品详情接口一次查出"SPU 名称 + 属性 Map + SKU 列表"，前端按规格切换 SKU，库存精确到规格。

**【参考答案】**
SPU 是标准产品单元，比如"苹果15"这一抽象商品，它不区分颜色和容量，只承载商品名和图文描述；SKU 是库存保有单位，比如"苹果15 黑色 128G"，它精确到具体销售规格，直接对应库存、价格。为什么拆两级？因为库存和价格必须落到规格粒度，而商品的详情描述是公共的。在建模上我们用了三张核心表：spu_info 存抽象商品；sku_info 存规格商品，通过 spu_id 关联；再配套销售属性表 sale_attribute 和销售属性值表 sale_attribute_value，属性"颜色"下面挂"黑色、白色"，属性"容量"下面挂"128G、256G"。查询时先查 spu_info 拿商品名，再查销售属性值按属性名分组封装成 `{颜色=[黑色,白色], 容量=[128G,256G]}` 的 Map，最后查 sku_info 拿 SKU 列表，三者组装成 ProductDetailDTO 返回。这套模型的好处是：上架一个新 SPU 只需录入一份公共信息，规格和库存灵活扩展；缺点是查询要多次关联，需要控制查询次数。

**【思维链】**
1. 为什么选 SPU/SKU 两级模型？——商品描述是共享的，库存/价格/规格是独立的，两级拆分消除冗余且库存粒度正确。
2. 核心原理是什么？——SPU（抽象商品）与 SKU（具体规格）通过 spu_id 一对多关联；销售属性/属性值通过 base_sale_attr_id 与 spu_id 关联。
3. 踩过什么坑？——如果把库存直接挂在 SPU 上，"苹果15"就没法区分黑色 128G 和白色 256G 的库存；属性值表里同一个属性出现多次，需要用 Set/去重保证 Map 值不重复。

**【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/SpuInfo.java:32-39`、`.../domain/entity/SkuInfo.java:36-127`、`.../service/impl/ProductServiceImpl.java:173-182`（getBySpuId 组装）
**【延伸考点】** 追问"同一个 SPU 下怎么根据所选规格定位 SKU？"——用 `sku_attribute` 规格串匹配；追问"销售属性与属性值为什么拆两张表？"——属性名与属性值是一对多，且属性值可复用于多规格。

---

### 简答题 4.37（难度：★★★）— 知识点：MyBatis-Plus 自动填充与逻辑删除

**【STAR 场景】**
- **Situation**：商品、品牌、分类多张表的插入都要维护 createTime/updateTime/deleted/status 等公共字段，逐个手写重复且易漏。
- **Task**：用统一机制自动维护公共字段，同时商品删除要走"软删除"而非物理删除。
- **Action**：实现 `MetaObjectHandler` 接口，在 `insertFill` 中 `strictInsertFill` 填充 createTime/updateTime/deleted/status/defaultStatus/payType，在 `updateFill` 只填充 updateTime；实体字段配 `@TableField(fill=...)` 声明填充时机；`deleted` 字段标 `@TableLogic`。
- **Result**：新增代码零入侵，公共字段自动落库；`removeById` 自动变 `UPDATE ... SET deleted=1`，查询自动过滤，误删可恢复。

**【参考答案】**
这块我实现了一个自动填充配置类，实现 MetaObjectHandler 接口。insertFill 方法里用 strictInsertFill 依次填充 createTime、updateTime、deleted=0、status=0 等；updateFill 里只刷新 updateTime，因为 createTime 的 FieldFill 是 INSERT，更新时不会改写它。实体上用 @TableField 的 fill 属性声明每个字段的填充时机，比如 createTime 配 INSERT、updateTime 配 INSERT_UPDATE，框架在对应时机回调处理器。逻辑删除用的是 @TableLogic 注解：加了它之后，removeById 生成的 SQL 不是 DELETE，而是 UPDATE sku_info SET deleted=1 WHERE id=? AND deleted=0，同时所有查询自动拼接 deleted=0，业务代码完全感知不到，这是 MP 声明式编程的体现。我特别说明两个坑：一是 strictInsertFill 是严格模式，实体字段若已有值不会被覆盖；二是手写的 XML SQL 不会自动拼接 deleted=0，自定义 SQL 必须自己补，否则会把已删除数据查出来。

**【思维链】**
1. 为什么选自动填充 + 逻辑删除？——公共字段零冗余代码、软删除可恢复数据且保留审计轨迹，且 MP 用注解声明式完成。
2. 核心原理是什么？——MetaObjectHandler 在 insert/update SQL 生成阶段回调 fill 方法；@TableLogic 在 SQL 解析阶段追加/改写条件。
3. 踩过什么坑？——字段 fill 时机配错会导致 update 时把 createTime 也刷掉；手写 XML 漏加 deleted=0 条件导致逻辑删除形同虚设；deleted 字段未建索引导致过滤查询变慢。

**【源码印证】** `mall-micro-cloud/mall-common/.../config/MyBatisPlusConfig.java:26-48`（AutoFieldFillHandler）、`mall-micro-cloud/mall-services/mall-product-service/.../domain/entity/SkuInfo.java:102-126`（fill 与 @TableLogic）
**【延伸考点】** 追问"逻辑删除 vs 物理删除如何取舍？"——数据量大且无恢复诉求可用物理删除；追问"strictInsertFill 与 insertFill 区别？"——strict 严格模式带类型校验且不覆盖已有值。

---

### 简答题 4.38（难度：★★）— 知识点：三级分类树与 N+1 查询

**【STAR 场景】**
- **Situation**：首页导航需要返回"手机通讯 → 手机 → 苹果15"完整三级分类树。
- **Task**：设计分类查询方案，把扁平分类表组装成树形结构返回前端。
- **Action**：`CategoryServiceImpl.listAll()` 先查一级分类（parentId 为 null），遍历每个一级调用 `listChildren` 查二级，再遍历二级查三级，逐层 `setChildren`；DTO 用 `CategoryDTO.children` 递归嵌套。
- **Result**：接口一次返回完整三级树，前端直接渲染；商品高级查询还复用了 `listChildren` 拿"某分类下所有三级 ID"做 `in` 查询。

**【参考答案】**
分类表是自关联的，parentId 指向父分类，一级分类的 parentId 为 null。树组装我用了三层嵌套：listLevelOne 用 `isNull(parentId)` 查出一级，然后 for 循环对每个一级调 listChildren 查二级、再对每个二级调 listChildren 查三级，逐层 setChildren，CategoryDTO 里用 List<CategoryDTO> children 字段承载子树，这样前端拿到就是完整的树形 JSON。这个方案简单直观，但存在 N+1 查询：1 次查一级，N 次查二级，M 次查三级，SQL 次数等于节点数。我们权衡过：分类只有三级、数据量几百条，单次接口毫秒级返回，可以接受。如果层级深、数据量大，可以一次全量查出后内存递归组装，或者加 Redis 缓存分类树。另外项目里还封装了 CategoryRecursiveQuery 工具类，支持任意层级递归找叶子节点 ID，并做了最大深度限制防止栈溢出。

**【思维链】**
1. 为什么用逐层递归组装？——分类层级固定且浅（三级）、数据量小，代码最直观。
2. 核心原理是什么？——自关联表通过 parentId 表达层级，children 字段递归嵌套承载树形。
3. 踩过什么坑？——递归是 N+1 查询，数据量大时数据库压力大；深层级递归有栈溢出风险，需要深度上限；商品查询按一级分类过滤时，必须先收集所有下级三级 ID 再用 in。

**【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/CategoryServiceImpl.java:29-75`（listLevelOne/listChildren/listAll）、`.../service/impl/CategoryRecursiveQuery.java:57-83`（递归叶子节点）
**【延伸考点】** 追问"如何避免 N+1？"——一次查全量内存组树 / 缓存 / 左右值编码；追问"为什么一级分类 parentId 是 null？"——根节点约定。

---

### 简答题 4.39（难度：★★★）— 知识点：商品高级查询与 Lambda 条件构造器

**【STAR 场景】**
- **Situation**：商品列表页筛选条件多：商品名称模糊、品牌精准、一/二/三级分类、价格区间、上架状态、分页排序。
- **Task**：用 MyBatis-Plus 条件构造器动态拼装查询，避免写多条 if 分支的 XML SQL。
- **Action**：`ProductServiceImpl.page` 创建 `LambdaQueryChainWrapper<SkuInfo>`，按"三级 > 二级 > 一级"优先级处理分类（子分类汇总为三级 ID 集合用 `in`），用 `like` 名称、`eq` 品牌、`between` 价格、`eq` 状态，`select` 指定返回列，`orderByDesc(id)`，最后 `page(page)` 分页。
- **Result**：一个方法覆盖所有筛选组合，SQL 由 wrapper 自动生成，Lambda 写法编译期类型安全。

**【参考答案】**
商品查询我用的是 LambdaQueryChainWrapper，它能链式拼条件，最核心的是分类条件的"降级"逻辑：如果传了三级分类，直接 eq 精确查；否则如果传了二级分类，先查出该二级下所有三级 ID 用 in；否则如果传了一级分类，先查该一级下所有二级、再汇总所有三级 ID 用 in。这样无论用户从哪一级进入，都能命中三级分类下的 SKU。名称用 like 模糊，品牌用 eq 精准，价格用 between，状态固定 eq status=0（只查上架），再用 select 只取列表需要的字段减少传输，orderByDesc 按 id 倒序让新品在前，最后 new Page 传给 query.page 完成分页，Page 对象里会带 total 总数和 records 记录。选 Lambda 形式是因为方法引用在编译期就能校验字段是否存在，比字符串列名安全。整个查询零 XML，一个 service 方法就扛住了列表页的所有筛选场景。

**【思维链】**
1. 为什么用 LambdaQueryChainWrapper？——类型安全、链式可读、动态条件天然支持。
2. 核心原理是什么？——wrapper 构建条件表达式，MP 根据方法生成 SQL 片段（like/eq/in/between）；分页由 PaginationInnerInterceptor 拼 LIMIT。
3. 踩过什么坑？——分类"降级"顺序不能反（先三级再二级再一级）；in 集合为空时不能执行，否则生成 `IN ()` 报错；忘记注册分页拦截器会导致分页失效查全量。

**【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/ProductServiceImpl.java:47-88`（page 主流程）、`:91-143`（各条件构建）
**【延伸考点】** 追问"in 集合为空怎么处理？"——代码里 `!thirdIds.isEmpty()` 判断后才拼接，避免 `IN ()` 语法错误；追问"深分页优化？"——游标/索引下推。

---

### 简答题 4.40（难度：★★★）— 知识点：ResponseBodyAdvice 统一返回 vs 手动封装

**【STAR 场景】**
- **Situation**：商品服务几十个接口，若每个 Controller 手动 `new Result` 返回，格式易失控、代码重复。
- **Task**：用无侵入方式统一接口返回格式，且要兼容 String 返回值、跳过 OpenAPI 文档路径。
- **Action**：实现 `ResponseBodyAdvice<Object>`，`supports` 判断非 Result 类型且非文档路径，`beforeBodyWrite` 把返回值包装为 `Result.success(body)`；String 先 `JSON.toJSONString(Result.success(...))`，Boolean 返回空 data。
- **Result**：Controller 只需返回业务对象，统一包装自动完成，文档接口不受污染，前端契约一致。

**【参考答案】**
统一返回我用的方案是 ResponseBodyAdvice，属于 Spring MVC 的响应体增强接口，无侵入、零业务代码改动。supports 方法控制"哪些响应需要包装"：返回值已是 Result 的不再包装，防止 Result 套 Result；isOpenApiRequest 判断请求路径含 /v3/api-docs、/swagger-ui、/doc.html 的文档请求也放行，否则 Knife4j 的文档 JSON 会被包装污染。beforeBodyWrite 把返回值包成 Result.success(body)。这里有两个经典坑：一是 String 返回值，Spring 默认用 StringHttpMessageConverter 处理，直接返回 Result 对象会转换异常，所以先 JSON.toJSONString 序列化成字符串再返回；二是 Boolean 返回值，成功与否用 code 表达就够了，统一返回 Result.success() 空 data，避免前端对 data 产生歧义。对比手动封装方案，手动方式每个方法都要自己 new Result，容易漏包、格式不统一，而 ResponseBodyAdvice 是 AOP 思想在 MVC 层面的落地，一处配置全局生效。

**【思维链】**
1. 为什么选 ResponseBodyAdvice？——无侵入、一处配置全局生效，符合"统一响应契约"目标。
2. 核心原理是什么？——Spring MVC 在写响应体前回调 beforeBodyWrite，返回对象会交给消息转换器写出。
3. 踩过什么坑？——String 类型必须特殊序列化；supports 必须排除 Result 自身和 OpenAPI 路径；忘记排除会导致文档和 Result 套 Result 两个线上事故。

**【源码印证】** `mall-micro-cloud/mall-common/.../advice/GlobalResponseAdvice.java:15-44`（supports/beforeBodyWrite/isOpenApiRequest）
**【延伸考点】** 追问"ResponseBodyAdvice 与手动封装如何选？"——统一团队风格建议 Advice；追问"对泛型返回值怎么处理？"——Advice 泛型上界 Object，包装时保持泛型擦除即可。

---

### 简答题 4.41（难度：★★）— 知识点：全局异常处理 @RestControllerAdvice

**【STAR 场景】**
- **Situation**：扣库存、参数校验、404 路由、权限异常等分散在各处，如果每处 try-catch 处理，异常响应格式无法统一。
- **Task**：集中处理所有异常，保证返回结果都是规范的 Result 结构。
- **Action**：`GlobalExceptionHandler` 标注 `@RestControllerAdvice`，用 `@ExceptionHandler` 分别绑定 BusinessException、MethodArgumentNotValidException、NoHandlerFoundException、AccessDeniedException 和兜底 Exception。
- **Result**：业务异常返回自定义 code/msg，参数校验异常返回字段默认提示，未知异常统一 500，前端只需解析统一结构。

**【参考答案】**
全局异常处理我用 @RestControllerAdvice + @ExceptionHandler 的组合，一个类集中管理所有异常出口。BusinessException 是自定义业务异常，比如扣库存时库存不足，抛出 `new BusinessException(ResultCodeEnum.STOCK_SHORTAGE)`，handler 里取 e.getCode() 和 e.getMessage() 返回 Result.fail，同时记录请求 URI 日志；MethodArgumentNotValidException 是 @Valid 参数校验失败抛的，从 bindingResult 里取第一个字段错误消息返回 400；NoHandlerFoundException 返回 404；AccessDeniedException 返回 401；最后用 @ExceptionHandler(Exception.class) 兜底所有未捕获异常返回 500，并打印异常栈方便排查。整个类不参与业务逻辑，任何 Controller 抛出异常都会自动进入对应处理器，响应格式始终是 code/msg/data。这样前端只需要判断 code 是否为 200，错误提示由 msg 统一给出。

**【思维链】**
1. 为什么用 @RestControllerAdvice？——异常集中出口、响应格式统一、对业务代码零侵入。
2. 核心原理是什么？——Spring MVC 异常解析器 ExceptionHandlerExceptionResolver 按异常类型匹配 @ExceptionHandler 方法。
3. 踩过什么坑？——异常匹配按"最近"原则，兜底 Exception 一定最后声明；不要吞异常（log 要打完整栈）；校验异常要取 bindingResult 而非默认 message。

**【源码印证】** `mall-micro-cloud/mall-common/.../advice/GlobalExceptionHandler.java:15-59`（四类 handler + 兜底）
**【延伸考点】** 追问"自定义异常体系怎么设计？"——BusinessException 携带 code+msg，code 统一收敛在 ResultCodeEnum；追问"生产环境异常栈要不要打印？"——脱敏后记录日志，避免堆栈泄露敏感信息。

---

### 简答题 4.42（难度：★★★）— 知识点：Thymeleaf 模板静态化与动静分离

**【STAR 场景】**
- **Situation**：商品详情页高频访问，每次请求都查库 + 动态渲染，大促时数据库压力大、响应慢。
- **Task**：把详情页生成静态 HTML 存放到 OSS，实现动静分离。
- **Action**：`PageServiceImpl.generateProductTemplate` 组装商品数据到 Thymeleaf `Context`，`templateEngine.process("item-template", context)` 渲染出 HTML 字符串，转字节后 Feign 上传 OSS，最后把 OSS URL 回写 `sku_info.html_url`。
- **Result**：用户访问命中静态资源，后端从"每次渲染"降为"变更时生成一次"，并发能力大幅提升。

**【参考答案】**
详情页静态化流程是这样的：先从数据库取出商品详情 ProductDetailDTO（包含 spuName、attrMap 销售属性、SKU 列表），放进 Thymeleaf 的 Context 上下文；调用 templateEngine.process("item-template", context) 把模板和变量合并，渲染出一段完整 HTML 字符串，而不是返回到前端页面；把字符串转成 UTF-8 字节数组，通过 Feign 调用 OSS 服务的 uploadByte 上传，拿到 OSS URL；最后用 LambdaUpdateChainWrapper 把 URL 回写到 sku_info 的 html_url 字段。为什么这么设计？因为详情页是读多写少的典型场景，静态化之后，Nginx/CDN 直接命中静态文件，后端不再参与每次渲染，商品上架时生成一次、变更时重新生成即可。模板里用 th:inline="javascript" 把商品数据直接注入页面变量，前端 Vue 直接消费。这个方案的本质是"用空间换时间"，把计算前置到发布期，缓存一致性由"变更触发重新生成"来保证。

**【思维链】**
1. 为什么做静态化？——详情页高频读，动态渲染是瓶颈；动静分离后静态资源走 CDN/Nginx。
2. 核心原理是什么？——Thymeleaf TemplateEngine.process 在服务端完成"模板 + 数据 = HTML 字符串"，结果落地为文件/对象存储。
3. 踩过什么坑？——生成后商品变更不重建会展示旧数据（缓存一致性问题）；大列表直接内嵌模板会有体积膨胀，需要分页/懒加载；静态化路径要与路由规范对应，否则 404。

**【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/PageServiceImpl.java:31-56`（generateProductTemplate 全流程）、`.../controller/PageController.java:57-61`、模板 `src/main/resources/templates/item-template.html:344-354`（th:inline 注入 productDetail）
**【延伸考点】** 追问"静态化 vs SSR vs 纯前端渲染怎么选？"——结合并发量、SEO、运维成本说明；追问"商品频繁变价怎么办？"——设短缓存或变更事件触发重建。

---

### 简答题 4.43（难度：★★★）— 知识点：扣库存业务与超卖防护

**【STAR 场景】**
- **Situation**：下单接口调用 `POST /skuInfo/deductStock` 扣减库存，若并发下单可能出现"库存扣成负数"的超卖问题。
- **Task**：实现安全的库存扣减，并对高并发下的服务压力做保护。
- **Action**：`SkuInfoServiceImpl.decreaseStock` 先校验请求非空，`selectBatchIds` 查出 SKU 库存，逐个比较 `num` 与扣减量，不足则抛 BusinessException（STOCK_SHORTAGE）；充足则扣减后用 `updateBatchById` 批量更新；Controller 用 `@SentinelResource` 配置熔断降级。
- **Result**：业务层面保证库存不为负，Sentinel 在服务过载时兜底返回友好提示，避免接口雪崩。

**【参考答案】**
扣库存我分了三层来保证安全。第一层是入参校验：deductMap 为空直接抛 BusinessException，code 用枚举 NO_VALID_PRODUCT_FASTENER_DATA 表示"没有有效的扣减数据"。第二层是业务校验 + 扣减：selectBatchIds 一次查出所有 SKU，逐个比较当前库存 num 和扣减量，库存不足抛 STOCK_SHORTAGE（5001 商品库存不足）；充足才执行扣减，最后 updateBatchById 批量落库。这里的关键是"先查后改"必须保证库存不会减到负数。第三层是服务保护：接口标注 @SentinelResource，配置了 fallback 降级方法，服务被熔断时返回"库存服务被熔断，请稍后重试"的友好提示。坦率讲，当前实现是"应用层校验"，单机下单没问题，但在真正高并发分布式场景下，要先查后改存在竞态，严谨做法是结合数据库原子操作 update ... set num = num - #{n} where id=? and num >= #{n}，或者用 Redis 预扣 + 分布式锁，甚至引入 Seata 分布式事务配合 MQ 消息做最终一致，这也是我们订单服务后续演进的方向。

**【思维链】**
1. 为什么当前用"先查后改 + 业务校验"？——单体/低并发下单场景实现简单直观，能满足功能正确性。
2. 核心原理是什么？——selectBatchIds 查库存 → 校验充足 → 扣减 → 批量更新；Sentinel fallback 兜住服务过载。
3. 踩过什么坑？——"查改分离"在并发下有超卖竞态，演进方案是 `update ... set num=num-n where id=? and num>=n` 的原子条件更新；批量更新失败要整体回滚（updateBatchById 返回 false 时抛异常）；扣库存要防重复扣减，需接口幂等设计。

**【源码印证】** `mall-micro-cloud/mall-services/mall-product-service/.../service/impl/SkuInfoServiceImpl.java:63-99`（decreaseStock 全流程）、`.../controller/SkuInfoController.java:32-43`（@SentinelResource + fallback）、`mall-micro-cloud/mall-common/.../constant/ResultCodeEnum.java:32-33`（STOCK_SHORTAGE / NO_VALID_PRODUCT_FASTENER_DATA）
**【延伸考点】** 追问"如何彻底防超卖？"——数据库条件更新（原子）> 乐观锁 > Redis 预扣 + 补偿；追问"扣库存失败事务怎么处理？"——本地事务保证批量更新原子性，分布式场景用 Seata + RocketMQ 事务消息最终一致。

---

## 📝 题目统计

| 题型 | 数量 | 难度分布 |
|---|---|---|
| 选择题 | 35 | ★ 5 题（15%）· ★★ 16 题（45%）· ★★★ 14 题（40%） |
| 简答题 | 8 | ★★ 3 题 · ★★★ 5 题 |
| **合计** | **43** | — |

**知识点覆盖清单**：SPU/SKU 概念、分类自关联多对一、@TableName/@TableId/@TableField/@TableLogic、IdType 主键策略、MetaObjectHandler 自动填充、FieldFill 填充时机、BaseMapper 通用 CRUD（selectBatchIds）、IService 通用方法、ServiceImpl 泛型约束、LambdaQueryChainWrapper、PaginationInnerInterceptor、分页默认值、FastJSON2 对象转换、Result 统一返回、@RestController、@PathVariable/@RequestParam/@RequestBody、Knife4j /doc.html、ResponseBodyAdvice（supports/String/Boolean 处理）、@ExceptionHandler 全局异常、三级分类树、flatMap+distinct、groupingBy 封装属性 Map、逻辑删除底层、@SentinelResource 熔断、IllegalSQLInnerInterceptor、商品静态化、Thymeleaf 渲染、CORS 同源、商品高级查询、扣库存防超卖。

> 复习建议：先独立做题，再对照【思维链】理解推导过程，最后回到【源码印证】对应的真实代码逐行核对，做到"知其然更知其所以然"。
