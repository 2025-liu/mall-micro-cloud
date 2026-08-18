# OpenFeign CLI 速查手册

> **一句话定位**：OpenFeign 是声明式 REST 客户端，本手册覆盖 Feign 接口调试、日志、排障全流程命令。
> **主要命令**：curl / Actuator / Feign 日志
> **关联项目模块**：mall-api、所有微服务模块

---

## 1. 常用命令

### 1.1 调试 Feign 接口
```bash
# 开启 Feign 日志
# application.yml
logging:
  level:
    itcast.cloud.mall.api: DEBUG

# 日志级别说明
# NONE: 不记录（默认）
# BASIC: 记录 Method + URL + 状态码 + 耗时
# HEADERS: 记录 BASIC + 请求/响应头
# FULL: 记录 HEADERS + 请求/响应体
```

### 1.2 健康检查
```bash
# 检查目标服务是否正常
curl http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=mall-product-service
```

---

## 2. 参数速查表

### 2.1 配置参数
| 参数 | 说明 | 默认值 |
|------|------|--------|
| connect-timeout | 连接超时 | 5000ms |
| read-timeout | 读取超时 | 10000ms |
| logger-level | 日志级别 | NONE |
| compression.request.enabled | 请求压缩 | false |
| compression.response.enabled | 响应压缩 | false |
| circuitbreaker.enabled | 断路器 | true |

---

## 3. 故障排查

### 3.1 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 调用失败 | 检查服务注册 | 确认 Nacos 注册 |
| 超时异常 | 查看日志 | 增加超时配置 |
| 404 错误 | 检查路径 | 确认 Feign 路径匹配 |
| 降级触发 | 查看 Fallback 日志 | 检查后端服务 |

---

## 4. 参考链接

- [Spring Cloud OpenFeign 文档](https://docs.spring.io/spring-cloud-openfeign/docs/current/reference/html/)