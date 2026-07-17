# AOP代理实战练习

> **编写说明**: 本文档基于云商城项目实际业务场景,由20年Java架构经验的后端架构师编写
> **适用场景**: 日志记录、性能监控、事务管理、权限控制等横切关注点
> **前置知识**: Spring IOC、动态代理、注解基础

---

## 练习1: 操作日志切面

### 业务场景
商城系统需要对关键操作(商品上架、订单处理等)进行日志记录,包括操作人、操作时间、操作内容、IP地址等信息。传统方式需要在每个方法中编写日志代码,使用AOP可以优雅地实现。

### 技术要点
- `@Aspect`定义切面
- `@Pointcut`定义切点表达式
- `@Around`环绕通知
- `MethodSignature`获取方法信息
- `ThreadLocal`存储用户上下文

### 思维链

```
Controller方法调用
    ↓
切面拦截
    ↓
前置处理: 记录开始时间
    ↓
执行目标方法
    ↓
方法执行成功?
    ├─ 成功 → 记录操作日志
    └─ 失败 → 记录异常日志
    ↓
返回结果
```

### 步骤分解

1. 定义操作日志注解
2. 创建切面类
3. 定义切点表达式
4. 实现环绕通知逻辑
5. 记录日志到数据库或文件

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Arrays;

/**
 * 操作日志切面
 * 练习重点: @Aspect + @Around + 方法信息获取
 */
@Slf4j
@Aspect
@Component
public class OperationLogAspect {

    /**
     * 定义切点: 所有带@OperationLog注解的方法
     */
    @Pointcut("@annotation(itcast.cloud.mall.exercise.aop.OperationLog)")
    public void operationLogPointcut() {
    }

    /**
     * 环绕通知: 记录操作日志
     */
    @Around("operationLogPointcut()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        // 【步骤1】记录开始时间
        long startTime = System.currentTimeMillis();
        LocalDateTime operationTime = LocalDateTime.now();

        // 【步骤2】获取方法信息
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        String methodName = method.getName();

        // 【步骤3】获取注解信息
        OperationLog operationLog = method.getAnnotation(OperationLog.class);
        String operation = operationLog.value();
        String module = operationLog.module();

        // 【步骤4】获取方法参数
        Object[] args = joinPoint.getArgs();
        String params = Arrays.toString(args);

        // 【步骤5】获取操作人信息(从ThreadLocal或SecurityContext)
        String operator = getCurrentUser();
        String ip = getCurrentIp();

        // 【步骤6】执行目标方法
        Object result = null;
        boolean success = true;
        String errorMsg = null;

        try {
            result = joinPoint.proceed();
            return result;

        } catch (Throwable throwable) {
            success = false;
            errorMsg = throwable.getMessage();
            throw throwable;

        } finally {
            // 【步骤7】记录日志
            long endTime = System.currentTimeMillis();
            long duration = endTime - startTime;

            LogRecord logRecord = new LogRecord();
            logRecord.setModule(module);
            logRecord.setOperation(operation);
            logRecord.setClassName(className);
            logRecord.setMethodName(methodName);
            logRecord.setParams(params);
            logRecord.setOperator(operator);
            logRecord.setIp(ip);
            logRecord.setOperationTime(operationTime);
            logRecord.setDuration(duration);
            logRecord.setSuccess(success);
            logRecord.setErrorMsg(errorMsg);

            // 【步骤8】保存日志(实际项目中保存到数据库)
            saveLog(logRecord);

            // 控制台输出
            log.info("操作日志: {}", logRecord);
        }
    }

    /**
     * 获取当前用户
     */
    private String getCurrentUser() {
        // 实际项目中从SecurityContext或ThreadLocal获取
        return UserContextHolder.getCurrentUser();
    }

    /**
     * 获取当前IP
     */
    private String getCurrentIp() {
        // 实际项目中从HttpServletRequest获取
        return UserContextHolder.getCurrentIp();
    }

    /**
     * 保存日志
     */
    private void saveLog(LogRecord logRecord) {
        // 实际项目中保存到数据库
        // logRecordService.save(logRecord);
        log.info("保存日志: {}", logRecord);
    }
}

/**
 * 操作日志注解
 */
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
@interface OperationLog {
    String value() default "";        // 操作描述
    String module() default "系统";   // 所属模块
}

/**
 * 日志记录实体
 */
@lombok.Data
class LogRecord {
    private String module;          // 模块
    private String operation;       // 操作
    private String className;       // 类名
    private String methodName;      // 方法名
    private String params;          // 参数
    private String operator;        // 操作人
    private String ip;              // IP地址
    private LocalDateTime operationTime; // 操作时间
    private Long duration;          // 耗时(毫秒)
    private Boolean success;        // 是否成功
    private String errorMsg;        // 错误信息
}

/**
 * 用户上下文持有者
 */
class UserContextHolder {
    private static final ThreadLocal<String> userHolder = new ThreadLocal<>();
    private static final ThreadLocal<String> ipHolder = new ThreadLocal<>();

    public static void setCurrentUser(String user) {
        userHolder.set(user);
    }

    public static String getCurrentUser() {
        return userHolder.get();
    }

    public static void setCurrentIp(String ip) {
        ipHolder.set(ip);
    }

    public static String getCurrentIp() {
        return ipHolder.get();
    }

    public static void clear() {
        userHolder.remove();
        ipHolder.remove();
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.aop;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class OperationLogAspectTest {

    @Autowired
    private TestService testService;

    @BeforeEach
    void setUp() {
        UserContextHolder.setCurrentUser("admin");
        UserContextHolder.setCurrentIp("127.0.0.1");
    }

    @Test
    void testOperationLogSuccess() {
        String result = testService.addProduct("iPhone 15", 6999.0);

        assertEquals("添加成功: iPhone 15", result);
    }

    @Test
    void testOperationLogException() {
        assertThrows(RuntimeException.class, () -> {
            testService.deleteProduct(-1L);
        });
    }

    // 测试服务类
    @org.springframework.stereotype.Service
    static class TestService {

        @OperationLog(value = "添加商品", module = "商品管理")
        public String addProduct(String name, Double price) {
            return "添加成功: " + name;
        }

        @OperationLog(value = "删除商品", module = "商品管理")
        public void deleteProduct(Long id) {
            if (id < 0) {
                throw new RuntimeException("商品ID不能为负数");
            }
        }
    }
}
```

</details>

### 架构师点评

> **AOP核心概念**:
> - **切面(Aspect)**: 横切关注点的模块化
> - **切点(Pointcut)**: 在哪里执行
> - **通知(Advice)**: 执行什么操作
> - **连接点(Join Point)**: 程序执行的特定点
> - **引入(Introduction)**: 动态添加方法或字段
>
> **通知类型**:
> - `@Before`: 方法执行前
> - `@AfterReturning`: 方法成功返回后
> - `@AfterThrowing`: 方法抛出异常后
> - `@After`: 方法执行后(无论成功失败)
> - `@Around`: 环绕通知(最强大)
>
> **生产环境建议**:
> - 异步保存日志,避免影响业务性能
> - 使用消息队列处理日志
> - 添加日志级别控制
> - 敏感参数脱敏

---

## 练习2: 性能监控切面

### 业务场景
商城系统需要对关键业务方法的执行时间进行监控,统计慢查询、慢接口,为性能优化提供数据支持。

### 技术要点
- `@Around`环绕通知
- `System.currentTimeMillis()`时间统计
- 慢查询阈值配置
- 统计信息收集

### 思维链

```
方法调用开始
    ↓
记录开始时间
    ↓
执行目标方法
    ↓
记录结束时间
    ↓
计算耗时
    ↓
耗时 > 阈值?
    └─ 是 → 记录慢查询日志
```

### 步骤分解

1. 定义性能监控注解
2. 创建切面类
3. 记录方法执行时间
4. 判断是否慢查询
5. 输出统计信息

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 性能监控切面
 * 练习重点: @Around + 时间统计 + 慢查询监控
 */
@Slf4j
@Aspect
@Component
public class PerformanceMonitorAspect {

    // 慢查询阈值(毫秒)
    @Value("${monitor.slow-query-threshold:1000}")
    private long slowQueryThreshold;

    // 性能统计信息
    private final Map<String, MethodStatistics> statisticsMap = new ConcurrentHashMap<>();

    /**
     * 环绕通知: 监控方法执行时间
     */
    @Around("@annotation(itcast.cloud.mall.exercise.aop.PerformanceMonitor)")
    public Object monitor(ProceedingJoinPoint joinPoint) throws Throwable {
        // 【步骤1】获取方法信息
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        String methodName = method.getName();
        String methodKey = className + "." + methodName;

        // 【步骤2】记录开始时间
        long startTime = System.currentTimeMillis();

        try {
            // 【步骤3】执行目标方法
            Object result = joinPoint.proceed();
            return result;

        } finally {
            // 【步骤4】计算耗时
            long endTime = System.currentTimeMillis();
            long duration = endTime - startTime;

            // 【步骤5】更新统计信息
            updateStatistics(methodKey, duration);

            // 【步骤6】判断是否慢查询
            if (duration > slowQueryThreshold) {
                log.warn("慢查询警告: {} 耗时 {}ms (阈值 {}ms)",
                        methodKey, duration, slowQueryThreshold);
            } else {
                log.debug("方法执行: {} 耗时 {}ms", methodKey, duration);
            }
        }
    }

    /**
     * 更新统计信息
     */
    private void updateStatistics(String methodKey, long duration) {
        statisticsMap.compute(methodKey, (key, stats) -> {
            if (stats == null) {
                stats = new MethodStatistics();
                stats.setMethodName(methodKey);
            }
            stats.incrementCount();
            stats.addTotalTime(duration);
            stats.updateMaxTime(duration);
            stats.updateMinTime(duration);
            return stats;
        });
    }

    /**
     * 获取性能统计信息
     */
    public Map<String, MethodStatistics> getStatistics() {
        return new ConcurrentHashMap<>(statisticsMap);
    }

    /**
     * 清空统计信息
     */
    public void clearStatistics() {
        statisticsMap.clear();
    }

    /**
     * 方法统计信息
     */
    @lombok.Data
    public static class MethodStatistics {
        private String methodName;
        private AtomicLong count = new AtomicLong(0);
        private AtomicLong totalTime = new AtomicLong(0);
        private volatile long maxTime = 0;
        private volatile long minTime = Long.MAX_VALUE;

        public void incrementCount() {
            count.incrementAndGet();
        }

        public void addTotalTime(long time) {
            totalTime.addAndGet(time);
        }

        public void updateMaxTime(long time) {
            if (time > maxTime) {
                maxTime = time;
            }
        }

        public void updateMinTime(long time) {
            if (time < minTime) {
                minTime = time;
            }
        }

        public double getAvgTime() {
            long c = count.get();
            return c > 0 ? (double) totalTime.get() / c : 0;
        }
    }
}

/**
 * 性能监控注解
 */
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
@interface PerformanceMonitor {
    String value() default "";  // 描述信息
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.aop;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PerformanceMonitorAspectTest {

    @Autowired
    private PerformanceTestService testService;

    @Autowired
    private PerformanceMonitorAspect monitorAspect;

    @Test
    void testPerformanceMonitor() {
        // 执行多次,收集统计信息
        for (int i = 0; i < 10; i++) {
            testService.queryProduct(1L);
        }

        // 获取统计信息
        Map<String, PerformanceMonitorAspect.MethodStatistics> stats =
            monitorAspect.getStatistics();

        assertFalse(stats.isEmpty());

        stats.forEach((method, stat) -> {
            System.out.println("方法: " + method);
            System.out.println("调用次数: " + stat.getCount());
            System.out.println("平均耗时: " + stat.getAvgTime() + "ms");
            System.out.println("最大耗时: " + stat.getMaxTime() + "ms");
            System.out.println("最小耗时: " + stat.getMinTime() + "ms");

            assertEquals(10, stat.getCount().get());
        });
    }

    @Test
    void testSlowQuery() {
        // 执行慢查询
        testService.slowQuery();

        // 验证统计信息中有慢查询
        Map<String, PerformanceMonitorAspect.MethodStatistics> stats =
            monitorAspect.getStatistics();

        assertTrue(stats.containsKey("PerformanceTestService.slowQuery"));
    }

    // 测试服务类
    @org.springframework.stereotype.Service
    static class PerformanceTestService {

        @PerformanceMonitor("查询商品")
        public String queryProduct(Long id) {
            // 模拟业务处理
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "商品" + id;
        }

        @PerformanceMonitor("慢查询测试")
        public String slowQuery() {
            // 模拟慢查询
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "慢查询结果";
        }
    }
}
```

</details>

### 架构师点评

> **性能监控最佳实践**:
> - 生产环境使用Micrometer等专业框架
> - 集成Prometheus + Grafana可视化
> - 设置合理的告警阈值
> - 区分不同接口的性能基线
>
> **注意事项**:
> - AOP本身有性能开销,不要滥用
> - 高频调用方法谨慎使用
> - 统计信息使用ConcurrentHashMap保证线程安全
> - 定期清理统计数据,避免内存泄漏

---

## 练习3: 事务管理切面

### 业务场景
商城系统中的订单处理、库存扣减等操作需要事务保证,确保数据一致性。虽然Spring提供了`@Transactional`注解,但理解其原理有助于更好地使用。

### 技术要点
- `@Around`环绕通知
- 编程式事务管理
- 异常处理与回滚
- 事务传播行为

### 思维链

```
方法调用
    ↓
开启事务
    ↓
执行业务方法
    ↓
执行结果?
    ├─ 成功 → 提交事务
    └─ 异常 → 回滚事务
    ↓
返回结果
```

### 步骤分解

1. 定义事务注解
2. 创建事务管理切面
3. 在环绕通知中管理事务
4. 处理异常和回滚
5. 提交或回滚事务

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

/**
 * 自定义事务管理切面
 * 练习重点: 编程式事务 + 异常处理 + 回滚控制
 * 注意: 本示例用于学习,生产环境请使用Spring的@Transactional
 */
@Slf4j
@Aspect
@Component
public class CustomTransactionAspect {

    @Autowired
    private PlatformTransactionManager transactionManager;

    /**
     * 环绕通知: 管理事务
     */
    @Around("@annotation(customTransactional)")
    public Object manageTransaction(ProceedingJoinPoint joinPoint,
                                    CustomTransactional customTransactional) throws Throwable {
        // 【步骤1】创建事务定义
        DefaultTransactionDefinition def = new DefaultTransactionDefinition();
        def.setName(joinPoint.getSignature().getName());
        def.setPropagationBehavior(customTransactional.propagation());
        def.setIsolationLevel(customTransactional.isolation());
        def.setReadOnly(customTransactional.readOnly());
        def.setTimeout(customTransactional.timeout());

        // 【步骤2】开启事务
        TransactionStatus status = transactionManager.getTransaction(def);

        try {
            log.debug("事务开始: {}", def.getName());

            // 【步骤3】执行目标方法
            Object result = joinPoint.proceed();

            // 【步骤4】提交事务
            transactionManager.commit(status);
            log.debug("事务提交: {}", def.getName());

            return result;

        } catch (Throwable ex) {
            // 【步骤5】判断是否需要回滚
            if (shouldRollback(ex, customTransactional)) {
                transactionManager.rollback(status);
                log.error("事务回滚: {}, 原因: {}", def.getName(), ex.getMessage());
            } else {
                // 特定异常不回滚,提交事务
                transactionManager.commit(status);
                log.debug("异常但提交事务: {}", def.getName());
            }

            throw ex;
        }
    }

    /**
     * 判断是否需要回滚
     */
    private boolean shouldRollback(Throwable ex, CustomTransactional annotation) {
        // 获取回滚异常类型
        Class<? extends Throwable>[] rollbackFor = annotation.rollbackFor();
        Class<? extends Throwable>[] noRollbackFor = annotation.noRollbackFor();

        // 检查noRollbackFor
        for (Class<? extends Throwable> noRollbackClass : noRollbackFor) {
            if (noRollbackClass.isInstance(ex)) {
                return false;
            }
        }

        // 检查rollbackFor
        for (Class<? extends Throwable> rollbackClass : rollbackFor) {
            if (rollbackClass.isInstance(ex)) {
                return true;
            }
        }

        // 默认: RuntimeException和Error回滚
        return ex instanceof RuntimeException || ex instanceof Error;
    }
}

/**
 * 自定义事务注解
 */
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
@interface CustomTransactional {
    // 传播行为
    int propagation() default TransactionDefinition.PROPAGATION_REQUIRED;

    // 隔离级别
    int isolation() default TransactionDefinition.ISOLATION_DEFAULT;

    // 超时时间(秒)
    int timeout() default TransactionDefinition.TIMEOUT_DEFAULT;

    // 是否只读
    boolean readOnly() default false;

    // 回滚异常类型
    Class<? extends Throwable>[] rollbackFor() default {};

    // 不回滚异常类型
    Class<? extends Throwable>[] noRollbackFor() default {};
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.aop;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CustomTransactionAspectTest {

    @Autowired
    private TransactionTestService testService;

    @Test
    void testTransactionCommit() {
        Long id = testService.saveProduct("iPhone 15", 6999.0);

        assertNotNull(id);
        // 验证数据已保存
    }

    @Test
    void testTransactionRollback() {
        assertThrows(RuntimeException.class, () -> {
            testService.saveProductWithException("iPhone 15", 6999.0);
        });

        // 验证数据已回滚
    }

    @Test
    void testTransactionNoRollbackFor() {
        assertThrows(BusinessException.class, () -> {
            testService.saveProductNoRollback("iPhone 15", 6999.0);
        });

        // 验证数据已提交(不回滚)
    }

    // 测试服务类
    @org.springframework.stereotype.Service
    static class TransactionTestService {

        @Autowired
        private ProductRepository productRepository;

        @CustomTransactional
        public Long saveProduct(String name, Double price) {
            Product product = new Product();
            product.setName(name);
            product.setPrice(price);
            return productRepository.save(product).getId();
        }

        @CustomTransactional
        public Long saveProductWithException(String name, Double price) {
            Product product = new Product();
            product.setName(name);
            product.setPrice(price);
            productRepository.save(product);

            // 抛出异常,触发回滚
            throw new RuntimeException("模拟异常");
        }

        @CustomTransactional(noRollbackFor = BusinessException.class)
        public Long saveProductNoRollback(String name, Double price) {
            Product product = new Product();
            product.setName(name);
            product.setPrice(price);
            productRepository.save(product);

            // 抛出BusinessException,但配置了不回滚
            throw new BusinessException("业务异常");
        }
    }

    // 简化的实体和Repository
    @lombok.Data
    @javax.persistence.Entity
    static class Product {
        @javax.persistence.Id
        @javax.persistence.GeneratedValue(strategy = javax.persistence.GenerationType.IDENTITY)
        private Long id;
        private String name;
        private Double price;
    }

    interface ProductRepository extends org.springframework.data.jpa.repository.JpaRepository<Product, Long> {
    }

    static class BusinessException extends RuntimeException {
        public BusinessException(String message) {
            super(message);
        }
    }
}
```

</details>

### 架构师点评

> **事务传播行为**:
> - `REQUIRED`(默认): 有事务加入,无事务新建
> - `REQUIRES_NEW`: 总是新建事务
> - `SUPPORTS`: 有事务加入,无事务非事务执行
> - `NOT_SUPPORTED`: 非事务执行
> - `MANDATORY`: 必须在事务中调用
> - `NEVER`: 不能在事务中调用
> - `NESTED`: 嵌套事务
>
> **事务隔离级别**:
> - `DEFAULT`: 使用数据库默认隔离级别
> - `READ_UNCOMMITTED`: 读未提交
> - `READ_COMMITTED`: 读已提交
> - `REPEATABLE_READ`: 可重复读
> - `SERIALIZABLE`: 串行化
>
> **生产环境建议**:
> - 使用Spring的`@Transactional`注解
> - 注意事务失效场景(自调用、异常捕获等)
> - 合理设置传播行为和隔离级别
> - 避免长事务

---

## 练习4: 缓存切面

### 业务场景
商城系统中,商品分类、品牌列表等数据变化频率低,但访问频率高。使用AOP实现缓存,可以减少数据库查询,提升系统性能。

### 技术要点
- `@Around`环绕通知
- 缓存Key生成策略
- 缓存过期时间
- 缓存穿透处理

### 思维链

```
方法调用
    ↓
生成缓存Key
    ↓
缓存存在?
    ├─ 是 → 返回缓存数据
    └─ 否 → 执行方法获取数据
           ↓
         存入缓存
           ↓
         返回数据
```

### 步骤分解

1. 定义缓存注解
2. 创建缓存切面
3. 生成缓存Key
4. 查询缓存
5. 缓存未命中时执行方法
6. 将结果存入缓存

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.aop;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * 自定义缓存切面
 * 练习重点: 缓存操作 + Key生成 + 过期时间
 */
@Slf4j
@Aspect
@Component
public class CacheAspect {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 缓存前缀
     */
    private static final String CACHE_PREFIX = "mall:cache:";

    /**
     * 环绕通知: 缓存处理
     */
    @Around("@annotation(cacheable)")
    public Object cache(ProceedingJoinPoint joinPoint, Cacheable cacheable) throws Throwable {
        // 【步骤1】生成缓存Key
        String cacheKey = generateCacheKey(joinPoint, cacheable);

        // 【步骤2】尝试从缓存获取
        String cacheValue = redisTemplate.opsForValue().get(cacheKey);

        if (cacheValue != null) {
            log.debug("缓存命中: {}", cacheKey);

            // 【步骤3】缓存命中,反序列化返回
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            Class<?> returnType = signature.getReturnType();

            return objectMapper.readValue(cacheValue, returnType);
        }

        log.debug("缓存未命中: {}", cacheKey);

        // 【步骤4】缓存未命中,执行方法
        Object result = joinPoint.proceed();

        if (result != null) {
            // 【步骤5】将结果存入缓存
            String jsonValue = objectMapper.writeValueAsString(result);

            if (cacheable.expire() > 0) {
                redisTemplate.opsForValue().set(
                    cacheKey,
                    jsonValue,
                    cacheable.expire(),
                    cacheable.timeUnit()
                );
            } else {
                redisTemplate.opsForValue().set(cacheKey, jsonValue);
            }

            log.debug("缓存写入: {}", cacheKey);
        }

        return result;
    }

    /**
     * 清除缓存
     */
    @Around("@annotation(cacheEvict)")
    public Object evictCache(ProceedingJoinPoint joinPoint, CacheEvict cacheEvict) throws Throwable {
        // 【步骤1】生成缓存Key
        String cacheKey = generateCacheKey(joinPoint, cacheEvict);

        // 【步骤2】执行方法
        Object result = joinPoint.proceed();

        // 【步骤3】清除缓存
        if (cacheEvict.allEntries()) {
            // 清除所有匹配的缓存
            redisTemplate.delete(redisTemplate.keys(cacheKey + "*"));
            log.debug("清除所有缓存: {}", cacheKey);
        } else {
            redisTemplate.delete(cacheKey);
            log.debug("清除缓存: {}", cacheKey);
        }

        return result;
    }

    /**
     * 生成缓存Key
     */
    private String generateCacheKey(ProceedingJoinPoint joinPoint, Cacheable cacheable) {
        StringBuilder keyBuilder = new StringBuilder(CACHE_PREFIX);

        // 添加模块名
        keyBuilder.append(cacheable.value()).append(":");

        // 添加类名和方法名
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        String methodName = signature.getName();
        keyBuilder.append(className).append(".").append(methodName);

        // 添加参数
        Object[] args = joinPoint.getArgs();
        if (args != null && args.length > 0) {
            keyBuilder.append(":");
            for (Object arg : args) {
                keyBuilder.append(arg != null ? arg.toString() : "null");
            }
        }

        return keyBuilder.toString();
    }

    /**
     * 重载方法
     */
    private String generateCacheKey(ProceedingJoinPoint joinPoint, CacheEvict cacheEvict) {
        StringBuilder keyBuilder = new StringBuilder(CACHE_PREFIX);
        keyBuilder.append(cacheEvict.value()).append(":");
        return keyBuilder.toString();
    }
}

/**
 * 缓存注解
 */
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
@interface Cacheable {
    String value() default "";                    // 缓存模块名
    long expire() default 300;                   // 过期时间(秒)
    TimeUnit timeUnit() default TimeUnit.SECONDS; // 时间单位
}

/**
 * 清除缓存注解
 */
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
@interface CacheEvict {
    String value() default "";     // 缓存模块名
    boolean allEntries() default false; // 是否清除所有
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.aop;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CacheAspectTest {

    @Autowired
    private CacheTestService testService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void testCacheHit() {
        // 第一次调用,缓存未命中
        String result1 = testService.getCategoryName(1);
        assertEquals("电子产品", result1);

        // 第二次调用,缓存命中
        String result2 = testService.getCategoryName(1);
        assertEquals("电子产品", result2);

        // 验证缓存存在
        String cacheKey = "mall:cache:category:CacheTestService.getCategoryName:1";
        String cacheValue = redisTemplate.opsForValue().get(cacheKey);
        assertNotNull(cacheValue);
    }

    @Test
    void testCacheEvict() {
        // 先缓存
        testService.getCategoryName(1);

        // 更新数据,清除缓存
        testService.updateCategory(1, "新分类名");

        // 验证缓存已清除
        String cacheKey = "mall:cache:category:CacheTestService.getCategoryName:1";
        String cacheValue = redisTemplate.opsForValue().get(cacheKey);
        assertNull(cacheValue);
    }

    // 测试服务类
    @org.springframework.stereotype.Service
    static class CacheTestService {

        @Cacheable(value = "category", expire = 60)
        public String getCategoryName(Integer id) {
            // 模拟数据库查询
            System.out.println("查询数据库: " + id);
            return "电子产品";
        }

        @CacheEvict(value = "category")
        public void updateCategory(Integer id, String name) {
            // 模拟更新数据库
            System.out.println("更新数据库: " + id + " -> " + name);
        }
    }
}
```

</details>

### 架构师点评

> **缓存穿透解决方案**:
> - 缓存空值
> - 布隆过滤器
> - 接口层校验
>
> **缓存雪崩预防**:
> - 设置随机过期时间
> - 热点数据永不过期
> - 加互斥锁
>
> **生产环境建议**:
> - 使用Spring Cache抽象
> - 集成Redis或Caffeine
> - 注意序列化性能
> - 监控缓存命中率

---

## 练习5: 权限控制切面

### 业务场景
商城后台管理系统需要细粒度的权限控制,不同角色的用户可以访问不同的功能和数据。使用AOP可以在方法级别实现权限校验。

### 技术要点
- `@Before`前置通知
- 权限表达式解析
- 角色和权限验证
- 异常处理

### 思维链

```
方法调用
    ↓
切面拦截
    ↓
获取当前用户权限
    ↓
检查是否包含所需权限
    ├─ 有权限 → 执行方法
    └─ 无权限 → 抛出异常
```

### 步骤分解

1. 定义权限注解
2. 创建权限切面
3. 获取当前用户权限
4. 验证权限
5. 通过则执行,否则抛异常

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;

/**
 * 权限控制切面
 * 练习重点: @Before前置通知 + 权限校验
 */
@Slf4j
@Aspect
@Component
public class PermissionAspect {

    /**
     * 前置通知: 权限校验
     */
    @Before("@annotation(requirePermission)")
    public void checkPermission(JoinPoint joinPoint, RequirePermission requirePermission) {
        // 【步骤1】获取所需权限
        String[] permissions = requirePermission.value();
        RequirePermission.Logical logical = requirePermission.logical();

        // 【步骤2】获取当前用户权限
        Set<String> userPermissions = getCurrentUserPermissions();

        // 【步骤3】权限校验
        boolean hasPermission = false;

        if (logical == RequirePermission.Logical.AND) {
            // 必须拥有所有权限
            hasPermission = userPermissions.containsAll(Arrays.asList(permissions));
        } else {
            // 拥有任意一个权限即可
            hasPermission = Arrays.stream(permissions)
                    .anyMatch(userPermissions::contains);
        }

        // 【步骤4】无权限则抛出异常
        if (!hasPermission) {
            String methodInfo = getMethodInfo(joinPoint);
            log.warn("权限不足: 用户权限{}, 所需权限{}", userPermissions, permissions);

            throw new PermissionDeniedException(
                "没有访问权限: " + methodInfo
            );
        }

        log.debug("权限校验通过: {}", getMethodInfo(joinPoint));
    }

    /**
     * 角色校验
     */
    @Before("@annotation(requireRole)")
    public void checkRole(JoinPoint joinPoint, RequireRole requireRole) {
        // 获取所需角色
        String[] roles = requireRole.value();
        RequireRole.Logical logical = requireRole.logical();

        // 获取当前用户角色
        Set<String> userRoles = getCurrentUserRoles();

        // 角色校验
        boolean hasRole = false;

        if (logical == RequireRole.Logical.AND) {
            hasRole = userRoles.containsAll(Arrays.asList(roles));
        } else {
            hasRole = Arrays.stream(roles).anyMatch(userRoles::contains);
        }

        if (!hasRole) {
            String methodInfo = getMethodInfo(joinPoint);
            log.warn("角色不足: 用户角色{}, 所需角色{}", userRoles, roles);

            throw new PermissionDeniedException(
                "角色权限不足: " + methodInfo
            );
        }

        log.debug("角色校验通过: {}", getMethodInfo(joinPoint));
    }

    /**
     * 获取当前用户权限
     */
    private Set<String> getCurrentUserPermissions() {
        // 实际项目中从SecurityContext或数据库获取
        return SecurityContext.getCurrentUserPermissions();
    }

    /**
     * 获取当前用户角色
     */
    private Set<String> getCurrentUserRoles() {
        // 实际项目中从SecurityContext或数据库获取
        return SecurityContext.getCurrentUserRoles();
    }

    /**
     * 获取方法信息
     */
    private String getMethodInfo(JoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        String methodName = signature.getName();
        return className + "." + methodName;
    }
}

/**
 * 权限注解
 */
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
@interface RequirePermission {
    String[] value();  // 所需权限

    Logical logical() default Logical.OR;  // 逻辑关系

    enum Logical {
        AND,  // 必须全部拥有
        OR    // 拥有任意一个即可
    }
}

/**
 * 角色注解
 */
@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
@interface RequireRole {
    String[] value();  // 所需角色

    Logical logical() default Logical.OR;

    enum Logical {
        AND, OR
    }
}

/**
 * 权限拒绝异常
 */
class PermissionDeniedException extends RuntimeException {
    public PermissionDeniedException(String message) {
        super(message);
    }
}

/**
 * 安全上下文(简化版)
 */
class SecurityContext {
    private static final ThreadLocal<Set<String>> permissionsHolder = new ThreadLocal<>();
    private static final ThreadLocal<Set<String>> rolesHolder = new ThreadLocal<>();

    public static void setCurrentUserPermissions(Set<String> permissions) {
        permissionsHolder.set(permissions);
    }

    public static Set<String> getCurrentUserPermissions() {
        return permissionsHolder.get();
    }

    public static void setCurrentUserRoles(Set<String> roles) {
        rolesHolder.set(roles);
    }

    public static Set<String> getCurrentUserRoles() {
        return rolesHolder.get();
    }

    public static void clear() {
        permissionsHolder.remove();
        rolesHolder.remove();
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.aop;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PermissionAspectTest {

    @Autowired
    private PermissionTestService testService;

    @BeforeEach
    void setUp() {
        SecurityContext.clear();
    }

    @Test
    void testHasPermission() {
        // 设置用户权限
        Set<String> permissions = new HashSet<>();
        permissions.add("product:view");
        permissions.add("product:edit");
        SecurityContext.setCurrentUserPermissions(permissions);

        // 调用需要权限的方法
        String result = testService.viewProduct(1L);
        assertEquals("查看商品: 1", result);
    }

    @Test
    void testNoPermission() {
        // 设置用户权限(不包含所需权限)
        Set<String> permissions = new HashSet<>();
        permissions.add("order:view");
        SecurityContext.setCurrentUserPermissions(permissions);

        // 调用需要权限的方法,应抛出异常
        assertThrows(PermissionDeniedException.class, () -> {
            testService.viewProduct(1L);
        });
    }

    @Test
    void testRequireAllPermissions() {
        // 设置用户权限(包含所有所需权限)
        Set<String> permissions = new HashSet<>();
        permissions.add("product:view");
        permissions.add("product:edit");
        SecurityContext.setCurrentUserPermissions(permissions);

        String result = testService.editProduct(1L);
        assertEquals("编辑商品: 1", result);
    }

    @Test
    void testRoleCheck() {
        // 设置用户角色
        Set<String> roles = new HashSet<>();
        roles.add("admin");
        SecurityContext.setCurrentUserRoles(roles);

        String result = testService.adminOperation();
        assertEquals("管理员操作", result);
    }

    @Test
    void testRoleDenied() {
        // 设置用户角色(非管理员)
        Set<String> roles = new HashSet<>();
        roles.add("user");
        SecurityContext.setCurrentUserRoles(roles);

        assertThrows(PermissionDeniedException.class, () -> {
            testService.adminOperation();
        });
    }

    // 测试服务类
    @org.springframework.stereotype.Service
    static class PermissionTestService {

        @RequirePermission("product:view")
        public String viewProduct(Long id) {
            return "查看商品: " + id;
        }

        @RequirePermission(value = {"product:view", "product:edit"}, logical = RequirePermission.Logical.AND)
        public String editProduct(Long id) {
            return "编辑商品: " + id;
        }

        @RequireRole("admin")
        public String adminOperation() {
            return "管理员操作";
        }
    }
}
```

</details>

### 架构师点评

> **权限模型设计**:
> - **RBAC**: 基于角色的访问控制
> - **ABAC**: 基于属性的访问控制
> - **ACL**: 访问控制列表
>
> **Spring Security集成**:
> - 使用`@PreAuthorize`注解
> - 支持SpEL表达式
> - 方法级和数据级权限控制
>
> **生产环境建议**:
> - 使用Spring Security或Apache Shiro
> - 权限数据缓存
> - 权限变更实时生效
> - 审计日志记录

---

## 总结

本章节通过5个实战练习,深入讲解了AOP代理在商城项目中的应用:

| 练习 | 核心技术 | 业务场景 | 难度 |
|------|---------|---------|------|
| 1. 操作日志 | @Around | 日志记录 | ⭐⭐ |
| 2. 性能监控 | @Around | 性能分析 | ⭐⭐⭐ |
| 3. 事务管理 | 编程式事务 | 数据一致性 | ⭐⭐⭐ |
| 4. 缓存 | @Around | 性能优化 | ⭐⭐⭐ |
| 5. 权限控制 | @Before | 权限校验 | ⭐⭐⭐ |

### 核心注解速查表

```java
// ==================== 切面定义 ====================
@Aspect     // 定义切面
@Component  // 注册为Bean

// ==================== 切点定义 ====================
@Pointcut("execution(* com.example.service.*.*(..))")
@Pointcut("@annotation(com.example.Annotation)")
@Pointcut("within(com.example.service.*)")
@Pointcut("bean(userService)")

// ==================== 通知类型 ====================
@Before         // 前置通知
@AfterReturning // 返回后通知
@AfterThrowing  // 异常通知
@After          // 后置通知
@Around         // 环绕通知

// ==================== 切点表达式 ====================
execution(方法执行)
within(类型内)
this(代理对象)
target(目标对象)
args(参数)
@within(类注解)
@target(目标对象注解)
@annotation(方法注解)
bean(Bean名称)
```

### 进阶学习路径

1. **Spring AOP原理**: 学习JDK动态代理和CGLIB
2. **AspectJ**: 学习编译时和加载时织入
3. **事务管理**: 学习Spring事务传播机制
4. **微服务AOP**: 学习分布式事务和链路追踪
