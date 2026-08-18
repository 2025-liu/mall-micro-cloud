# Gateway CLI 速查手册

> **一句话定位**：Spring Cloud Gateway 是响应式 API 网关，本手册覆盖 mall-gateway 的运维、调试、排障全流程命令。
> **主要命令**：curl / Actuator API / JVM 工具
> **关联项目模块**：mall-gateway

---

## 1. 安装部署

### 1.1 启动方式
```bash
# Maven 启动
cd mall-gateway
mvn spring-boot:run

# Jar 包启动
mvn clean package -DskipTests
java -jar target/mall-gateway.jar
java -jar target/mall-gateway.jar --server.port=9000
```

---

## 2. 常用命令

### 2.1 Actuator 路由管理
```bash
# 查看所有路由
curl http://localhost:9000/actuator/gateway/routes

# 查看单个路由详情
curl http://localhost:9000/actuator/gateway/routes/product-service

# 查看路由定义
curl http://localhost:9000/actuator/gateway/routedefinitions

# 刷新路由（从配置中心重新加载）
curl -X POST http://localhost:9000/actuator/gateway/refresh

# 查看全局过滤器
curl http://localhost:9000/actuator/gateway/globalfilters

# 查看路由过滤器工厂
curl http://localhost:9000/actuator/gateway/routefilters
```

### 2.2 路由测试
```bash
# 测试商品服务路由
curl -v http://localhost:9000/api/product/1

# 测试订单服务路由
curl -v http://localhost:9000/api/order/1001

# 带 Header 的请求
curl -H "Authorization: Bearer <token>" http://localhost:9000/api/user/info

# 测试跨域
curl -H "Origin: http://localhost:3000" -H "Access-Control-Request-Method: GET" \
  -X OPTIONS http://localhost:9000/api/product/1
```

---

## 3. 参数速查表

### 3.1 配置参数
| 参数 | 说明 | 默认值 |
|------|------|--------|
| spring.cloud.gateway.routes | 路由列表 | - |
| spring.cloud.gateway.default-filters | 默认过滤器 | - |
| spring.cloud.gateway.globalcors | 全局跨域 | - |
| spring.cloud.gateway.httpclient.connect-timeout | 连接超时 | 5000ms |
| spring.cloud.gateway.httpclient.response-timeout | 响应超时 | 5000ms |

---

## 4. 故障排查

### 4.1 日志查看
```bash
# 开启 Gateway 调试日志
# application.yml
logging:
  level:
    org.springframework.cloud.gateway: DEBUG
    org.springframework.http.server.reactive: DEBUG
```

### 4.2 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 请求 404 | 检查路由断言 | 确认 Path 匹配 |
| 请求超时 | 检查后端服务 | 增加 httpclient 超时 |
| 鉴权失败 | 检查 Token | 确认 JWT 密钥一致 |
| 跨域报错 | 检查 CORS 配置 | 配置 allowed-origins: "*" |

---

## 5. 参考链接

- [Spring Cloud Gateway 文档](https://docs.spring.io/spring-cloud-gateway/docs/current/reference/html/)
- [Actuator 端点](https://docs.spring.io/spring-boot/docs/current/actuator/html/)