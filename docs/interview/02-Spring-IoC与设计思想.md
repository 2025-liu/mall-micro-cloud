# Spring IoC与设计思想——实训项目面试题精讲

> 本文档基于实训项目"迷你Spring IoC容器"及商城项目中的Spring配置实践，深度剖析Spring IoC容器的核心原理与设计思想。内容涵盖基础概念、进阶原理与高级扩展三个层次，适合作为面试准备与知识体系梳理的参考资料。

---

## 一、基础篇

### 1.1 IoC与DI的区别与联系是什么？请结合手写IoC容器源码说明。

**考察点：** 对控制反转和依赖注入本质的理解，是否能从源码层面说明二者的关系。

**参考答案：**

**IoC（Inversion of Control，控制反转）** 是一种设计思想，指将对象的创建权、生命周期管理权从应用程序代码反转到容器（框架）手中。传统开发中，对象由开发者通过 `new` 关键字主动创建；IoC 思想下，对象由容器统一创建和管理，开发者只需声明依赖关系。

**DI（Dependency Injection，依赖注入）** 是 IoC 的具体实现方式。容器在创建对象后，自动将依赖的对象注入到目标对象中，无需开发者手动组装。

**二者的关系：** IoC 是设计思想，DI 是实现手段。没有 DI，IoC 就沦为空谈；没有 IoC，DI 也失去了存在的意义。

**结合手写IoC容器源码分析（`MiniSpringContext.java`）：**

```java
// 容器初始化流程
private void refresh() {
    // 1. 包扫描 —— 发现所有@Component注解的类
    beanScanner.scan(basePackage);
    // 2. 初始化Bean工厂 —— 注册Bean定义
    beanFactory.init(beanScanner.getBeanDefinitionMap());
    // 3. 创建单例Bean —— IoC：容器负责创建对象
    beanFactory.createSingletonBeans();
    // 4. 创建AOP代理Bean —— 增强处理
    beanFactory.createAopProxyBean();
    // 5. 创建原始Bean并完成依赖注入 —— DI：容器负责注入依赖
    beanFactory.createOriginalBean();
}
```

从源码可清晰看到：

| 阶段 | 体现的思想 | 说明 |
|------|-----------|------|
| 包扫描+Bean定义注册 | IoC基础 | 容器发现并注册Bean的元信息，接管控制权 |
| 创建单例Bean | IoC | 容器通过反射实例化对象，开发者不再`new` |
| 依赖注入（`@Autowired`处理） | DI | 遍历字段，找到`@Autowired`注解，按类型从容器中获取依赖并注入 |

**核心结论：** IoC 解决的是"谁来做"的问题——容器替开发者做对象的创建和管理；DI 解决的是"怎么做"的问题——通过字段注入、构造器注入等方式将依赖传递进去。二者是同一枚硬币的两面。

---

### 1.2 Bean有哪几种配置方式？各有什么优缺点？

**考察点：** 对Spring多种配置方式的理解，能否根据场景选择合适的配置方式。

**参考答案：**

Spring 提供了三种主要的 Bean 配置方式，并且在演进过程中逐步优化：

#### 方式一：XML 配置（传统方式）

```xml
<beans>
    <bean id="userService" class="com.example.UserServiceImpl">
        <property name="userDao" ref="userDao"/>
    </bean>
    <bean id="userDao" class="com.example.UserDaoImpl"/>
</beans>
```

**优点：** 零耦合，Bean的配置信息集中管理，修改时无需重新编译；适合大型项目中的基础架构配置。

**缺点：** 配置繁琐，XML 文件庞大，可读性差；类型安全性差，运行时才能发现错误。

#### 方式二：注解配置（主流方式）

```java
@Component  // 声明为Bean
public class UserServiceImpl implements UserService {
    @Autowired  // 依赖注入
    private UserDao userDao;
}
```

**优点：** 简洁直观，类型安全，开发效率高；与类定义在一起，便于维护。

**缺点：** 配置分散在各个类中，不易全局概览；Bean的定义和业务逻辑耦合。

#### 方式三：Java Config 配置（推荐方式）

```java
@Configuration
public class AppConfig {
    @Bean
    public UserService userService() {
        return new UserServiceImpl(userDao());
    }
    @Bean
    public UserDao userDao() {
        return new UserDaoImpl();
    }
}
```

**优点：** 类型安全，编译期即检查；支持复杂初始化逻辑（条件判断、循环、调用其他方法）；IDE 友好，支持重构。

**缺点：** 需要额外的配置类（不过这不算是真正的缺点）。

**结合项目实践：**

在手写 IoC 容器中，我们实现了**注解方式**（`@Component` + `@Autowired` + `@Scope`）。在商城项目中，`MyBatisPlusConfig` 和 `WebConfig` 使用的是**Java Config 方式**（`@Configuration` + `@Bean`），而 `JwtUtil` 使用的是**注解方式**（`@Component` + `@Value`注入配置）。

**实际项目中的最佳实践：**

| 场景 | 推荐方式 | 原因 |
|------|---------|------|
| 第三方库集成 | Java Config | 无法修改源码，需要`@Bean`手动创建 |
| 业务Service/Dao | 注解 | 简单高效，类型安全 |
| 基础框架配置 | Java Config | 需要复杂的初始化逻辑和条件判断 |
| 遗留系统或需要统一管理 | XML | 集中配置，便于运维 |

---

### 1.3 @Autowired 与 @Resource 的区别是什么？

**考察点：** 对Spring依赖注入注解的深入理解，包括装配策略、来源、适用场景。

**参考答案：**

`@Autowired` 和 `@Resource` 都是用于依赖注入的注解，但它们在来源、装配策略、适用范围等方面有显著差异：

| 对比维度 | @Autowired | @Resource |
|---------|-----------|-----------|
| **来源** | Spring 框架定义（`org.springframework.beans.factory.annotation.Autowired`） | JSR-250 规范（`javax.annotation.Resource` / `jakarta.annotation.Resource`） |
| **装配策略** | 默认按 **byType**（类型）装配 | 默认按 **byName**（名称）装配 |
| **查找方式** | 先按类型查找，若存在多个同类型Bean，再按名称匹配 | 先按名称查找，若找不到再按类型查找 |
| **required属性** | 支持 `required=false` 表示非必需注入 | 不支持 |
| **组合注解** | 可与 `@Qualifier` 配合指定具体Bean名称 | 直接通过 `name` 属性指定Bean名称 |
| **适用范围** | 字段、构造器、方法、参数 | 字段、方法（不支持构造器） |

**示例对比：**

```java
// @Autowired + @Qualifier
@Autowired
@Qualifier("userServiceImpl")
private UserService userService;

// @Resource 等效写法
@Resource(name = "userServiceImpl")
private UserService userService;
```

**特别注意：** `@Resource` 在没有指定 `name` 的情况下，若字段名与Bean名不匹配，会退化为按类型查找，此时若存在多个同类型Bean会抛出异常。而 `@Autowired` 默认按类型装配，若存在多个同类型Bean，则需要配合 `@Primary` 或 `@Qualifier` 解决。

**在手写IoC容器中，我们只实现了 `@Autowired` 按类型注入：**

```java
// BeanFactory.java 中依赖注入的核心逻辑
if (field.isAnnotationPresent(Autowired.class)) {
    field.setAccessible(true);
    // 按类型获取依赖Bean
    Object dependBean = getBeanByType(field.getType());
    field.set(instance, dependBean);
}
```

---

### 1.4 @Component 与 @Bean 的区别是什么？

**考察点：** 对两种声明Bean方式的理解，能否根据场景选择正确的声明方式。

**参考答案：**

`@Component` 和 `@Bean` 都是向Spring容器注册Bean的机制，但它们在作用对象、使用场景、控制权等方面有本质区别：

| 对比维度 | @Component | @Bean |
|---------|-----------|-------|
| **作用对象** | 类（Class）级别 | 方法（Method）级别 |
| **使用方式** | 标注在类上，Spring自动扫描并注册 | 标注在`@Configuration`类的`@Bean`方法上，手动创建并注册 |
| **控制权** | 容器完全控制实例化过程（通过反射） | 开发者手动控制实例化过程（通过`new`） |
| **适用场景** | 自己编写的业务类（Service、Dao、Controller） | 第三方库类、需要复杂初始化逻辑的Bean |
| **方法调用** | 不支持 | 支持在方法中写复杂的初始化逻辑 |
| **组合能力** | 被`@Service`、`@Repository`、`@Controller`等组合注解包含 | 单一注解，功能聚焦 |

**代码示例对比：**

```java
// @Component 方式 —— 标注在类上
@Component
public class JwtUtil {
    // 容器自动扫描并实例化
    @Value("${jwt.secret-key:MDk4ZjZiY2Q0NjIxZDM3M2NhZGU0ZTgzMjYyN2I0ZjY")
    private String secretKey;
    // ...
}

// @Bean 方式 —— 标注在方法上
@Configuration
public class MyBatisPlusConfig {
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        // 手动创建，可以添加复杂逻辑
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor());  // 分页
        interceptor.addInnerInterceptor(new IllegalSQLInnerInterceptor());  // 非法SQL拦截
        return interceptor;
    }
}
```

**在手写IoC容器中，我们实现了 `@Component` 扫描注册机制：**

```java
// BeanScanner.java 中的扫描逻辑
if (clazz.isAnnotationPresent(Component.class)) {
    registerBeanDefinition(clazz);  // 注册为BeanDefinition
}
```

**选择建议：** 面对自己编写的类，用 `@Component` 及其衍生注解（`@Service`、`@Repository` 等）；面对第三方库、需要复杂初始化的场景，用 `@Configuration` + `@Bean`。二者各司其职，实践中常常配合使用。

---

## 二、进阶篇

### 2.1 请详细描述Spring Bean的生命周期。

**考察点：** 对Bean生命周期的完整理解，包括各个阶段触发的回调接口，是否能说清楚从Bean定义到销毁的全过程。

**参考答案：**

Spring Bean 的生命周期是指 Bean 从在容器中创建到销毁的完整过程，大致可以分为四个阶段：**实例化 → 属性赋值 → 初始化 → 销毁**。但细化到 Spring 容器内部，有更详细的步骤。

**完整生命周期（约12个关键步骤）：**

```
Bean定义注册 → 实例化 → 属性赋值 → Aware接口回调 → BeanPostProcessor前置处理
→ 初始化方法执行 → BeanPostProcessor后置处理 → 就绪可用 → 销毁
```

**详细步骤拆解：**

| 阶段 | 步骤 | 说明 | 关键接口/方法 |
|------|------|------|--------------|
| **1. 元数据** | Bean定义注册 | 解析XML/注解/Java Config，生成`BeanDefinition` | `BeanDefinitionRegistry` |
| **2. 实例化** | 反射创建实例 | 通过构造器反射创建Bean的原始对象 | `InstantiationAwareBeanPostProcessor` |
| **3. 属性赋值** | 注入依赖 | 填充属性，执行`@Autowired`、`@Resource`、`@Value` | `InstantiationAwareBeanPostProcessor.postProcessProperties()` |
| **4. Aware回调** | 感知容器 | 让Bean获取容器资源 | `BeanNameAware`、`BeanFactoryAware`、`ApplicationContextAware` |
| **5. 前置处理** | BeanPostProcessor前置 | 初始化前执行增强逻辑 | `BeanPostProcessor.postProcessBeforeInitialization()` |
| **6. 初始化** | 执行初始化方法 | 调用`@PostConstruct`或`InitializingBean`或自定义`init-method` | `@PostConstruct`、`InitializingBean.afterPropertiesSet()`、`init-method` |
| **7. 后置处理** | BeanPostProcessor后置 | 初始化后执行增强逻辑（AOP代理在此创建） | `BeanPostProcessor.postProcessAfterInitialization()` |
| **8. 就绪** | Bean可使用 | 放入单例缓存池，对外提供服务 | `singletonObjects` |
| **9. 销毁** | 执行销毁方法 | 容器关闭时执行 | `@PreDestroy`、`DisposableBean.destroy()`、`destroy-method` |

**AOP代理创建的关键时机：** 在 `BeanPostProcessor.postProcessAfterInitialization()` 阶段，`AbstractAutoProxyCreator` 会检查Bean是否需要被代理，如果需要则返回代理对象而非原始对象。这就是为什么AOP在IoC之后、但在Bean完全就绪之前完成。

**结合手写IoC容器源码分析：**

我们的手写容器简化了生命周期，但核心流程对应关系清晰：

```java
// MiniSpringContext.refresh()
private void refresh() {
    beanScanner.scan(basePackage);              // 步骤1：Bean定义注册
    beanFactory.init(beanScanner.getBeanDefinitionMap());
    beanFactory.createSingletonBeans();          // 步骤2：实例化
    beanFactory.createAopProxyBean();            // 步骤7对应：AOP代理创建
    beanFactory.createOriginalBean();            // 步骤3：属性赋值(依赖注入)
}
```

**注意：** 我们的手写容器将AOP代理创建放在依赖注入之前，这与Spring的默认顺序（AOP在`postProcessAfterInitialization`阶段，即属性赋值之后）不同。这是简化设计的结果，在实际Spring中，属性赋值完成后才进行AOP代理增强。

---

### 2.2 什么是循环依赖？Spring是如何通过三级缓存解决的？

**考察点：** 对循环依赖问题的理解深度，三级缓存的设计原理，以及为什么二级缓存不够。

**参考答案：**

**循环依赖的概念：**

循环依赖是指两个或多个Bean之间相互引用，形成闭环。例如：

```java
@Component
public class A {
    @Autowired
    private B b;
}

@Component
public class B {
    @Autowired
    private A a;
}
```

当容器创建A时发现需要B，去创建B时发现需要A，形成死循环。

**Spring的三级缓存：**

Spring 通过三级缓存来解决**单例**作用域下的**setter注入**循环依赖问题（构造器注入无法解决，因为构造器在实例化阶段就需要依赖）。

```java
// DefaultSingletonBeanRegistry 中的三级缓存
Map<String, Object> singletonObjects;              // 一级缓存：完整Bean（成品）
Map<String, Object> earlySingletonObjects;         // 二级缓存：早期Bean（半成品，未完成属性赋值）
Map<String, ObjectFactory<?>> singletonFactories;  // 三级缓存：Bean工厂（存的是ObjectFactory，用于生成代理对象）
```

**解决流程图示（以A→B→A为例）：**

```
1. 创建A：实例化A → 放入三级缓存（singletonFactories） → 开始属性赋值
2. 发现需要B：去创建B
3. 创建B：实例化B → 放入三级缓存 → 开始属性赋值
4. 发现需要A：从缓存中找A
   - 一级缓存：没有（A还没创建完）
   - 二级缓存：没有（A还没暴露早期引用）
   - 三级缓存：找到A的ObjectFactory → 调用getObject() → 得到早期暴露的A（可能是代理对象）
   → 放入二级缓存（earlySingletonObjects），删除三级缓存
5. B拿到A的引用，完成属性赋值 → B创建完成 → B放入一级缓存
6. 回到A：B已完成注入，A继续完成属性赋值 → A放入一级缓存
```

**为什么需要三级缓存而不是二级？**

关键原因在于 **AOP代理**。如果只需要解决循环依赖，二级缓存就足够了。但三级缓存的存在是为了处理**被代理的Bean**在循环依赖中的情况。

假设A需要被AOP代理，正常流程是在`BeanPostProcessor.postProcessAfterInitialization()`阶段创建代理对象。但如果A在创建过程中被B引用（循环依赖），此时A还未到`postProcessAfterInitialization()`阶段。如果只有二级缓存，B拿到的是A的原始对象，后续A的代理对象创建后，B引用的依然是原始对象，导致AOP失效。

三级缓存通过`ObjectFactory`来解决：

```java
// 三级缓存存储的是ObjectFactory，不是直接的对象
// 这个ObjectFactory内部的getObject()调用的是
// AbstractAutowireCapableBeanFactory.getEarlyBeanReference()
// 该方法会检查是否需要提前生成代理对象
```

如果A需要被代理，`getEarlyBeanReference()` 会提前创建代理对象并返回；如果不需要代理，直接返回原始对象。这样无论A是否被代理，B拿到的都是"对"的对象。

**一句话总结：** 一级缓存存成品，二级缓存存半成品，三级缓存存工厂（为了提前暴露代理对象）。

**手写IoC容器的局限性：** 我们的手写容器没有实现三级缓存，因此不支持循环依赖。A的创建完全依赖B，B的创建完全依赖A，会导致死循环或空指针异常。

---

### 2.3 Bean的作用域有哪些？结合@Scope注解和代理模式说明。

**考察点：** 对作用域的理解，以及作用域与代理模式配合使用的场景。

**参考答案：**

**Bean的作用域：**

| 作用域 | 说明 | 适用场景 |
|-------|------|---------|
| **singleton**（默认） | 整个容器只有一个实例 | 无状态Bean（Service、Dao、工具类） |
| **prototype** | 每次获取都创建一个新实例 | 有状态Bean（如每个用户独立的购物车） |
| **request** | 每个HTTP请求创建一个实例，仅Web环境可用 | 请求级别的数据封装 |
| **session** | 每个HTTP Session创建一个实例，仅Web环境可用 | 用户登录信息、购物车 |
| **application** | 每个ServletContext创建一个实例，仅Web环境可用 | 全局配置数据 |
| **websocket** | 每个WebSocket连接创建一个实例 | WebSocket会话管理 |

**在手写IoC容器中的实现：**

```java
// Scope.java 注解定义
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Scope {
    String value() default "singleton";  // 默认单例
}

// BeanDefinition.java 解析作用域
if (beanClass.isAnnotationPresent(Scope.class)) {
    this.scope = beanClass.getAnnotation(Scope.class).value();
}

public boolean isSingleton() {
    return "singleton".equals(scope);
}

// BeanFactory.createSingletonBeans() 只创建单例Bean
if (beanDefinition.isSingleton() && !singletonObjects.containsKey(beanName)) {
    Object beanInstance = beanDefinition.getBeanClass().getDeclaredConstructor().newInstance();
    singletonObjects.put(beanName, beanInstance);
}
```

**作用域与代理模式：**

当一个 **singleton** 作用域的Bean注入了一个 **prototype** 作用域的Bean时，会出现问题：singleton Bean只在初始化时注入一次 prototype Bean，之后每次调用都使用同一个 prototype 实例，失去了"每次获取一个新实例"的语义。

**解决方案：** 使用 **代理模式**（`@Scope` 的 `proxyMode` 属性）。

```java
@Component
@Scope(value = "prototype", proxyMode = ScopedProxyMode.TARGET_CLASS)
public class ShoppingCart {
    // 每个用户独立的购物车
}

@Component
public class OrderService {
    @Autowired
    private ShoppingCart shoppingCart;  // 实际注入的是代理对象
}
```

**代理原理：**

- `ScopedProxyMode.INTERFACES`：使用JDK动态代理，生成接口的代理对象
- `ScopedProxyMode.TARGET_CLASS`：使用CGLIB代理，生成类代理对象

代理对象作为"替身"注入到目标Bean中，每次调用代理对象的方法时，代理对象会从容器中重新获取真正的Bean实例，从而保证每次获取的都是新的prototype实例。

**在我们的手写IoC容器中，`AopProxyFactory` 也是通过JDK动态代理来生成代理对象的：**

```java
// AspectHandler 实现了 InvocationHandler
public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
    aspect.before();           // 前置增强
    Object result = method.invoke(target, args);  // 执行原始方法
    aspect.after();            // 后置增强
    return result;
}

// 创建JDK动态代理
public Object getProxy() {
    return Proxy.newProxyInstance(
        target.getClass().getClassLoader(),
        target.getClass().getInterfaces(),
        this
    );
}
```

---

### 2.4 @Configuration 注解为什么使用CGLIB代理？如果不加该注解会怎样？

**考察点：** 对`@Configuration`底层原理的理解，对CGLIB代理机制和Full/Lite模式的认识。

**参考答案：**

**背景：** 在Spring中，`@Configuration` 和 `@Bean` 配合使用，用于在Java Config类中声明Bean。

```java
@Configuration
public class AppConfig {
    @Bean
    public A a() {
        return new A(b());  // 直接调用另一个@Bean方法
    }
    @Bean
    public B b() {
        return new B();
    }
}
```

**CGLIB代理的作用：**

Spring 在解析 `@Configuration` 类时，会使用 CGLIB 为该类创建一个代理子类。这个代理的核心作用是**确保 `@Bean` 方法返回的单例Bean是同一个实例**。

当 `a()` 方法内部调用 `b()` 方法时，代理对象会拦截这个调用，不是真的去执行 `b()` 方法，而是从容器中获取已经创建好的 `b` 单例Bean。这正是CGLIB代理做的事情：

```java
// 代理逻辑伪代码
public class AppConfig$$EnhancerByCGLIB extends AppConfig {
    @Override
    public B b() {
        // 不是直接调用super.b()，而是从容器获取
        if (singleObjects.containsKey("b")) {
            return singletonObjects.get("b");  // 返回已有的单例
        }
        return super.b();  // 第一次调用，创建并注册
    }
}
```

**@Configuration 的 Full 模式和 Lite 模式：**

| 模式 | 注解 | 特性 | 行为 |
|------|------|------|------|
| **Full模式** | `@Configuration` | CGLIB代理 | `@Bean`方法内部调用其他`@Bean`方法时，从容器获取单例 |
| **Lite模式** | `@Component` / 普通类 | 无代理 | `@Bean`方法内部调用其他`@Bean`方法时，每次都是真实的new调用 |

**不添加 @Configuration 会怎样？**

```java
// Lite模式：没有@Configuration
@Component  // 或者完全不加任何注解，仅靠@ComponentScan扫描
public class AppConfig {
    @Bean
    public A a() {
        return new A(b());  // 这里每次调用b()都会new一个新的B实例
    }
    @Bean
    public B b() {
        return new B();
    }
}
```

在Lite模式下，`a()` 方法中调用 `b()` 不会经过容器拦截，而是直接调用原始方法。如果 `b` 是单例作用域，但每次 `a()` 调用 `b()` 都会创建一个新的 `B` 实例，导致 `A` 持有的 `B` 不是容器中的单例，破坏了单例语义。

**结论：** 如果 `@Bean` 方法之间没有相互调用，`@Configuration` 不是必须的，Lite模式足够。但如果 `@Bean` 方法之间存在调用关系，且希望保持单例语义，就必须使用 `@Configuration`（Full模式）。

---

### 2.5 Spring Boot 自动配置的原理是什么？

**考察点：** 对Spring Boot自动配置机制的理解，是否能说清楚`@SpringBootApplication`、`@EnableAutoConfiguration`、`spring.factories`的协作关系。

**参考答案：**

Spring Boot 的核心价值在于"约定大于配置"，自动配置是其最核心的功能。自动配置的原理可以概括为：**通过 `@EnableAutoConfiguration` 注解，加载 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 文件中配置的自动配置类，按条件判断是否生效，最终完成Bean的自动注册。**

**原理拆解（三层）：**

#### 第一层：入口注解

`@SpringBootApplication` 是一个组合注解：

```java
@SpringBootConfiguration
@EnableAutoConfiguration    // 自动配置的核心注解
@ComponentScan             // 包扫描
public @interface SpringBootApplication {}
```

#### 第二层：自动配置的加载机制

`@EnableAutoConfiguration` 通过 `@Import(AutoConfigurationImportSelector.class)` 导入一个 `ImportSelector` 实现类。`AutoConfigurationImportSelector` 的核心逻辑：

```java
// 1. 从类路径加载 META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
// 2. 读取文件中所有自动配置类的全限定名
// 3. 经过 @Conditional 条件过滤
// 4. 将符合条件的自动配置类注册到容器
```

配置文件中列出了所有自动配置类，例如：

```
org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration
org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration
org.springframework.boot.autoconfigure.mybatis.MybatisAutoConfiguration
```

#### 第三层：条件装配

每个自动配置类上都标注了 `@Conditional` 系列注解，用于控制是否生效：

```java
@Configuration
@ConditionalOnClass(DataSource.class)         // 类路径存在DataSource才生效
@ConditionalOnMissingBean(DataSource.class)   // 容器中没有DataSource才生效
@EnableConfigurationProperties(DataSourceProperties.class)  // 绑定配置属性
public class DataSourceAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    public DataSource dataSource() {
        // 创建数据源
    }
}
```

**结合商城项目中的配置说明：**

我们的项目中虽然没有显式写自动配置类，但通过 `@Configuration` 类实现了类似的效果：

```java
// MyBatisPlusConfig.java —— 类似自动配置的思想
@Configuration
public class MyBatisPlusConfig {
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
        interceptor.addInnerInterceptor(new IllegalSQLInnerInterceptor());
        return interceptor;
    }
}
```

如果这个配置类放在一个独立的 jar 包中，并在 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 中注册，就实现了自定义的自动配置——这就是Spring Boot Starter的原理。

**自动配置的优势：** 开发者只需要引入依赖（如 `spring-boot-starter-web`），框架自动判断需要哪些配置，无需手动编写大量样板代码。

---

## 三、高级篇

### 3.1 请描述手写IoC容器的设计思路，说明核心模块的分工与协作。

**考察点：** 对IoC容器整体架构的理解，是否具备系统设计能力，能否从宏观角度描述容器的工作原理。

**参考答案：**

**整体架构设计：**

手写IoC容器采用**分层架构 + 单例模式**设计，核心分为四个模块：

```
┌─────────────────────────────────────────────────────────┐
│                    MiniSpringContext                      │  ← 入口层：对外暴露getBean接口
│                    (单例模式)                             │     内部调用refresh()驱动初始化
├─────────────────────────────────────────────────────────┤
│  ┌──────────────┐  ┌──────────────────────────────────┐ │
│  │ BeanScanner   │  │          BeanFactory              │  │  ← 核心层
│  │ (包扫描器)     │  │    (Bean工厂，单例模式)             │ │
│  │              │  │  ┌─────────────────────────────┐ │ │
│  │ scan()       │  │  │ singletonObjects(单例缓存池)  │ │ │  ← 数据层
│  │ scanClass()  │  │  │ beanDefinitionMap(定义映射)  │ │ │
│  │              │  │  └─────────────────────────────┘ │ │
│  └──────────────┘  │  createSingletonBeans()          │ │
│                     │  createAopProxyBean()            │ │
│                     │  createOriginalBean()            │ │
│                     │  getBeanByType()/getBean()       │ │
│                     └──────────────────────────────────┘ │
├─────────────────────────────────────────────────────────┤
│  ┌──────────────┐  ┌──────────────────────────────────┐ │
│  │ AopProxyFactory│  │     AspectHandler               │ │  ← 扩展层
│  │ (AOP代理工厂)   │  │  (JDK动态代理调用处理器)         │ │
│  └──────────────┘  └──────────────────────────────────┘ │
└─────────────────────────────────────────────────────────┘
```

**核心模块分工与协作：**

| 模块 | 类名 | 职责 | 关键方法 |
|------|------|------|---------|
| **入口层** | `MiniSpringContext` | 容器入口，单例模式，编排初始化流程 | `getInstance()`、`refresh()`、`getBean()` |
| **扫描层** | `BeanScanner` | 扫描指定包路径，识别`@Component`注解，生成`BeanDefinition` | `scan()`、`scanClass()`、`registerBeanDefinition()` |
| **工厂层** | `BeanFactory` | 管理Bean实例，完成依赖注入，维护单例缓存 | `createSingletonBeans()`、`createOriginalBean()`、`getBeanByType()` |
| **代理层** | `AopProxyFactory` + `AspectHandler` | 创建JDK动态代理，实现AOP增强 | `createProxy()`、`invoke()`、`getProxy()` |

**容器初始化流程（`refresh()`方法）：**

```
1. BeanScanner.scan(basePackage)
   ↓
   扫描包下所有.class文件，识别@Component注解，注册BeanDefinition
   ↓
2. BeanFactory.init(beanDefinitionMap)
   ↓
   初始化工厂，获取Bean定义映射
   ↓
3. BeanFactory.createSingletonBeans()
   ↓
   遍历BeanDefinition，通过反射实例化单例Bean，放入单例缓存池
   ↓
4. BeanFactory.createAopProxyBean()
   ↓
   检查@Aspect注解，为切面类创建JDK动态代理，替换缓存池中的对象
   ↓
5. BeanFactory.createOriginalBean()
   ↓
   再次实例化Bean，处理@Autowired注解，按类型注入依赖，放入单例缓存池
```

**设计亮点：**

1. **单例模式贯穿始终：** `MiniSpringContext`、`BeanFactory`、`AopProxyFactory` 都是单例，确保容器全局唯一
2. **分层解耦：** 扫描、工厂、代理各司其职，职责清晰
3. **ConcurrentHashMap保证并发安全：** 单例缓存池使用 `ConcurrentHashMap`，支持多线程环境
4. **双重检查锁：** `MiniSpringContext.getInstance()` 使用双重检查锁 + `synchronized`，保证线程安全的同时兼顾性能

**设计可改进之处：**

1. 缺少三级缓存，不支持循环依赖
2. 未区分 `BeanPostProcessor` 阶段，AOP创建在属性注入之前
3. 只支持 `@Autowired` 字段注入，未实现构造器注入和setter注入
4. 未实现 `@Configuration` 和 `@Bean` 注解支持
5. 未实现prototype作用域的管理

---

### 3.2 如何设计一个自定义Spring Boot Starter？

**考察点：** 对Spring Boot Starter机制的理解，是否具备组件化封装和自动配置的设计能力。

**参考答案：**

**Starter的本质：** 一个自动配置模块，当引入Starter依赖时，自动配置相应的Bean，开发者无需手动配置。

**设计步骤（以"日志记录Starter"为例）：**

#### 第一步：创建项目结构

```
log-starter/
├── pom.xml
├── src/main/java/com/example/log/
│   ├── annotation/
│   │   └── EnableLog.java          // 开关注解
│   ├── aspect/
│   │   └── LogAspect.java          // 切面实现
│   ├── properties/
│   │   └── LogProperties.java      // 配置属性类
│   └── config/
│       └── LogAutoConfiguration.java  // 自动配置类
└── src/main/resources/
    └── META-INF/
        └── spring/
            └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

#### 第二步：核心代码实现

**配置属性类：** 绑定`application.yml`中的配置前缀

```java
@ConfigurationProperties(prefix = "log")
public class LogProperties {
    private boolean enabled = true;  // 默认开启
    private String level = "INFO";   // 日志级别
    // getter/setter
}
```

**自动配置类：** 条件装配

```java
@Configuration
@ConditionalOnClass(LogAspect.class)
@EnableConfigurationProperties(LogProperties.class)
public class LogAutoConfiguration {

    @Bean
    @ConditionalOnProperty(name = "log.enabled", havingValue = "true", matchIfMissing = true)
    public LogAspect logAspect(LogProperties properties) {
        return new LogAspect(properties.getLevel());
    }
}
```

**注册自动配置类：** 在 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 中注册

```
com.example.log.config.LogAutoConfiguration
```

#### 第三步：使用方式

```yaml
# application.yml
log:
  enabled: true
  level: DEBUG
```

引入依赖后，自动配置生效，`LogAspect` 自动注入容器。

**结合商城项目分析：**

我们的商城项目中，`GlobalResponseAdvice` 和 `GlobalExceptionHandler` 就属于一种"内部Starter"：

```java
// GlobalResponseAdvice.java —— 统一响应封装
@ControllerAdvice
public class GlobalResponseAdvice implements ResponseBodyAdvice<Object> {
    @Override
    public Object beforeBodyWrite(Object body, ...) {
        // 自动将返回结果包装为Result.success(body)
        return Result.success(body);
    }
}

// GlobalExceptionHandler.java —— 统一异常处理
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    public Result<?> businessException(BusinessException e, ...) {
        return Result.fail(e.getCode(), e.getMessage());
    }
}
```

如果将这些公共组件抽取到独立的Starter中，其他微服务只需引入依赖即可获得统一的响应封装和异常处理能力，无需每个服务重复编写。

---

### 3.3 @Conditional 条件装配的原理是什么？有哪些常用注解？

**考察点：** 对条件装配机制的深入理解，对Spring Boot自动配置按需加载的核心原理的掌握。

**参考答案：**

**`@Conditional` 是 Spring 4 引入的注解，用于在满足特定条件时才注册Bean或配置类。它是Spring Boot自动配置"按需生效"的核心机制。**

**核心原理：**

`@Conditional` 注解需要配合 `Condition` 接口使用：

```java
// 自定义条件
public class OnClassCondition implements Condition {
    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        try {
            Class.forName("com.example.SomeClass");
            return true;  // 类存在，条件满足
        } catch (ClassNotFoundException e) {
            return false; // 类不存在，条件不满足
        }
    }
}

// 使用条件
@Configuration
@Conditional(OnClassCondition.class)
public class SomeAutoConfiguration {
    // 只有SomeClass在类路径上时，该配置才生效
}
```

**Spring Boot 提供的常用 @Conditional 衍生注解：**

| 注解 | 功能 | 使用场景 |
|------|------|---------|
| `@ConditionalOnClass` | 类路径存在指定类时生效 | 判断依赖是否存在 |
| `@ConditionalOnMissingClass` | 类路径不存在指定类时生效 | 反向判断 |
| `@ConditionalOnBean` | 容器中存在指定Bean时生效 | 依赖已有配置 |
| `@ConditionalOnMissingBean` | 容器中不存在指定Bean时生效 | 避免重复注册 |
| `@ConditionalOnProperty` | 配置文件中存在指定属性值时生效 | 开关控制 |
| `@ConditionalOnExpression` | SpEL表达式结果为true时生效 | 复杂条件判断 |
| `@ConditionalOnWebApplication` | 当前是Web应用时生效 | Web环境判断 |
| `@ConditionalOnResource` | 类路径存在指定资源文件时生效 | 资源文件判断 |
| `@ConditionalOnJava` | Java版本满足条件时生效 | 版本兼容性判断 |
| `@ConditionalOnSingleCandidate` | 容器中指定类型只有一个候选Bean时生效 | 唯一性判断 |

**典型应用场景（以MyBatis自动配置为例）：**

```java
@Configuration
@ConditionalOnClass({SqlSessionFactory.class, SqlSessionFactoryBean.class})
// 类路径有MyBatis相关类才生效
@ConditionalOnSingleCandidate(DataSource.class)
// 容器中有且仅有一个DataSource时才生效
@EnableConfigurationProperties(MybatisProperties.class)
// 绑定mybatis配置前缀
public class MybatisAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean  // 用户没有自定义时才注册
    public SqlSessionFactory sqlSessionFactory(DataSource dataSource) {
        // 创建SqlSessionFactory
    }
}
```

**结合手写IoC容器的启示：**

我们的手写容器中的条件判断虽然简单，但也体现了"条件装配"的思想：

```java
// BeanFactory.createSingletonBeans() 中
if (beanDefinition.isSingleton() && !singletonObjects.containsKey(beanName)) {
    // 条件：是单例 且 未注册
    singletonObjects.put(beanName, beanInstance);
}
```

在实际项目中，`@ConditionalOnMissingBean` 是非常常用的，它允许用户自定义Bean覆盖自动配置的默认Bean，体现了"约定优于配置，但配置可覆盖"的设计哲学。

---

### 3.4 ImportSelector 和 ImportBeanDefinitionRegistrar 的作用与区别是什么？

**考察点：** 对Spring高级扩展机制的理解，是否能在实际项目中灵活运用`@Import`的高级用法。

**参考答案：**

`ImportSelector` 和 `ImportBeanDefinitionRegistrar` 都是 `@Import` 注解的扩展点，用于在Spring容器中注册Bean，但它们的实现方式和适用场景有明显区别。

**@Import 的三种使用方式：**

| 方式 | 示例 | 说明 |
|------|------|------|
| 直接导入配置类 | `@Import(MyConfig.class)` | 导入一个`@Configuration`类 |
| 导入ImportSelector | `@Import(MySelector.class)` | 动态选择要导入的配置类 |
| 导入ImportBeanDefinitionRegistrar | `@Import(MyRegistrar.class)` | 手动注册BeanDefinition |

#### ImportSelector 详解

`ImportSelector` 是一个接口，用于**批量、动态地选择需要导入的配置类**：

```java
public interface ImportSelector {
    String[] selectImports(AnnotationMetadata importingClassMetadata);
}
```

**典型应用：Spring Boot 自动配置的核心机制**

```java
// @EnableAutoConfiguration 的核心
@Import(AutoConfigurationImportSelector.class)
public @interface EnableAutoConfiguration {}

// AutoConfigurationImportSelector 实现了 ImportSelector
public class AutoConfigurationImportSelector implements ImportSelector {
    @Override
    public String[] selectImports(AnnotationMetadata metadata) {
        // 从 META-INF/spring/... 文件中读取所有自动配置类的全限定名
        List<String> configurations = getConfigurations();
        // 经过 @Conditional 过滤
        return configurations.toArray(new String[0]);
    }
}
```

**适用场景：** 批量导入大量配置类，需要根据条件动态决定导入哪些配置类。

#### ImportBeanDefinitionRegistrar 详解

`ImportBeanDefinitionRegistrar` 是一个接口，用于**直接注册BeanDefinition到容器**，比 `ImportSelector` 更灵活：

```java
public interface ImportBeanDefinitionRegistrar {
    void registerBeanDefinitions(
        AnnotationMetadata importingClassMetadata,
        BeanDefinitionRegistry registry
    );
}
```

**典型应用场景：**

```java
public class MyBeanRegistrar implements ImportBeanDefinitionRegistrar {
    @Override
    public void registerBeanDefinitions(AnnotationMetadata metadata, BeanDefinitionRegistry registry) {
        // 可以完全手动构建BeanDefinition
        GenericBeanDefinition bd = new GenericBeanDefinition();
        bd.setBeanClass(UserServiceImpl.class);
        bd.getPropertyValues().add("name", "张三");
        // 注册到容器
        registry.registerBeanDefinition("userService", bd);
    }
}

// 使用时
@Configuration
@Import(MyBeanRegistrar.class)
public class AppConfig {}
```

**适用场景：** 需要更精细地控制BeanDefinition的注册，例如设置属性值、构造参数、作用域等，或者需要注册多个Bean且之间有复杂的逻辑关系。

#### 二者对比

| 对比维度 | ImportSelector | ImportBeanDefinitionRegistrar |
|---------|---------------|------------------------------|
| **返回值** | 返回`String[]`（配置类全限定名） | 无返回值，直接操作`BeanDefinitionRegistry` |
| **控制粒度** | 粗粒度，以配置类为单位 | 细粒度，可以直接操作BeanDefinition |
| **灵活性** | 较低，只能选择要导入的类 | 高，可以设置属性、构造参数、作用域等 |
| **典型应用** | Spring Boot自动配置 | MyBatis的`@MapperScan`实现 |
| **执行时机** | 稍早，在配置类解析阶段 | 稍晚，在BeanDefinition注册阶段 |

**结合手写IoC容器的关联：**

我们的手写容器虽然没有实现 `@Import` 机制，但 `BeanScanner` 的 `registerBeanDefinition()` 方法本质上是类似 `ImportBeanDefinitionRegistrar` 的简化版——手动创建 `BeanDefinition` 并注册到容器：

```java
// BeanScanner.registerBeanDefinition() —— 类似于ImportBeanDefinitionRegistrar
private void registerBeanDefinition(Class<?> clazz) {
    Component component = clazz.getAnnotation(Component.class);
    String beanName = component.value().isEmpty()
        ? Character.toLowerCase(clazz.getSimpleName().charAt(0)) + clazz.getSimpleName().substring(1)
        : component.value();
    beanName = beanName.endsWith("Impl") ? beanName.substring(0, beanName.length() - 4) : beanName;

    BeanDefinition beanDefinition = new BeanDefinition(beanName, clazz);
    beanDefinitionMap.put(beanName, beanDefinition);
}
```

**面试拓展：** 如果面试官追问"如何自己实现一个 `@EnableXXX` 注解"，答案就是：编写一个 `@Import` 注解，导入 `ImportSelector` 或 `ImportBeanDefinitionRegistrar` 的实现类，在实现类中定义要注册的Bean。

---

## 附录：项目源码映射表

| 面试题知识点 | 对应源码文件 | 关键代码行 |
|-------------|-------------|-----------|
| IoC容器初始化流程 | `MiniSpringContext.java` | `refresh()` 方法 |
| 单例模式（容器/工厂） | `MiniSpringContext.java` | `getInstance()` 双重检查锁 |
| 包扫描+Bean注册 | `BeanScanner.java` | `scan()` / `registerBeanDefinition()` |
| Bean定义元信息 | `BeanDefinition.java` | `isSingleton()` |
| 单例Bean创建 | `BeanFactory.java` | `createSingletonBeans()` |
| 依赖注入(@Autowired) | `BeanFactory.java` | `createOriginalBean()` |
| 按类型/名称获取Bean | `BeanFactory.java` | `getBeanByType()` / `getBean()` |
| AOP代理创建 | `AopProxyFactory.java` | `createProxy()` |
| JDK动态代理 | `AspectHandler.java` | `invoke()` / `getProxy()` |
| 切面定义 | `BaseAspect.java` + `Log.java` | `before()` / `after()` |
| @Configuration + @Bean | `MyBatisPlusConfig.java` | `@Bean`方法 |
| @Configuration + WebMvcConfigurer | `WebConfig.java` | `addInterceptors()` |
| @Component + @Value | `JwtUtil.java` | `@Value`字段注入 |
| @ControllerAdvice | `GlobalResponseAdvice.java` | `beforeBodyWrite()` |
| @RestControllerAdvice | `GlobalExceptionHandler.java` | `@ExceptionHandler` |
| 自定义注解 | `@Aspect`、`@Autowired`、`@Component`、`@Scope`、`@Login4j` | 注解定义 |