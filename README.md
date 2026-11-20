# mall-micro-cloud ☁️

> 微服务电商平台 — SpringCloud Alibaba 全栈实战项目
>
> 从单体架构到微服务演进的完整实践，覆盖企业级中间件集成与分布式解决方案

---

## 🎯 专业 GOAL（岗位能力对标）

本项目的设计对标 **中高级 Java 后端工程师** 的核心能力模型，按技术深度分层：

| 层级 | 能力域 | 覆盖模块 | 权重 |
|------|--------|---------|------|
| 🥇 **分布式架构** | 微服务拆分、服务治理、分布式事务、消息队列 | mall-order-service, mall-seckill-service, Middleware | 35% |
| 🥈 **中间件深度** | Redis 缓存、ES 搜索、RocketMQ 消息、Seata 事务、Sentinel 限流 | docs/Middleware/ (11 个中间件) | 30% |
| 🥉 **业务实现** | 商品/用户/购物车/订单 CRUD、JWT 鉴权、AOP 日志 | mall-product-service, mall-user-service, mall-cart-service | 25% |
| 🏅 **工程化** | Docker 容器化、Gateway 网关、Nacos 配置中心、CI 部署 | mall-gateway, docs/docker/ | 10% |

---

## 📦 项目结构

```
mall-micro-cloud/
├── mall-api/                  # Feign 接口声明层
├── mall-common/               # 公共工具模块
├── mall-gateway/              # Spring Cloud Gateway 网关
├── mall-services/
│   ├── mall-user-service/     # 用户服务（JWT + BCrypt 鉴权）
│   ├── mall-product-service/  # 商品服务（MyBatis-Plus）
│   ├── mall-cart-service/     # 购物车服务（Redis 缓存）
│   ├── mall-order-service/    # 订单服务（Seata 分布式事务）
│   ├── mall-pay-service/      # 支付服务（RocketMQ 事务消息）
│   ├── mall-seckill-service/  # 秒杀服务（高并发 + 限流）
│   ├── mall-es-service/       # 商品搜索服务（Elasticsearch）
│   ├── mall-oss-service/      # 对象存储服务
│   ├── mall-scheduler-service/ # 分布式调度服务（XXL-Job）
│   ├── mall-consumer-service/  # 消息消费服务
│   └── mall-test-service/     # 测试服务
├── mall-exercise/             # 实训练习模块
├── docs/
│   ├── Middleware/             # 11 个中间件实战文档
│   ├── interview/             # 面试题库（9 章）
│   ├── order-cart-dev/        # 购物车订单全链路分析
│   ├── ms-dev/                # 微服务开发文档
│   ├── db-sql/                # 业务表 SQL
│   ├── docker/                # Docker 容器化部署指南
│   └── profile/               # 简历模板
└── pom.xml                    # Maven 父 POM（Spring Boot 3.3.2）
```

---

## 🏗️ 技术架构

```
┌──────────┐   ┌──────────┐   ┌──────────┐
│ 客户端     │   │ 客户端    │   │ 客户端    │
└────┬─────┘   └────┬─────┘   └────┬─────┘
     └──────────────┴──────────────┘
                │
         ┌──────┴──────┐
         │ Spring Cloud │
         │   Gateway    │  ← 统一鉴权 + 路由 + 限流
         └──────┬──────┘
                │
     ┌──────────┼──────────┐
     │          │          │
┌────┴────┐ ┌──┴───┐ ┌───┴────┐
│ 业务服务  │ │ 中间件 │ │ 基础设施 │
│ User     │ │ Redis │ │ Nacos   │
│ Product  │ │ MySQL │ │ Sentinel│
│ Order    │ │ Mongo │ │ Seata   │
│ Cart     │ │ ES    │ │ XXL-Job │
│ Pay      │ │ MQ    │ │         │
│ Seckill  │ │ Canal │ │         │
└─────────┘ └──────┘ └─────────┘
```

---

## 🚀 学习路径

### 阶段一：基础夯实（第 1 周）
- 微服务架构演进 → Nacos 注册配置 → Gateway 网关路由

### 阶段二：中间件实战（第 2-3 周）
- Redis 缓存场景 → RocketMQ 消息队列 → ES 搜索 → Seata 事务

### 阶段三：业务深度（第 4 周）
- 订单购物车全链路 → 秒杀高并发 → 面试题库刷题

---

## 🧪 技术栈

| 技术 | 用途 |
|------|------|
| Spring Boot 3.3.2 | 应用框架 |
| Spring Cloud Alibaba | 微服务生态 |
| Nacos | 注册中心 + 配置中心 |
| Spring Cloud Gateway | API 网关 |
| Sentinel | 限流熔断降级 |
| OpenFeign | 远程调用 |
| MyBatis-Plus | ORM 数据访问 |
| MySQL | 关系型数据库 |
| Redis | 缓存 + 分布式锁 |
| MongoDB | 文档数据库 |
| Elasticsearch | 搜索引擎 |
| RocketMQ | 消息队列 |
| Seata | 分布式事务 |
| XXL-Job | 分布式调度 |
| Canal | MySQL 数据同步 |
| Docker | 容器化部署 |

---

## 📄 说明

本项目为团队协作完成的微服务电商实践，涵盖服务拆分、中间件集成与高并发场景落地。
所有模块均经过本地环境联调验证，启动方式见 `docs/` 目录下各模块文档。
