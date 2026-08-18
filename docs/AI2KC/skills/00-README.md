# 🛠️ 中间件 Skills 知识库

> 为 mall-micro-cloud 微服务电商平台的 11 个中间件建立的**技能型知识库**，每个 Skill 文档 = 一个中间件的完整能力画像：核心概念 → 配置模板 → 代码示例 → 场景实战 → 面试必备 → 故障排查。

---

## 📚 索引

| # | 中间件 | 技能文档 | 关联项目模块 | 核心场景 |
|---|--------|---------|------------|---------|
| 1 | Redis | [redis-skill.md](redis-skill.md) | 购物车/会话/缓存 | 缓存穿透/击穿/雪崩、分布式锁、持久化、集群 |
| 2 | RocketMQ | [rocketmq-skill.md](rocketmq-skill.md) | 订单/支付/秒杀 | 异步解耦、事务消息、削峰填谷、顺序消息 |
| 3 | MongoDB | [mongodb-skill.md](mongodb-skill.md) | 购物车存储 | 文档建模、CRUD、聚合管道、索引、Change Streams |
| 4 | Elasticsearch | [elasticsearch-skill.md](elasticsearch-skill.md) | 商品搜索 | 倒排索引、IK 分词、DSL 查询、数据同步 |
| 5 | Seata | [seata-skill.md](seata-skill.md) | 订单/库存 | AT/TCC 分布式事务、全局锁、undo_log |
| 6 | Sentinel | [sentinel-skill.md](sentinel-skill.md) | 网关/服务 | 限流熔断降级、滑动窗口、热点防护 |
| 7 | Nacos | [nacos-skill.md](nacos-skill.md) | 所有服务 | 注册发现、配置中心、AP/CP、命名空间 |
| 8 | Gateway | [gateway-skill.md](gateway-skill.md) | 网关 | 路由断言、过滤器链、鉴权、限流 |
| 9 | OpenFeign | [openfeign-skill.md](openfeign-skill.md) | 服务间调用 | 声明式调用、负载均衡、Fallback、重试 |
| 10 | Canal | [canal-skill.md](canal-skill.md) | 数据同步 | binlog 解析、缓存同步、ES 同步 |
| 11 | XXL-Job | [xxl-job-skill.md](xxl-job-skill.md) | 调度任务 | 分布式调度、分片、路由策略、GLUE |

---

## 🎯 使用方式

- **学习**：按顺序阅读每个 skill，从「一句话定位」到「面试必备」层层递进
- **开发**：遇到对应中间件问题时，直接查阅该 skill 的「配置模板」和「代码示例」
- **面试**：重点复习每个 skill 的「面试必备」部分，覆盖 90% 高频考点
- **排障**：生产环境出问题时，参照「故障排查」章节快速定位

## 🔗 关联文档

- 实战练习：`docs/Middleware/`（11 个中间件的深度实战题）
- CLI 速查：`docs/cli/`（每个中间件的命令行快速参考）
- 面试题库：`docs/interview/`（250 道选择题 + 简答题）
