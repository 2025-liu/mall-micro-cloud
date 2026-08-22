# 模块一：Java基础与项目实战（25题）

> 溯源项目：第一章 Java强基项目-移动公司业务办理、第二章 Java强基项目-迷你Spring IoC容器
> 代码位置：mall-exercise/ 模块

---

## Q1. 请用移动公司业务办理项目中套餐计费的例子，说明 OOP 三大特性（封装、继承、多态）

**📝 参考回答**
- **封装**：`MobileCard` 中 `cardNumber`、`balance` 用 `private` 修饰；余额只提供 `getBalance()` 读取，不提供 `setBalance()` 修改，外部无法直接改动余额，保证数据安全。
- **继承**：`TalkPackage`、`NetPackage`、`SupperPackage` 都继承抽象类 `ServicePackage`，自动拥有 `name`、`price` 属性和 `showInfo` 方法。
- **多态**：父类引用指向子类对象时，调用 `showInfo()` 根据实际对象类型执行不同子类的实现。

**📍 溯源定位**
- 需求文档：第一章 1.3.2 知识点讲解 — 面向对象编程
- 代码位置：`第一章 Java强基项目-移动公司业务办理.docx` 段落 32-70

**🔗 扩展思考**
- 多态三要素：继承、方法重写、父类引用指向子类对象
- 项目中的 Service 接口 + ServiceImpl 实现类就是多态思想的直接应用

---

## Q2. 项目中用枚举统一管理业务场景，枚举相比常量有什么优势？

**📝 参考回答**
- **类型安全**：编译器检查，传入非法值直接编译报错
- **可封装属性和方法**：枚举可携带 name、price、错误码等字段
- **自带单例**：每个枚举实例在 JVM 中唯一
- **switch 友好**：IDE 自动提示全部枚举值
- 项目落地：`BusinessException` 配合枚举错误码比 int 常量更安全、可读性强

**📍 溯源定位**
- 需求文档：第一章 1.4.1 知识点讲解 — Java 枚举（Enum）
- 代码位置：`mall-common/src/main/java/itcast/cloud/mall/common/exception/BusinessException.java`
- 关键实现：MyBatis-Plus 的 `MybatisEnumTypeHandler` 支持枚举字段自动映射

**🔗 扩展思考**
- 枚举单例 vs 普通单例模式：枚举天然防反射、防序列化破坏单例
- 状态字段（订单状态）建议用枚举而非散落魔法值

---

## Q3. 自定义异常体系怎么设计？为什么不用通用 Exception 到处抛？

**📝 参考回答**
- `BusinessException` 继承 `RuntimeException`，携带错误码 + 错误信息
- 全局 `@RestControllerAdvice + @ExceptionHandler` 统一捕获，返回 `Result.fail()`
- **好处**：异常结构统一、业务异常与系统异常分离、避免 try-catch 污染业务代码
- **好处**：前端只需解析 code，无需每个接口单独处理错误

**📍 溯源定位**
- 需求文档：第一章 1.4.1 知识点讲解 — Java 异常处理 + 第四章 4.5.4 全局异常处理
- 代码位置：`mall-common/.../exception/BusinessException.java`、`mall-common/.../exception/GlobalExceptionHandler.java`
- 关键实现：`Result` 统一返回体配合异常码

**🔗 扩展思考**
- 对比 Spring 的 `ResponseStatusException`：自定义异常可携带更多业务上下文
- 异常日志必须 `log.error` 记录，否则线上无法定位

---

## Q4. Lombok 用了哪些注解？@Data 与拆开使用的区别？

**📝 参考回答**
- 实体类用 `@Data`（= @Getter + @Setter + @ToString + @EqualsAndHashCode + @RequiredArgsConstructor）
- Service 层用 `@Slf4j` 打印日志，DTO 层用 `@Builder` 构建对象
- 注意：`@EqualsAndHashCode` 默认用所有非静态非 transient 字段，建议 `@EqualsAndHashCode(callSuper=true)` 或排除代理字段

**📍 溯源定位**
- 需求文档：第一章 1.4.1 知识点讲解 — Lombok
- 代码位置：`mall-services/mall-product-service/.../domain/entity/*.java`
- 关键实现：实体类注解组合

**🔗 扩展思考**
- 对比 Java 14+ 的 Record：Lombok 兼容性更好，Record 不可变
- `@Data` 与 JPA 实体联用时注意 toString 循环引用问题（`@ToString.Exclude`）

---

## Q5. 怎么用集合 + Stream API 实现商品属性的聚合去重？

**📝 参考回答**
- `Collectors.groupingBy` 按属性名分组
- `Collectors.mapping` 提取属性值列表
- `flatMap` 展开嵌套集合 + `distinct()` 去重
- 示例：`skuList.stream().collect(groupingBy(SkuInfo::getAttrName, mapping(SkuInfo::getAttrValue, toList())))`

**📍 溯源定位**
- 需求文档：第一章 1.5.1 知识点讲解 — List/Map 集合、Lambda、Stream
- 代码位置：`mall-exercise/src/main/java/itcast/cloud/mall/exercise/collection/ProductAttributeAggregator.java`
- 关键实现：聚合器测试在 `ProductAttributeAggregatorTest`（119 行测试）

**🔗 扩展思考**
- 对比 for 循环：Stream 声明式、可链式、易并行（parallelStream 需注意线程安全）
- 面试加分：说明 groupingBy 的 downstream collector 灵活性

---

## Q6. 项目中使用了哪些设计模式？各举一例

**📝 参考回答**
- **模板方法**：MyBatis-Plus `ServiceImpl<M,T>` 提供通用 CRUD 模板
- **工厂**：Spring IoC 容器即工厂模式（BeanFactory 创建管理 Bean）
- **代理**：Spring AOP 用 JDK 动态代理/CGLIB 实现日志、事务切面
- **策略**：支付服务按支付方式选择不同策略
- **观察者**：RocketMQ 发布/订阅
- **单例**：Spring Bean 默认单例

**📍 溯源定位**
- 需求文档：第二章 2.3 核心知识（反射、动态代理）+ 第六章 6.5 AOP
- 代码位置：`mall-exercise/src/main/java/itcast/cloud/mall/exercise/reflection/DataPermissionProxy.java`

**🔗 扩展思考**
- 设计模式是解决问题的思路而非框架，注意"过度设计"反模式
- 沾沾自喜的加分：模板方法在框架中的体现（如 Spring `JdbcTemplate`）

---

## Q7. 手写的参数校验框架（注解 + 反射）是怎么实现的？

**📝 参考回答**
- 定义 `@NotNull`、`@Length` 等自定义注解，标记在实体字段
- 通过反射获取对象全部字段遍历
- 检查字段是否有校验注解 → 执行校验逻辑（非空/长度）
- 失败抛出带详细信息的异常——即 Spring Validation 的简化版

**📍 溯源定位**
- 需求文档：第二章 2.3.3 注解 + 2.3.4 反射机制
- 代码位置：`mall-exercise/src/main/java/itcast/cloud/mall/exercise/reflection/ValidationFramework.java`

**🔗 扩展思考**
- 对比 Spring `@Valid` + `@NotBlank`：手写框架灵活但功能有限
- 生产环境用成熟框架，手写了解原理即可

---

## Q8. 迷你 IoC 容器怎么实现 Bean 的依赖注入？

**📝 参考回答**
- 扫描指定包下标注 `@MyComponent` 的类
- 反射实例化并存入单例缓存 Map
- 遍历 Bean，查找标 `@MyAutowired` 的字段
- 反射获取字段类型从缓存 Map 取对应 Bean
- `field.set(bean, dependencyBean)` 完成注入

**📍 溯源定位**
- 需求文档：第二章 2.4 自定义注解 + 2.5 反射技术
- 代码位置：`spring-ioc-mini/src/main`（迷你 IoC 容器模块）

**🔗 扩展思考**
- 三种注入方式对比：字段注入（简洁）/ Setter（可改）/ 构造器（Spring 官方推荐，不可变+可测性）
- 面试常问：Spring 单例 Bean 在多线程下如何保证安全

---

## Q9. AOP 动态代理怎么实现？JDK 动态代理 vs CGLIB 有什么区别？

**📝 参考回答**
- **JDK 动态代理**：代理对象和目标对象实现相同接口，`Proxy.newProxyInstance()` 创建，只能代理接口
- **CGLIB**：通过继承目标类生成子类作为代理，可代理普通类
- Spring Boot 默认：类实现接口→JDK 代理；未实现接口→CGLIB
- `spring.aop.proxy-target-class=true` 强制 CGLIB

**📍 溯源定位**
- 需求文档：第二章 2.6 AOP 切面增强 + 第五章 5.4 AOP 实现登录日志
- 代码位置：`mall-exercise/src/main/java/itcast/cloud/mall/exercise/reflection/DataPermissionProxy.java`

**🔗 扩展思考**
- JDK 动态代理要求实现接口——这就是"面向接口编程"的工程动因
- 动态代理本质是"运行时生成字节码"，CGLIB 用 ASM 库直接操作字节码

---

## Q10. 反射实现动态 SQL 构建器？相比 MyBatis 动态 SQL 的优劣？

**📝 参考回答**
- 反射读取实体类 `@TableName`、`@TableField` 注解 → 拼接 INSERT/UPDATE/SELECT
- **优势**：免 XML 配置，适合简单场景
- **劣势**：复杂 SQL（多表关联/子查询）难以实现，性能低于预编译 XML
- 项目生产实际用 MyBatis-Plus `QueryWrapper`/`LambdaQueryWrapper`，手写版仅作练习

**📍 溯源定位**
- 需求文档：第二章 2.5 反射机制实战
- 代码位置：`mall-exercise/src/main/java/itcast/cloud/mall/exercise/reflection/DynamicSqlBuilder.java`

**🔗 扩展思考**
- `#{}` 预编译 vs `${}` 拼接是 SQL 注入的分水岭
- LambdaQueryWrapper 底层也是反射 + Lambda 元编程

---

## Q11. Java 创建多线程有几种方式？项目用了哪些？

**📝 参考回答**
- 继承 Thread；实现 Runnable；实现 Callable + FutureTask（有返回值可抛异常）；线程池
- 项目：`ThreadPoolExecutor` 自定义线程池、Spring `@Async`
- ElasticJob 每个分片任务在独立线程执行——多线程典型应用

**📍 溯源定位**
- 需求文档：第二章 2.3.1 多线程
- 代码位置：mall-scheduler-service 任务执行

**🔗 扩展思考**
- 阿里巴巴手册强制：线程必须由线程池提供，禁止自行 new Thread
- 线程池参数（核心数/队列/拒绝策略）是高频考题

---

## Q12. BeanConverter 的反射实现与 MapStruct 有什么区别？

**📝 参考回答**
- 手写版：遍历源 getter → 目标 setter → 反射拷贝
- **MapStruct**：编译期生成映射代码，运行时无反射损耗
- MapStruct 有类型转换、默认值、嵌套对象映射
- 手写版性能低但灵活；项目生产用 `JsonUtils.toList(toJson(src), Target.class)` 转换

**📍 溯源定位**
- 需求文档：第二章 反射实战
- 代码位置：`mall-exercise/src/main/java/itcast/cloud/mall/exercise/reflection/BeanConverter.java`
- 关键实现：Entity↔DTO 转换用 JSON 序列化方式

**🔗 扩展思考**
- 大规模转换推荐 MapStruct（性能+类型安全）
- 面试补充：BeanUtils.copyProperties 的浅拷贝陷阱

---

## Q13. Lambda 表达式和函数式接口体现在哪些地方？

**📝 参考回答**
- Stream API 的 map/filter/collect/forEach
- 自定义函数式接口回调：`BatchDataProcessor` 批量处理
- RocketMQ `Function<Input, Output>` 编程模型
- Comparator 排序、线程池 Runnable
- 本质：函数式接口匿名实现类的简化写法

**📍 溯源定位**
- 需求文档：第一章 1.5.1 知识点讲解 — Lambda 表达式
- 代码位置：`mall-exercise/src/main/java/itcast/cloud/mall/exercise/collection/BatchDataProcessor.java`

**🔗 扩展思考**
- `@FunctionalInterface` 只允许一个抽象方法（default/static 不算）
- 函数式编程让数据管道更声明式、可读性更强

---

## Q14. 项目用贫血模型还是充血模型？为什么？

**📝 参考回答**
- 项目用**贫血模型**：实体只含属性和 getter/setter，业务逻辑在 Service
- 原因：单一职责（实体管数据结构，Service 管业务）、事务边界清晰、易于单元测试
- 与 Spring Boot + MyBatis-Plus 组合天然契合
- 充血模型适合 DDD 复杂业务（如金融结算）

**📍 溯源定位**
- 需求文档：第三章 3.2.1 业务领域模型 — Entity/DTO/VO
- 关键实现：entity 包与 service/impl 包拆分

**🔗 扩展思考**
- 面试延伸：DDD 的聚合根（Aggregate Root）用充血模型承载业务规则

---

## Q15. 泛型在项目中怎么用的？请举例

**📝 参考回答**
- `Result<T>` 通用返回体，T 为任意 DTO
- `ServiceImpl<M extends BaseMapper<T>, T>` 泛型约束（M 必须继承 Mapper）
- `Page<T>` 分页对象
- `JsonUtils.toList(json, Class<T>)` 按类型反序列化
- 意义：编译期类型检查，省掉强制转换

**📍 溯源定位**
- 需求文档：第一章 1.5.1 知识点讲解 — 泛型（Generic）
- 代码位置：`mall-common/src/main/java/itcast/cloud/mall/common/vo/Result.java`

**🔗 扩展思考**
- PECS 原则：`? extends T` 读，`? super T` 写
- 泛型擦除与桥方法（bridge method）是深入考点

---

## Q16. Jackson/FastJSON2 的 @JSONField 怎么用？

**📝 参考回答**
- `@JSONField(name="xxx")`：指定 JSON 字段名（驼峰 ↔ 下划线）
- `@JSONField(format="yyyyMMdd")`：日期格式化
- `@JSONField(serialize=false)`：序列化排除（如密码）
- `@JSONField(ordinal=N)`：控制字段顺序
- 项目封装 `JsonUtils` 统一 JSON 操作

**📍 溯源定位**
- 需求文档：第四章 4.4.4 JSON 转换工具
- 代码位置：`mall-common/src/main/java/itcast/cloud/mall/common/util/JsonUtils.java`

**🔗 扩展思考**
- Spring Boot 默认 Jackson，项目用 FastJSON2，注意保持一致性
- 序列化性能对比：FastJSON2 > Jackson > Gson（同资料非绝对）

---

## Q17. QueryWrapper 与 LambdaQueryWrapper 区别？为什么推荐后者？

**📝 参考回答**
- QueryWrapper 字符串指定字段（`eq("name", 张三)`），字段名错编译期不报错
- LambdaQueryWrapper 方法引用（`eq(User::getName, x)`），编译期类型安全、IDE 补全、字段改名自动重构
- 项目统一使用 Lambda 版本

**📍 溯源定位**
- 需求文档：第四章 4.3.5 通用 Mapper 接口 + 4.4.2 条件构造器
- 代码位置：`mall-services/mall-product-service/.../service/impl/BrandServiceImpl.java`

**🔗 扩展思考**
- 硬编码字符串字段名是 bad smell
- MP 3.5+ 还提供 LambdaUpdateWrapper 链式更新

---

## Q18. @TableField 自动填充功能怎么配置的？

**📝 参考回答**
- `@TableField(fill = FieldFill.INSERT)` → createTime
- `@TableField(fill = FieldFill.INSERT_UPDATE)` → updateTime
- 实现 `MetaObjectHandler` 重写 `insertFill` / `updateFill` 方法统一 set 时间
- 好处：业务代码不用手动赋值、统一防遗漏

**📍 溯源定位**
- 需求文档：第四章 4.3.3 实体类注解 + 4.3.4 自动填充
- 关键实现：MetaObjectHandler 配置类

**🔗 扩展思考**
- 自动填充还可用于操作人 operator 字段，统一审计
- 注意：更新时必须 WHERE 主键，避免全表 update 触发填充

---

## Q19. 逻辑删除怎么实现？物理删除 vs 逻辑删除适用场景？

**📝 参考回答**
- `deleted` 字段加 `@TableLogic` + 全局配置 `logic-delete-field`
- MP 执行 delete 自动转 UPDATE set deleted=1；查询自动拼 deleted=0
- **逻辑删除适用**：需数据恢复/审计追溯（订单、用户）
- **物理删除适用**：临时数据、日志、可丢弃数据

**📍 溯源定位**
- 需求文档：第四章 4.3.4 自动填充与逻辑删除
- 关键实现：实体类 @TableLogic + application.yml 全局配置

**🔗 扩展思考**
- 逻辑删除缺点：唯一约束冲突、查询多过滤条件、数据膨胀
- 海量数据建议定时物理清理已逻辑删数据

---

## Q20. 自定义代码生成器怎么做的？为什么用代码生成器？

**📝 参考回答**
- 用 MyBatis-Plus AutoGenerator：数据库配置 + 全局配置 + 包配置 + 策略配置
- 生成 Entity/Mapper/Service/Controller 基础骨架
- 好处：避免重复 CRUD、代码风格一致、快速起项目

**📍 溯源定位**
- 需求文档：第四章 4.2 项目架构 + 第五章 5.2.2 创建项目（代码生成器）
- 代码位置：`mall-ai/code-generate/src/main/java/itcast/cloud/CodeGenerator.java`

**🔗 扩展思考**
- 生成的是模板代码，复杂业务仍要手写，勿过度依赖

---

## Q21. 统一 Result 返回体怎么设计？为什么这么设计？

**📝 参考回答**
- `Result<T>`：code + msg + data + success
- 静态工厂：`success(data)` / `fail(msg)` / `error(code,msg)`
- 好处：前后端契约统一、错误结构化、泛型类型灵活

**📍 溯源定位**
- 需求文档：第四章 4.5.3 统一返回值
- 代码位置：`mall-common/src/main/java/itcast/cloud/mall/common/vo/Result.java`

**🔗 扩展思考**
- 对比纯 RESTful：Result 模式适合后端渲染，RESTful 适合纯前后端分离
- 状态码规范应与 HTTP 语义对齐（200/400/401/500）

---

## Q22. 测试用例怎么写的？用了哪些测试框架？

**📝 参考回答**
- JUnit 5 + Spring Boot Test：`@SpringBootTest` 启动容器、`@Autowired` 注入 Service
- 覆盖：Mapper 层（`SkuInfoMapperTest`）、Service 层（`ProductServiceImplTest`）
- 断言 `Assertions`，测试正常/边界/异常
- 4.3.6 单元测试章节有完整 Demo

**📍 溯源定位**
- 需求文档：第四章 4.3.6 单元测试
- 代码位置：`mall-services/mall-product-service/src/test/java/.../service/impl/ProductServiceImplTest.java`

**🔗 扩展思考**
- TDD：先写测试再写实现，驱动接口设计
- 单元测试 + CI 自动化回归是工程质量底线

---

## Q23. Knife4j 接口文档怎么集成？有什么好处？

**📝 参考回答**
- 引入 `knife4j-openapi3-jakarta-spring-boot-starter`
- 配置 Knife4jConfig + Controller 标注 `@Tag` / `@Operation`
- Gateway 配置路由聚合，所有微服务文档统一入口 `doc.html`
- 好处：代码即文档、在线调试、多服务聚合

**📍 溯源定位**
- 需求文档：第四章 4.5.1 Knife4j 接口文档
- 代码位置：`mall-services/mall-order-service/.../config/Knife4jConfig.java` + Gateway application.yml

**🔗 扩展思考**
- 对比 Swagger UI：Knife4j 更符合国内习惯，增强功能多

---

## Q24. 数据脱敏怎么实现？为什么需要脱敏？

**📝 参考回答**
- DTO 层定义 `@Sensitive` 注解 + 自定义序列化器，输出前中段替换 `*`
- 或 Service 返回前调用脱敏工具（如 138****1234）
- 原因：保护隐私（《个人信息保护法》）、防泄露、测试环境也需脱敏

**📍 溯源定位**
- 需求文档：第五章 5.5.1 数据安全设计
- 关键实现：序列化层拦截

**🔗 扩展思考**
- 存储层存完整数据，展示层才脱敏——分层脱敏原则

---

## Q25. 为什么用 Druid 连接池？相比 HikariCP 有什么优势？

**📝 参考回答**
- Druid 优势：内置监控页面（SQL/慢查询/连接池状态）、SQL 注入防火墙、丰富的连接池参数、密码加密、SQL 日志
- 纯性能场景 HikariCP 更快，但 Druid 的监控排查能力对生产更有价值
- 项目配置：maxActive / minIdle / maxWait / testWhileIdle 等

**📍 溯源定位**
- 需求文档：第三章 3.1.2 创建项目（父工程 pom.xml 配置）
- 代码位置：`mall-services/pom.xml`（druid-spring-boot-starter 依赖）

**🔗 扩展思考**
- 生产建议开启慢 SQL 监控 + 防火墙
- 面试对比：HikariCP 快在字节码精简与并发优化