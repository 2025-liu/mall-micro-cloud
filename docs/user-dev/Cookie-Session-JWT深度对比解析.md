# 登录验证机制深度对比：Cookie · Session · JWT Token

> **面向读者**：后端/前后端开发者，特别是正在学习 mall-micro-cloud 微服务项目的实训同学。
>
> **阅读建议**：先看 §1 三句话概览建立直觉，再深入 §2-4 逐个剖析，最后用 §5 对比矩阵和 §6 决策流程图做技术选型。

---

## 1. 三句话概览

| 机制 | 一句话 |
|------|--------|
| **Cookie** | 浏览器自动携带的小数据块，由服务端 `Set-Cookie` 下发，本质是**存储容器**。 |
| **Session** | 服务端为每个用户维护的状态对象，通过 SessionId 关联，本质是**会话状态管理**。 |
| **JWT Token** | 客户端自包含的无状态令牌（Header.Payload.Signature），每次请求手动携带，服务端不存任何东西。 |

**关键认知**：Cookie 和 Session/Token 不是同级概念——**Cookie 是"怎么传"（传输层），Session/Token 是"怎么认证"（认证层）**。实际项目中它们经常组合使用：

```
组合1: Cookie + Session     →  传统单体应用标准做法
组合2: Authorization Header + JWT  →  微服务/前后端分离标准做法（本项目）
组合3: Cookie + JWT          →  部分场景（如 SSR 渲染）
```

---

## 2. Cookie 详解

### 2.1 工作机制

```
浏览器                                 服务端
   │                                     │
   │──── GET /login ────────────────────►│
   │                                     │ 验证成功后：
   │◄─── Set-Cookie: sessionId=abc123 ───│  → Set-Cookie 响应头
   │     Path=/; HttpOnly; Max-Age=1800  │
   │                                     │
   │──── GET /user/info ────────────────►│
   │     Cookie: sessionId=abc123        │  → 浏览器自动携带
   │                                     │  → 服务端读取 Cookie 验证
```

### 2.2 核心属性

| 属性 | 作用 | 示例 |
|------|------|------|
| `Name=Value` | 键值对 | `sessionId=abc123` |
| `Domain` | 生效域名范围 | `example.com`（含子域名） |
| `Path` | 生效路径范围 | `/`（全站） |
| `Max-Age` / `Expires` | 过期时间 | `Max-Age=1800`（30分钟） |
| `HttpOnly` | **禁止 JS 读取**（防 XSS 窃取） | `HttpOnly` |
| `Secure` | 仅 HTTPS 传输 | `Secure` |
| `SameSite` | **跨站请求控制**（防 CSRF） | `SameSite=Strict` / `Lax` / `None` |

### 2.3 SameSite 三个取值

| 值 | 行为 | 适用 |
|----|------|------|
| `Strict` | **完全禁止跨站携带** Cookie | 最高安全，但第三方跳转登录态丢失 |
| `Lax` | 仅顶级导航（GET 链接跳转）携带 | **浏览器默认**，平衡安全与体验 |
| `None` | 允许跨站携带 | 必须配合 `Secure`，用于第三方嵌入 |

### 2.4 优缺点

| 优点 | 缺点 |
|------|------|
| 浏览器自动管理，前端无感知 | 有状态，服务端需存储/查询 Session |
| HttpOnly + SameSite 可防 XSS/CSRF | 不支持跨域（需 CORS + `withCredentials`） |
| 成熟稳定，标准完善 | 移动端/小程序不友好（非浏览器环境） |
| 精细控制（Domain/Path/过期） | 4KB 大小限制 |

---

## 3. Session 详解

### 3.1 工作机制

```
┌────────── 第一次登录 ──────────┐
│  浏览器         服务端          │
│    │              │            │
│    │── POST /login ──────────►│
│    │              │ ① 验证账号密码               │
│    │              │ ② 创建 Session 对象          │
│    │              │    ┌─────────────────┐       │
│    │              │    │ sessionId: abc   │       │
│    │              │    │ userId: 1001     │       │
│    │              │    │ username: zs     │       │
│    │              │    │ loginTime: ...   │       │
│    │              │    │ expireAt: ...    │       │
│    │              │    └─────────────────┘       │
│    │              │ ③ 存入 Redis/内存            │
│    │◄─── Set-Cookie: JSESSIONID=abc ──│        │
│    │                             │
│    │ 浏览器保存 Cookie            │
└──────────────────────────────────┘

┌────────── 后续请求 ────────────┐
│  浏览器         服务端          │
│    │                             │
│    │── GET /user/info ──────────►│
│    │   Cookie: JSESSIONID=abc    │
│    │              │ ④ 按 sessionId 查 Session     │
│    │              │ ⑤ 取 userId → 查数据库         │
│    │◄─── 返回用户信息 ──────────│
└──────────────────────────────────┘
```

### 3.2 Session 存储方案

| 方案 | 实现 | 优缺点 |
|------|------|--------|
| **内存**（单机） | Tomcat `HttpSession` | 重启丢失、无法跨实例共享 |
| **Redis**（分布式） | Spring Session + Redis | **企业标准**，跨实例共享、可持久化 |
| **数据库** | JDBC Session | 持久但慢，一般不用 |
| **粘性会话**（Sticky） | Nginx `ip_hash` | 将同一用户固定路由到同一实例，不推荐 |

### 3.3 优缺点

| 优点 | 缺点 |
|------|------|
| 服务端完全掌控，可随时踢人/失效 | **服务端有状态**，水平扩展需 Redis |
| Cookie 只存 sessionId，无敏感信息泄露 | 查 Session 是一次额外 IO |
| 登录态可精细控制（并发踢人、异地检测） | 移动端/小程序需额外处理 Cookie |
| Spring Security 开箱即用 | 大规模分布式时 Redis 成为瓶颈 |

---

## 4. JWT Token 详解

### 4.1 三段结构

JWT = `Header.Payload.Signature`，用 `.` 拼接：

```
eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9          ← Header（Base64）
.
eyJzdWIiOiIxMDAxIiwiZXhwIjoxNzAwMDAwMDAsInVzZXJuYW1lIjoienMifQ  ← Payload（Base64）
.
SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c    ← Signature（HMAC-SHA256）
```

#### Header

```json
{
  "alg": "HS256",   // 签名算法
  "typ": "JWT"      // 令牌类型
}
```

#### Payload（载荷 = 声明 Claims）

| 声明类型 | 字段 | 含义 |
|----------|------|------|
| 注册声明 | `iss` | 签发者 |
| | `sub` | 面向的用户（本项目放 userId） |
| | `aud` | 接收方 |
| | `exp` | 过期时间戳 |
| | `nbf` | 生效时间（在此之前不可用） |
| | `iat` | 签发时间 |
| | `jti` | 唯一标识（防重放） |
| 自定义声明 | `userId`、`username`、`email` | 业务数据（本项目放的） |

**关键认知**：Payload 是 Base64 **编码**而非加密——任何人拿到 JWT 都能解码看到内容。**所以绝不能在 Payload 放密码、身份证号等敏感信息。**

#### Signature（签名）— 防篡改核心

```
Signature = HMAC-SHA256(
    base64UrlEncode(header) + "." + base64UrlEncode(payload),
    secret    ← 只有服务端知道的密钥
)
```

**验签逻辑**：服务端收到 JWT → 用相同密钥对 Header+Payload 重新计算签名 → 与客户端传来的 Signature 比对 → 不一致则说明被篡改。

### 4.2 工作机制（本项目实际流程）

```
┌────────── 登录 ──────────────┐
│  前端(Axios)      后端        │
│    │                │        │
│    │── POST /login ────────►│
│    │   {username,password}   │
│    │                │  ① BCrypt 校验密码        │
│    │                │  ② 查 UserInfo           │
│    │                │  ③ JwtUtil.createToken() │
│    │                │     ├─ sub: userId       │
│    │                │     ├─ claims: {username,email}
│    │                │     ├─ iat: now          │
│    │                │     ├─ exp: now+30min    │
│    │                │     └─ HMAC-SHA256 签名   │
│    │◄─── Authorization: <token> ──│  ← 响应头 │
│    │     {userInfo}              │  ← 响应体   │
│    │                             │
│    │ 存 token 到 sessionStorage  │
└──────────────────────────────────┘

┌────────── 后续请求 ──────────┐
│  前端(Axios)      后端        │
│    │                             │
│    │── PUT /user/update ────────►│
│    │   Authorization: <token>    │  ← 请求头手动携带
│    │                             │
│    │                │  ④ LoginInterceptor.preHandle()
│    │                │      ├─ 取 Authorization 头
│    │                │      ├─ 空 → 返回 401
│    │                │      ├─ JwtUtil.validateToken()
│    │                │      │    ├─ parseToken 验签+验过期
│    │                │      │    └─ 异常 → 返回 401
│    │                │      ├─ parseToken → 解出 userId/username
│    │                │      ├─ setAttribute 存入 request 域
│    │                │      └─ return true → 放行
│    │                │
│    │◄─── 业务数据 ──────────────│
└──────────────────────────────────┘
```

### 4.3 JWT 签名算法对比

| 算法 | 类型 | 密钥 | 安全性 | 适用场景 |
|------|------|------|--------|---------|
| `HS256` | 对称 | 单个 secret | 中 | 单体/小规模微服务（**本项目使用**） |
| `HS384` / `HS512` | 对称 | 单个 secret | 中高 | 安全要求更高时升级 |
| `RS256` | 非对称 | 公钥+私钥 | **高** | **大规模微服务标准**，网关验签不暴露私钥 |
| `ES256` | 非对称（椭圆曲线） | 公钥+私钥 | 更高 | 移动端/物联网，密钥更短性能更好 |

**为什么企业级微服务用 RS256 而非 HS256？**

```
HS256 问题：所有服务共享同一个 secret
   │
   ├─ 某个服务泄露 secret → 攻击者可伪造任意 Token
   ├─ 扩容加服务 → secret 分发面扩大 → 风险面扩大
   │
   ▼
RS256 方案：Auth 服务持有私钥(签名)，其他服务只有公钥(验签)
   │
   ├─ 网关/微服务只持公钥 → 泄露也无法伪造
   ├─ 私钥只在 Auth 服务一处 → 风险面最小化
   └─ 本项目教学阶段用 HS256，生产建议 RS256
```

### 4.4 Access Token + Refresh Token 双令牌模式

单纯一个 Token 有过期问题：设短了用户体验差（频繁重新登录），设长了不安全（Token 泄露后窗口大）。双令牌解决：

```
Access Token（短，15-30 min）    Refresh Token（长，7-30 天）
   │                                │
   ├─ 每次请求携带                  ├─ 仅刷新时携带
   ├─ 过期后 401                    ├─ 存储：httpOnly Cookie
   └─ 验证频繁                      └─ 可吊销（服务端存一份）
                  │
                  ▼
         Access Token 过期
              │
              ▼
     前端用 Refresh Token 请求 /refresh
              │
              ▼
     服务端验证 Refresh Token 有效性
              │
              ├─ 有效 → 签发新 Access Token
              └─ 无效/已吊销 → 重新登录
```

### 4.5 优缺点

| 优点 | 缺点 |
|------|------|
| **无状态**，服务端不存，天然分布式友好 | Token 签发后无法吊销（除非加黑名单） |
| 跨域友好，不依赖 Cookie | Payload 可解码不可加密（别放敏感信息） |
| 移动端/小程序/第三方系统均可用 | Token 长度大，每次请求增加带宽 |
| 自包含用户信息，减少数据库查询 | **一旦泄露，在过期前攻击者任意操作** |

### 4.6 JWT 安全最佳实践

| # | 实践 | 原因 |
|---|------|------|
| 1 | Token 放 `Authorization: Bearer <token>` 头 | 标准化、不依赖 Cookie |
| 2 | Payload **不存敏感信息** | Payload 可解码 |
| 3 | 过期时间**尽量短**（15-30 min） | 缩小泄露窗口 |
| 4 | 配合 Refresh Token 使用 | 短有效期 + 静默刷新 = 安全与体验兼顾 |
| 5 | 密钥强度足够（HS256 ≥ 256 bit） | 防暴力破解签名 |
| 6 | 用 HTTPS | 防中间人截获 Token |
| 7 | 生产环境用 RS256（非对称） | 私钥不扩散 |
| 8 | 登出时前端删除 Token +（可选）服务端黑名单 | 防旧 Token 复用 |

---

## 5. 三维对比矩阵

### 5.1 核心特性对比

| 维度 | Cookie | Session | JWT Token |
|------|--------|---------|-----------|
| **存储位置** | 浏览器 | 服务端（内存/Redis/DB） | 客户端（localStorage / sessionStorage / Cookie） |
| **状态性** | 配合 Session 时有状态 | **有状态** | **无状态** |
| **扩展性** | 需 Session 共享（Redis） | 需 Redis/粘性会话 | **天然水平扩展** |
| **跨域** | 受限（需 CORS + withCredentials） | 受限（同 Cookie） | **无限制**（Header 传输） |
| **移动端** | 不友好 | 不友好 | **友好** |
| **安全性** | 配合 HttpOnly+Secure+SameSite 较安全 | 可控（服务端可踢人） | Token 泄露风险大，需短过期+HTTPS |
| **服务器开销** | 无（Cookie 在客户端） | **每次请求查 Session** | 无（自包含验签） |
| **吊销能力** | 删 Cookie 即失效 | **随时可删 Session** | **签发即不可靠**（需黑名单） |
| **数据容量** | 4KB | 无限制 | Payload 不宜过大（Header 限制） |
| **标准化** | HTTP 标准 | Servlet 规范 | RFC 7519 |

### 5.2 认证流程差异

| 步骤 | Cookie+Session | JWT Token（本项目） |
|------|---------------|-------------------|
| **登录** | 服务端创建 Session → Set-Cookie 下发 sessionId | 服务端签发 JWT → 响应头 `Authorization` 返回 |
| **存储** | 浏览器自动存 Cookie | 前端 JS 存 `sessionStorage`（手动） |
| **携带** | 浏览器**自动**带 Cookie | 前端 Axios 拦截器**手动**设 `Authorization` 头 |
| **验证** | 服务端按 sessionId 查 Session → 取用户信息 | 服务端 `JwtUtil.parseToken()` 验签 → 直接取 Claims |
| **登出** | 服务端 `session.invalidate()` + 删 Cookie | 前端删 Token，服务端无需操作 |
| **过期** | 服务端 Session 超时自动失效 | JWT `exp` 字段 + 客户端检查 |

---

## 6. 技术选型决策流程

### 6.1 决策树

```
                    ┌─ 你的项目类型？
                    │
         ┌──────┴──────┐
         ▼              ▼
     传统单体        微服务 / 前后端分离 / 移动端
     (JSP/Thymeleaf)     │
         │               ▼
         │          ┌─ 需要服务端随时踢人/控制？
         │          │
         │     ┌───┴───┐
         │     ▼       ▼
         │    是       否
         │     │       │
         │     ▼       ▼
         │  JWT +     JWT
         │  黑名单    │
         │  (Redis)   │
         ▼            ▼
    Cookie+Session  所有接口走
    (Spring          Authorization
     Security)       Header
```

### 6.2 场景推荐

| 场景 | 推荐方案 | 理由 |
|------|---------|------|
| 传统 JSP/Thymeleaf 单体 | Cookie + Session | Spring Security 开箱即用，前后端同域 |
| 前后端分离（Vue/React + API） | **JWT + Authorization Header** | 跨域友好，无状态，本项目做法 |
| 微服务架构 | JWT（RS256）或 OAuth2 | 服务间鉴权不依赖中心 Session |
| 移动端 App | JWT + Refresh Token | 无 Cookie 环境，长会话免重复登录 |
| 需要即时踢人/异地登录检测 | JWT + Redis 黑名单 | 维持 JWT 无状态优势，叠加状态控制 |
| 高安全（银行/支付） | Session + CSRF Token 或 短期 JWT + 双向 TLS | 需要完全可控的会话生命周期 |
| SSR（Next.js/Nuxt） | Cookie + JWT | 服务端渲染时可读 Cookie 做身份识别 |

---

## 7. 本项目（mall-micro-cloud）的做法

### 7.1 实际架构

```
前端 (Vue3 + Axios)                    后端 (SpringBoot 微服务)
   │                                        │
   │── POST /login ────────────────────────►│ LoginController
   │   {username, password}                 │   ├─ BCrypt.checkpw 验密码
   │                                        │   ├─ JwtUtil.createToken()
   │◄── Authorization: <JWT> ──────────────│   │    HS256 签名
   │   {id, username, email, ...}           │   │    expire: 30 min
   │                                        │   └─ setHeader("Authorization", token)
   │                                        │
   │ 存 sessionStorage.setItem('token')     │
   │                                        │
   │── PUT /user/update ───────────────────►│ LoginInterceptor.preHandle()
   │   Authorization: <JWT>                 │   ├─ getHeader("Authorization")
   │                                        │   ├─ 空 → 401 JSON
   │                                        │   ├─ validateToken → 失败 → 401
   │                                        │   ├─ parseToken → request.setAttribute
   │◄── 业务数据 ──────────────────────────│   └─ return true
```

### 7.2 项目关键配置

```yaml
# application.yml（用户服务）
jwt:
  secret-key: MDk4ZjZiY2Q0NjIxZDM3M2NhZGU0ZTgzMjYyN2I0ZjY   # HS256 密钥（≥32字符）
  expire-time: 3600000                                       # 30分钟（毫秒）
```

### 7.3 关键文件索引

| 文件 | 作用 |
|------|------|
| `mall-common/.../util/JwtUtil.java` | JWT 生成/解析/校验工具类 |
| `mall-common/.../interceptor/LoginInterceptor.java` | 登录拦截器，从 `Authorization` 头取 Token 验签 |
| `mall-common/.../config/WebConfig.java` | 注册拦截器，放行 `/login`、`/register`、Swagger |
| `mall-services/mall-user-service/.../controller/LoginController.java` | 登录接口，验证用户后生成 JWT 写入响应头 |
| `mall-services/mall-user-service/.../controller/UserInfoController.java` | 用户 CRUD，受拦截器保护 |
| `mall-services/mall-user-service/.../config/Knife4jConfig.java` | Swagger 全局 `Authorization` 鉴权配置 |
| `mall-services/mall-user-service/src/main/resources/application.yml` | JWT 密钥+过期时间配置 |

### 7.4 本项目未做但生产应考虑的

| 缺失项 | 生产建议 |
|--------|---------|
| 仍用 HS256（对称密钥） | 升级为 RS256（非对称），Auth 服务持私钥，网关持公钥 |
| 无 Refresh Token | 引入双令牌：Access Token 15min + Refresh Token 7天 |
| 无 Token 黑名单 | 登出时将 Token 加入 Redis 黑名单（TTL=剩余过期时间） |
| 拦截器白名单硬编码 | 改为配置化或注解驱动（`@Anonymous` 标记公开接口） |

---

## 8. 一句话系列总结

| 问题 | 答案 |
|------|------|
| Cookie 是干嘛的？ | 浏览器自动携带的存储容器，不是认证方案。 |
| Session 是干嘛的？ | 服务端存用户状态，通过 Cookie 传的 sessionId 关联。 |
| JWT 是干嘛的？ | 自包含的令牌，服务端不存，靠签名防篡改。 |
| 三者本质区别？ | Cookie=怎么传，Session/JWT=怎么认证；Session=有状态，JWT=无状态。 |
| 前后端分离选哪个？ | **JWT**——不用管跨域 Cookie，移动端也能用。 |
| JWT 能塞用户密码吗？ | **不能**——Payload 是 Base64 可解码，等于明文。 |
| JWT 过期了怎么办？ | 用 Refresh Token 静默刷新，或跳转登录页。 |
| Session 在微服务里怎么共享？ | Spring Session + Redis。 |
| 为什么本项目用 HS256 而不是 RS256？ | 教学阶段简单优先，生产应升级为 RS256。 |

---

> **延伸阅读**：
> - 上一份文档 `第五章-云商城用户服务-重点汇集.md` §5.3.3 包含本项目 JWT 实现的详细代码流程
> - 源码入口：`LoginController.login()` → `JwtUtil.createToken()` → `LoginInterceptor.preHandle()`
