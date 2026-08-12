# 用户服务：安全认证与AOP——实训项目面试题精讲

---

## 基础篇

---

### 问题1：请介绍加密算法的分类，以及在项目中的数据安全场景中如何选型？

**难度：** ⭐

**考察点：** 加密算法基础知识、应用场景理解

**参考答案：**

加密算法按密钥使用方式可分为三大类：

**1. 对称加密（AES）**
- 加密和解密使用**同一把密钥**
- 典型算法：AES、DES、3DES
- 特点：加解密速度快，适合大数据量加密，但密钥分发是难题
- 项目应用：`EncryptHandler` 使用 MyBatis-Plus 自带的 `AES.encrypt/decrypt` 对数据库中敏感字段（如手机号、身份证号）进行入库加密、出库解密，实现透明加解密

**2. 非对称加密（RSA）**
- 加密和解密使用**不同的密钥**（公钥 + 私钥）
- 典型算法：RSA、ECC
- 特点：安全性高，但加解密速度慢，适合小数据量
- 常见应用场景：HTTPS握手、数字签名、密钥交换

**3. 不可逆加密（哈希算法）**
- 加密后无法还原为原文
- 典型算法：BCrypt、MD5、SHA-256
- 特点：结果不可逆，用于验证而非还原
- 项目应用：用户密码使用 `BCrypt.hashpw()` 加密存储，登录时用 `BCrypt.checkpw()` 验证

**选型原则：**

| 场景 | 推荐算法 | 原因 |
|------|----------|------|
| 密码存储 | BCrypt | 加盐、慢哈希、抗彩虹表 |
| 数据库敏感字段 | AES | 可逆且效率高，支持模糊查询 |
| 身份认证 | JWT (HS256) | 对称签名，简单高效 |
| 数据传输加密 | RSA + AES | 混合加密：RSA传AES密钥，AES加密数据 |
| 数据完整性校验 | SHA-256 | 防篡改、防抵赖 |

---

### 问题2：为什么项目中使用 BCrypt 而不用 MD5 存储密码？BCrypt 的"加盐"机制是什么样的？

**难度：** ⭐

**考察点：** 密码安全存储、哈希算法理解

**参考答案：**

**BCrypt 的核心优势：**

1. **内置加盐**：每次调用 `BCrypt.gensalt()` 都会生成随机盐值，因此同一密码每次加密结果不同。MD5 是固定哈希，相同密码结果相同，容易被彩虹表破解。

2. **慢哈希设计**：BCrypt 通过迭代参数（cost factor）控制计算强度，默认 2^10 次迭代，可调高增加破解成本。MD5 设计为快速计算，现代 GPU 每秒可计算数十亿次 MD5，暴力破解成本极低。

3. **抗彩虹表**：盐值随机且嵌入哈希结果中，攻击者无法预计算哈希表。

**BCrypt 加盐机制源码分析：**

```java
// 项目中的 BCryptTest
String hashpw = BCrypt.hashpw("123456", BCrypt.gensalt());
// 输出示例：$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy
```

BCrypt 输出格式为 `$2a$<cost>$<22位盐值><31位哈希值>`，共 60 字符：
- `$2a$`：算法标识
- `10`：cost factor = 2^10 次迭代
- `N9qo8uLOickgx2ZMRZoMyeI`：22 位随机盐（Base64编码）
- `jZAgcfl7p92ldGxad68LJZdL17lhWy`：31 位哈希值

**验证时**：`BCrypt.checkpw(明文密码, 存储的哈希值)` 会从哈希值中提取盐值，重新计算后比对，无需额外存储盐值。

**MD5 的缺陷：**
- 固定输出，相同输入相同输出
- 计算速度快，容易被暴力破解
- 无内置盐值机制，需自行拼接，易出错
- 已被证明存在碰撞风险

---

### 问题3：请解释 JWT 的结构和原理。项目中 JWT 是如何生成和验证的？

**难度：** ⭐

**考察点：** JWT 基础概念、Token 认证原理

**参考答案：**

**JWT 结构：**

JWT（JSON Web Token）由三部分组成，以 `.` 分隔：

```
Header.Payload.Signature
```

**1. Header（头部）**
```json
{
  "alg": "HS256",
  "typ": "JWT"
}
```
- 声明签名算法（如 HS256、RS256）
- 声明 Token 类型

**2. Payload（载荷）**
```json
{
  "sub": "1001",
  "username": "admin",
  "email": "admin@itcast.cn",
  "iat": 1680000000,
  "exp": 1680001800
}
```
- 携带用户身份信息和元数据
- 注意：Payload 仅 Base64 编码，**非加密**，不可存放敏感信息

**3. Signature（签名）**
- 使用 Header 中指定的算法，对 Header + "." + Payload 进行签名
- 公式：`HMACSHA256(base64UrlEncode(header) + "." + base64UrlEncode(payload), secretKey)`
- 确保 Token 未被篡改

**项目中的 JWT 实现（`JwtUtil.java`）：**

```java
// 1. 生成 Token
public String createToken(Long userId, Map<String, Object> claims) {
    return Jwts.builder()
            .setClaims(claims)
            .setSubject(String.valueOf(userId))
            .setIssuedAt(new Date(now))
            .setExpiration(new Date(now + expireTime))
            .signWith(getSignKey(), SignatureAlgorithm.HS256)
            .compact();
}

// 2. 验证 Token
public boolean validateToken(String token) {
    try {
        parseToken(token);
        return true;
    } catch (ExpiredJwtException e) {
        // Token 已过期
    } catch (SignatureException e) {
        // Token 签名无效（被篡改）
    } catch (MalformedJwtException e) {
        // Token 格式错误
    }
    return false;
}
```

**JWT 认证流程：**
1. 用户登录成功 → 服务端生成 JWT Token 返回给客户端
2. 客户端将 Token 存储在本地（localStorage / Cookie）
3. 后续请求在 HTTP Header 中携带 `Authorization: Bearer <token>`
4. 服务端拦截器拦截请求，验证 Token 签名和有效期
5. 验证通过后从 Token 中提取用户信息，放行请求

---

### 问题4：项目中使用了拦截器（Interceptor）来实现登录认证，请说明拦截器的三个核心方法的作用。

**难度：** ⭐

**考察点：** Spring MVC 拦截器生命周期

**参考答案：**

`HandlerInterceptor` 接口定义了三个方法：

**1. `preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)`**
- 在 Controller 方法执行**之前**调用
- 返回 `true` 放行，返回 `false` 拦截（后续拦截器和 Controller 都不会执行）
- 项目应用：`LoginInterceptor` 在此方法中校验 Token 是否有效

**2. `postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView modelAndView)`**
- 在 Controller 方法执行**之后**、视图渲染**之前**调用
- 可对 ModelAndView 进行额外处理
- 注意：如果 `preHandle` 返回 false，此方法不会执行

**3. `afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex)`**
- 在**整个请求完成之后**（视图渲染完毕）调用
- 无论是否发生异常都会执行，类似 `finally` 块
- 适合做资源清理、请求日志记录

**项目中的拦截器链：**

```java
@Override
public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(authorizationInterceptor)
            .addPathPatterns("/api/user/**")
            .order(1);

    registry.addInterceptor(loginInterceptor)
            .addPathPatterns("/api/user/**")
            .excludePathPatterns("/api/user/login", "/api/user/register")
            .order(2);
}
```

**执行顺序：**
1. `AuthorizationInterceptor.preHandle()` → 校验网关密钥
2. `LoginInterceptor.preHandle()` → 校验 JWT Token
3. Controller 方法执行
4. `LoginInterceptor.postHandle()`（如有）
5. `LoginInterceptor.afterCompletion()`（如有）

---

## 进阶篇

---

### 问题5：请阅读 `JwtUtil.java` 源码，分析 JWT 的签名过程、过期校验机制，以及 HS256 与 RS256 的区别。

**难度：** ⭐⭐

**考察点：** JWT 实现原理、签名算法理解

**参考答案：**

**JWT 签名过程分析：**

```java
// JwtUtil.java 源码关键部分
private SecretKey getSignKey() {
    byte[] keyBytes = secretKey.getBytes(StandardCharsets.UTF_8);
    return Keys.hmacShaKeyFor(keyBytes);
}

public String createToken(Long userId, Map<String, Object> claims) {
    return Jwts.builder()
            .setClaims(claims)
            .setSubject(String.valueOf(userId))
            .setIssuedAt(new Date(now))
            .setExpiration(new Date(now + expireTime))
            .signWith(getSignKey(), SignatureAlgorithm.HS256)
            .compact();
}
```

**签名过程：**
1. 构建 Header：`{"alg":"HS256","typ":"JWT"}` → Base64URL 编码
2. 构建 Payload：包含 claims、sub、iat、exp → Base64URL 编码
3. 使用密钥 + HMAC-SHA256 对 `Header.Payload` 计算签名
4. 拼接最终 Token：`Base64URL(Header).Base64URL(Payload).Base64URL(Signature)`

**过期校验机制：**
```java
public boolean validateToken(String token) {
    try {
        parseToken(token);
        return true;
    } catch (ExpiredJwtException e) {
        // 过期时间 < 当前时间时抛出此异常
    }
}
```

`parseToken` 内部流程：
1. Base64URL 解码 Header 和 Payload
2. 使用密钥重新计算签名，与 Token 中携带的签名比对
3. 检查 `exp` 声明是否大于当前时间
4. 所有校验通过后返回 Claims

**HS256 与 RS256 的区别：**

| 对比维度 | HS256（HMAC-SHA256） | RS256（RSA-SHA256） |
|---------|---------------------|---------------------|
| 算法类型 | 对称签名 | 非对称签名 |
| 密钥 | 单一密钥，签名和验证用同一把 | 私钥签名，公钥验证 |
| 安全性 | 密钥泄露则完全失效 | 私钥泄露才失效，公钥可公开 |
| 性能 | 快 | 慢 |
| 密钥分发 | 困难，需安全传输 | 容易，公钥可任意分发 |
| 适用场景 | 单体应用、内部服务 | 微服务、开放API、第三方认证 |

**项目选型分析：** 项目使用 HS256，原因是当前为微服务内部架构，网关和各个微服务共享同一密钥，HS256 简单高效。若未来开放给第三方应用，应升级为 RS256。

---

### 问题6：请对比 Filter、Interceptor 和 AOP 的异同，在项目中分别用于什么场景？

**难度：** ⭐⭐

**考察点：** Spring 体系多层次拦截机制的理解

**参考答案：**

**三者对比：**

| 对比维度 | Filter | Interceptor | AOP |
|---------|--------|-------------|-----|
| 规范级别 | Servlet 规范 | Spring MVC 规范 | Spring 容器 |
| 作用范围 | 所有 Web 请求 | 仅 Controller 请求 | 任意 Bean 方法 |
| 颗粒度 | 粗粒度（URL 级别） | 中粒度（URL + Handler） | 细粒度（方法级别） |
| 上下文 | 无 Spring 上下文 | 可访问 Spring 上下文 | 完整 Spring 容器 |
| 参数 | Request/Response | Request/Response/Handler/MV | JoinPoint |
| 执行顺序 | 最先执行，最后退出 | 中间层 | 最内层 |

**项目中的使用场景：**

**Filter 的应用场景：**
- 请求编码设置（CharacterEncodingFilter）
- CORS 跨域处理
- 请求日志记录

**Interceptor 的应用场景（项目中的实际使用）：**
- `AuthorizationInterceptor`：校验网关密钥 `X-Gateway-Secret`
- `LoginInterceptor`：校验 JWT Token 有效性，提取用户信息

**AOP 的应用场景（项目中的实际使用）：**
- `LoginLogAspect`：环绕通知记录登录日志
- 事务管理（`@Transactional`）
- 性能监控、缓存切面

**执行顺序：**
```
Request -> Filter -> Interceptor.preHandle -> AOP.@Around(proceed前) -> Controller -> AOP.@Around(proceed后) -> Interceptor.postHandle -> Interceptor.afterCompletion -> Filter(后续)
```

---

### 问题7：项目中 AOP 使用了哪些通知类型？它们的执行顺序是怎样的？@Around 在项目中如何应用？

**难度：** ⭐⭐

**考察点：** AOP 通知类型、执行顺序、实际应用

**参考答案：**

**AOP 通知类型：**

| 通知类型 | 注解 | 执行时机 |
|---------|------|---------|
| 前置通知 | `@Before` | 目标方法执行前 |
| 后置通知 | `@After` | 目标方法执行后（无论是否异常） |
| 返回通知 | `@AfterReturning` | 目标方法成功返回后 |
| 异常通知 | `@AfterThrowing` | 目标方法抛出异常后 |
| 环绕通知 | `@Around` | 目标方法前后均可干预 |

**执行顺序（正常情况）：**
```
@Around(proceed之前) -> @Before -> 目标方法 -> @AfterReturning -> @After -> @Around(proceed之后)
```

**执行顺序（异常情况）：**
```
@Around(proceed之前) -> @Before -> 目标方法(抛异常) -> @AfterThrowing -> @After -> @Around(catch异常)
```

**项目中的 `LoginLogAspect` 源码分析：**

```java
@Around("@annotation(login4j)")
public Object around(ProceedingJoinPoint point, Login4j login4j) throws Throwable {
    // 1. proceed之前：获取请求参数，构建登录日志
    LoginDTO dto = (LoginDTO) point.getArgs()[0];
    LoginLog loginLog = new LoginLog();
    loginLog.setUsername(dto.getUsername());
    loginLog.setIp(ClientUtil.getIpAddress(request));
    loginLog.setTerminal(ClientUtil.getClientInfo(request));

    try {
        // 2. 执行目标方法
        Object result = point.proceed();

        // 3. proceed之后：登录成功，记录日志
        loginLog.setRemark(login4j.value() + "：成功");
        loginLogService.save(loginLog);
        return result;
    } catch (Throwable e) {
        // 4. 异常处理：记录失败日志
        loginLog.setRemark(login4j.value() + "：失败，原因=" + e.getMessage());
        loginLogService.save(loginLog);
        throw e;
    }
}
```

**为什么选择 @Around：**
1. proceed 前后可访问同一个上下文对象（loginLog），无需跨方法传递
2. 统一 try-catch，在同一个方法中处理成功和失败
3. 可控制目标方法的执行、修改返回值

---

### 问题8：请分析项目中的自定义注解 `@Login4j` 的设计与实现，以及 AOP 如何获取注解上的属性值？

**难度：** ⭐⭐

**考察点：** 自定义注解 + AOP 结合使用

**参考答案：**

**自定义注解 `@Login4j` 源码：**

```java
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Login4j {
    String value() default "用户登录";
}
```

**三个元注解的作用：**
- `@Target(ElementType.METHOD)`：只能用在方法上
- `@Retention(RetentionPolicy.RUNTIME)`：运行时保留，反射可读取
- `@Documented`：包含在 javadoc 中

**AOP 获取注解属性：**

```java
@Around("@annotation(login4j)")
public Object around(ProceedingJoinPoint point, Login4j login4j) throws Throwable {
    String value = login4j.value();  // 直接通过方法参数获取注解属性
    // ...
}
```

**关键点：** `@Around("@annotation(login4j)")` 中的 `login4j` 参数名必须与切面方法参数名一致，Spring AOP 自动将注解对象注入到该参数中。

**等价写法（使用反射）：**

```java
@Around("@annotation(itcast.cloud.mall.common.annotation.Login4j)")
public Object around(ProceedingJoinPoint point) throws Throwable {
    MethodSignature signature = (MethodSignature) point.getSignature();
    Method method = signature.getMethod();
    Login4j login4j = method.getAnnotation(Login4j.class);
    String value = login4j.value();
    // ...
}
```

---

### 问题9：项目中数据加密和脱敏分别是怎么实现的？各适用于什么场景？

**难度：** ⭐⭐

**考察点：** 数据安全实践、MyBatis TypeHandler 机制

**参考答案：**

**一、数据加密（`EncryptHandler`）—— 可逆加密**

**实现原理：** 继承 MyBatis `BaseTypeHandler<String>`，重写 CRUD 的四个方法。

```java
public class EncryptHandler extends BaseTypeHandler<String> {
    private static final String AES_KEY = "BgKLBcLdAgZK7s64";

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType) {
        String encrypt = AES.encrypt(parameter, AES_KEY);
        ps.setString(i, encrypt);
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) {
        String value = rs.getString(columnName);
        return AES.decrypt(value, AES_KEY);
    }
}
```

**使用方式：**
```java
@TableField(typeHandler = EncryptHandler.class)
private String phone;
```

**适用场景：**
- 需要还原原文的敏感字段（手机号、身份证号、银行卡号）
- 注意：加密后无法直接模糊查询

**二、数据脱敏（`DesensitizeUtil`）—— 不可逆遮盖**

```java
DesensitizeUtil.phone("13800138000");   // 138****8000
DesensitizeUtil.name("张三丰");          // 张**
DesensitizeUtil.idCard("110101199001011234"); // 110101********1234
DesensitizeUtil.email("test@163.com");  // t***@163.com
```

**适用场景：**
- 前端页面展示（订单列表、用户列表）
- 日志输出（避免敏感信息泄露）
- 接口返回值（前端无需完整数据时）

**三、加密 vs 脱敏对比**

| 对比维度 | 数据加密 | 数据脱敏 |
|---------|---------|---------|
| 可逆性 | 可逆（AES解密） | 不可逆 |
| 存储层 | 存储密文 | 存储明文 |
| 作用时机 | 持久化时自动加解密 | 展示时遮盖 |
| 核心目的 | 防止数据泄露（存储安全） | 防止过度暴露（展示安全） |
| 业务影响 | 影响查询（无法模糊匹配） | 无影响 |

---

## 高级篇

---

### 问题10：请设计一套完整的 Token 认证体系，从登录到登出的全流程，包括如何解决 Token 续期和注销问题。

**难度：** ⭐⭐⭐

**考察点：** 系统设计能力、安全性考量

**参考答案：**

**一、整体架构设计：**

```
客户端 -> 网关 -> 认证服务 -> Redis
                -> 业务服务（通过Token获取用户信息）
```

**二、双 Token 模式（Access Token + Refresh Token）**

| 类型 | 有效期 | 存储位置 | 用途 |
|------|--------|---------|------|
| Access Token | 30分钟（短） | 内存级缓存 | 实际认证 |
| Refresh Token | 7天（长） | Redis + HttpOnly Cookie | 续期 |

**三、完整流程：**

**1. 登录流程：**
- 用户提交用户名 + 密码
- 服务端验证密码（BCrypt.checkpw）
- 验证通过后，生成 Access Token（30分钟）和 Refresh Token（7天）
- 将 Refresh Token 存入 Redis（key = refresh:userId:tokenId）
- 返回前端：Access Token（响应体）+ Refresh Token（HttpOnly Cookie）

**2. 请求认证流程：**
- 前端在请求头携带 `Authorization: Bearer <access_token>`
- 拦截器解析 Token，校验签名和过期时间
- 从 Token 中提取 userId，存入 RequestContext（ThreadLocal）
- Controller 通过工具类获取当前用户信息

**3. Token 续期（无感刷新）：**
```
客户端请求 -> 服务端返回 401 (Access Token 过期)
客户端 -> 调用 /auth/refresh，携带 Refresh Token
服务端 -> 验证 Refresh Token 签名、有效期，检查 Redis 中是否存在
服务端 -> 生成新的 Access Token + 新的 Refresh Token
客户端 -> 使用新 Token 重新发起请求
```

**4. 登出流程：**
- 从 Redis 中删除 Refresh Token
- 将当前 Access Token 加入黑名单（Redis，有效期 = Token 剩余有效时间）
- 清除服务端相关会话数据

**四、安全增强措施：**

1. **Token 指纹校验**：记录客户端指纹（User-Agent + IP 哈希），防止 Token 被盗用后跨设备使用
2. **单设备登录限制**：同一用户最多允许 N 个设备登录，超出时踢出最早登录的设备
3. **Token 黑名单**：登出/修改密码后，将旧 Token 加入 Redis 黑名单
4. **JWT ID (jti)**：Token 中携带唯一标识，用于服务端强制失效

---

### 问题11：在微服务架构下，如何实现分布式会话管理？对比 Session 和 JWT 两种方案。

**难度：** ⭐⭐⭐

**考察点：** 分布式系统设计、微服务架构理解

**参考答案：**

**方案一：Session 集群方案（Spring Session + Redis）**

```java
@EnableRedisHttpSession(maxInactiveIntervalInSeconds = 1800)
public class SessionConfig {
    // 所有微服务的 Session 数据存储在统一 Redis 中
}
```

优点：兼容传统 Servlet API，服务端可控
缺点：Session 粘性，存储膨胀，移动端支持差

**方案二：JWT 无状态方案（项目中使用）**

优点：无状态，天然适合微服务，跨平台
缺点：无法主动失效，Token 体积较大

**方案三：混合方案（推荐）**

```
API Gateway (JWT校验) <-> Auth Service (Token签发) <-> Redis (白名单)
     |
     +-- 用户服务 (JWT解析)
     +-- 商品服务 (JWT解析)
     +-- 订单服务 (JWT解析)
```

**推荐方案设计：**
1. API 网关负责 Token 校验，通过后将用户信息通过请求头传递给下游服务
2. 下游微服务通过拦截器从请求头获取用户信息，无需再次解析 Token
3. Redis 维护 Token 白名单/黑名单，解决 JWT 无法主动失效的问题
4. 网关密钥（X-Gateway-Secret）防止外部请求绕过网关直接访问微服务

**项目中的实现分析：**

```java
// AuthorizationInterceptor：校验网关密钥，防止外部请求绕过网关直达微服务
public boolean preHandle(...) {
    String secret = request.getHeader("X-Gateway-Secret");
    if (secret == null || !secret.equals("mall-micro-8080")) {
        return false;
    }
    return true;
}
```

---

### 问题12：请分析项目中存在的安全漏洞及防护策略，如何设计一套防止 Token 绕过和篡改的安全体系？

**难度：** ⭐⭐⭐

**考察点：** 安全攻防意识、系统防护设计

**参考答案：**

**一、项目中存在的安全隐患分析：**

**1. X-Gateway-Secret 硬编码问题**
```java
// 密钥硬编码在代码中，泄露后所有微服务暴露
if(secret == null || !secret.equals("mall-micro-8080"))
```

**2. 单点登录失效**
- `LoginInterceptor` 只校验 Token 签名和过期时间
- 未校验 Token 是否被用户登出或服务端主动失效

**3. Token 重放攻击**
- 同一 Token 可被多次使用，无一次性校验
- Token 被截获后，攻击者可任意使用

**4. 数据库加密密钥硬编码**
```java
private static final String AES_KEY = "BgKLBcLdAgZK7s64";
```

**二、防护体系设计：**

**1. Token 防绕过**
```
客户端请求 -> 网关
   1. 校验来源 IP 白名单
   2. 解析 JWT，校验签名
   3. 校验 Token 黑名单（Redis）
   4. 校验客户端指纹
   5. 校验 Token 是否过期
   6. 通过后添加用户信息到请求头，转发给下游服务

下游微服务 -> 校验 X-Gateway-Secret（从配置中心动态获取）
```

**2. 防篡改机制**

| 攻击方式 | 防护策略 |
|---------|---------|
| Token 篡改 | JWT 签名校验 |
| Token 伪造 | 密钥安全存储，定期轮换 |
| 请求重放 | Timestamp + Nonce 组合校验 |
| 请求篡改 | 参数签名校验 |

**3. 防暴力破解**
- 限制单 IP 登录失败次数（5次/分钟，锁定15分钟）
- 增加 CAPTCHA 验证码机制
- 使用 Rate Limiter 限流

**4. 密钥安全存储**
```java
// 改进方案：从配置中心获取密钥
@Value("${jwt.secret-key}")
private String secretKey;

// 定期轮换密钥（支持多密钥共存）
// 旧密钥用于验证未过期 Token，新密钥用于签发新 Token
```

**5. 完整的安全拦截链：**
```
Filter 层：请求日志 -> 限流 -> IP黑白名单
Interceptor 层：网关密钥校验 -> JWT校验 -> 权限校验
AOP 层：操作日志 -> 参数校验 -> 数据脱敏
```

---

### 问题13：请设计一套完整的数据安全方案，包括存储加密、传输加密、展示脱敏和操作审计。

**难度：** ⭐⭐⭐

**考察点：** 数据安全全链路设计、合规意识

**参考答案：**

**一、数据安全分层架构：**

```
数据全生命周期：采集 -> 传输 -> 存储 -> 处理 -> 展示 -> 归档 -> 销毁
                    |       |       |       |
                    v       v       v       v
                  HTTPS   加密    脱敏    归档
                  TLS   TypeHandler       加密
```

**二、各层级安全策略：**

**1. 传输层安全（TLS/HTTPS）：**
- 全站 HTTPS，防止中间人攻击
- API 网关统一配置 SSL 证书
- 敏感接口（登录、注册）强制使用 HTTPS

**2. 存储层加密（静态数据加密）：**

| 数据级别 | 加密方式 | 实现 | 示例 |
|---------|---------|------|------|
| 密码 | BCrypt（不可逆） | BCrypt.hashpw() | 密码存储 |
| 高敏感 | AES（TypeHandler） | EncryptHandler | 手机号、身份证号 |
| 中敏感 | 字段级加密 | 自定义注解 + AOP | 邮箱、地址 |
| 低敏感 | 明文存储 | 无 | 用户名、昵称 |

**3. 展示层脱敏（动态数据脱敏）：**

项目中 `DesensitizeUtil` 的脱敏策略：

```java
// 根据不同角色返回不同脱敏级别
public class DesensitizationStrategy {
    public static String handlePhone(String phone, UserRole role) {
        switch (role) {
            case ADMIN:    return phone;              // 管理员可见完整信息
            case OPERATOR: return DesensitizeUtil.phone(phone); // 运营人员仅见脱敏
            case USER:     return DesensitizeUtil.phone(phone); // 用户仅见脱敏
            default:       return "****";             // 外部系统完全隐藏
        }
    }
}
```

**4. 操作审计（AOP 日志）：**

```java
@Around("@annotation(auditLog)")
public Object audit(ProceedingJoinPoint point, AuditLog auditLog) {
    // 记录：操作人、操作时间、IP、请求参数、操作类型
    // 成功：记录操作结果，失败：记录异常原因
    // 审计日志存储到独立数据库（不可篡改）
}
```

**三、数据安全等级矩阵：**

| 安全等级 | 数据示例 | 存储方式 | 展示方式 | 访问控制 |
|---------|---------|---------|---------|---------|
| L4（最高） | 密码 | BCrypt | 不展示 | 不可见 |
| L3 | 身份证、银行卡 | AES加密 | 脱敏 | 管理员+审批 |
| L2 | 手机号、邮箱 | AES加密 | 脱敏 | 授权用户 |
| L1 | 姓名、地址 | 明文 | 可选脱敏 | 登录用户 |
| L0 | 用户名、昵称 | 明文 | 明文 | 公开 |

---

### 问题14：请对比网关鉴权与微服务鉴权的优缺点，项目中如何设计两级鉴权体系？

**难度：** ⭐⭐⭐

**考察点：** 微服务安全架构设计、网关模式理解

**参考答案：**

**一、两种鉴权模式对比：**

| 对比维度 | 网关鉴权 | 微服务鉴权 |
|---------|---------|-----------|
| 鉴权位置 | API 网关统一处理 | 每个微服务自行处理 |
| 实现复杂度 | 低（集中管理） | 高（每个服务实现） |
| 性能 | 好（一次校验） | 差（重复校验） |
| 灵活性 | 低（通用策略） | 高（可定制粒度） |
| 安全性 | 单点故障风险 | 多重防护 |
| 配置变更 | 一处修改，全局生效 | 每个服务修改 |

**二、项目中的两级鉴权设计：**

**第一级：网关鉴权（API Gateway）**
- 校验请求头中的 Authorization（JWT）
- 校验 Token 签名和有效期
- 从 Token 中提取用户信息，添加到请求头
- 限流、IP 黑白名单

**第二级：微服务鉴权（X-Gateway-Secret）**

```java
// AuthorizationInterceptor：微服务内部校验网关身份
// 防止外部请求绕过网关直接访问微服务
public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    String secret = request.getHeader("X-Gateway-Secret");
    if(secret == null || !secret.equals("mall-micro-8080")){
        return false;
    }
    return true;
}
```

**三、两级鉴权流程：**

```
外部请求
    |
    v
API Gateway -> 1. TLS 终止
               2. 限流检查
               3. JWT 签名校验
               4. Token 黑名单检查
               5. 提取用户信息到请求头
               6. 路由转发
    |
    v
微服务 -> 1. AuthorizationInterceptor：校验 X-Gateway-Secret
          2. LoginInterceptor：校验 JWT（可选）
          3. 从请求头获取用户信息
          4. 业务处理
          5. 数据脱敏返回
    |
    v
响应返回
```

**四、改进建议：**
1. 网关密钥动态化：从配置中心（Nacos/Apollo）获取，支持定期轮换
2. 多级密钥：不同微服务使用不同密钥，最小化泄露影响
3. 网关熔断：认证服务不可用时，网关可降级为读缓存模式
4. 统一鉴权 SDK：抽取通用鉴权逻辑为公共依赖（mall-common），避免各服务重复实现

---

## 总结

### 核心知识体系

```
用户服务安全认证体系
  加密算法: AES / RSA / BCrypt / MD5
  JWT: Header.Payload.Signature / HS256
  拦截器: preHandle / postHandle / afterCompletion
  Filter/Int/AOP: 三层拦截架构对比
  AOP: @Around / @Before / @AfterReturning
  自定义注解: @Login4j + AOP实现
  数据加密: EncryptHandler (TypeHandler)
  数据脱敏: DesensitizeUtil
  网关鉴权: X-Gateway-Secret
```

### 面试重点提示

1. 基础夯实：加密算法分类、JWT 结构、BCrypt 机制、拦截器生命周期
2. 源码理解：JwtUtil 的实现细节、LoginLogAspect 的环绕通知模式
3. 架构设计：Token 认证体系、分布式会话方案、安全防护体系
4. 安全实践：对称vs非对称选型、加密vs脱敏场景、网关vs微服务鉴权
