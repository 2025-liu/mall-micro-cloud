# 🖥️ 中间件 CLI 速查手册

> 为 mall-micro-cloud 微服务电商平台的 11 个中间件建立的**命令行快速参考**，每个 CLI 文档 = 安装部署 → 常用命令 → 参数速查 → 故障排查 → 运维脚本 的完整命令行手册。

---

## 📚 索引

| # | 中间件 | CLI 文档 | 关联项目模块 | 核心命令 |
|---|--------|---------|------------|---------|
| 1 | Redis | [redis-cli.md](redis-cli.md) | 购物车/会话/缓存 | redis-cli、redis-server、redis-benchmark |
| 2 | RocketMQ | [rocketmq-cli.md](rocketmq-cli.md) | 订单/支付/秒杀 | mqadmin、mqnamesrv、mqbroker |
| 3 | MongoDB | [mongodb-cli.md](mongodb-cli.md) | 购物车存储 | mongosh、mongod、mongodump |
| 4 | Elasticsearch | [elasticsearch-cli.md](elasticsearch-cli.md) | 商品搜索 | curl REST API、elasticsearch-plugin |
| 5 | Seata | [seata-cli.md](seata-cli.md) | 订单/库存 | seata-server、seata.sql |
| 6 | Sentinel | [sentinel-cli.md](sentinel-cli.md) | 网关/服务 | sentinel-dashboard、java -jar |
| 7 | Nacos | [nacos-cli.md](nacos-cli.md) | 所有服务 | startup.sh、curl OpenAPI |
| 8 | Gateway | [gateway-cli.md](gateway-cli.md) | 网关 | curl 路由测试、gateway 日志 |
| 9 | OpenFeign | [openfeign-cli.md](openfeign-cli.md) | 服务间调用 | curl 调用、Feign 日志 |
| 10 | Canal | [canal-cli.md](canal-cli.md) | 数据同步 | canal-server、canal-adapter |
| 11 | XXL-Job | [xxl-job-cli.md](xxl-job-cli.md) | 调度任务 | xxl-job-admin、xxl-job-executor |

---

## 🎯 使用方式

- **部署**：按「安装部署」章节执行命令行完成中间件启动
- **日常运维**：使用「常用命令」章节进行日常管理
- **排障**：生产环境出问题时，参照「故障排查」章节快速定位
- **自动化**：参照「运维脚本」章节编写自动化脚本

## 🔗 关联文档

- 技能文档：`docs/skills/`（每个中间件的完整能力画像）
- 实战练习：`docs/Middleware/`（11 个中间件的深度实战题）
