# mall-micro-cloud 实训项目面试题库

> 基于 mall-micro-cloud 微服务商城实训项目，深度剖析项目全链路设计与实现，生成 **500+ 道专业面试题**。
> 溯源：8章Word文档 + 论微服务架构及其应用.docx + 面试场景示例.docx + 项目代码全量分析 + mall-ai/text2sql 项目

## 📂 目录结构（专业分层）

```
interview-project-qa/
├── README.md                              ← 本索引
│
├── 01-基础题库/                           ← 按业务模块的逐章题库（8章 200题）
│   ├── 01-Java基础与项目实战.md            OOP/集合/Stream/反射/AOP/设计模式
│   ├── 02-单体架构与数据库设计.md          三层架构/SPU-SKU/索引/事务/分库分表
│   ├── 03-商品服务全链路.md                DTO→Controller→Service→Mapper全链路
│   ├── 04-用户服务与安全.md                JWT/BCrypt/网关鉴权/CORS
│   ├── 05-购物车与订单.md                  Seata/状态机/支付幂等/延时关单
│   ├── 06-微服务架构与中间件.md             Nacos/Gateway/Feign/Sentinel/Seata/RocketMQ
│   ├── 07-秒杀与高并发.md                  五层防护/Redisson锁/布隆过滤器/ES
│   └── 08-分布式任务与运维.md               ElasticJob/Docker/慢SQL/OOM/灰度
│
├── 02-场景设计/                           ← 场景架构设计题（70题）
│   ├── 09-场景实战设计题.md               秒杀/分布式事务/搜索/锁/网关 10大场景
│   ├── 10-RAG智能检索与AI应用.md           RAG全链路20题（向量/混合检索/LLM）
│   ├── 14-架构设计场景题.md               双十一压测/多级缓存/分布式ID/库存演进 15题
│   ├── 18-RAG-AI专项.md                   Text2SQL四层架构/DeepSeek/SQL校验 20题
│   └── 19-SQL专项实战题库.md              SQL手写/EXPLAIN/索引设计 25题
│
├── 03-面试攻略/                           ← 面试全流程攻略（100+ 题）
│   ├── 11-面试追问链.md                   10大域×5层深挖追问链
│   ├── 12-模拟面试脚本.md                 45分钟完整面试+评分表
│   ├── 13-底层原理深挖.md                 JVM/并发/Spring核心 30题
│   ├── 13-项目亮点包装与简历话术.md        简历模板/STAR话术/避坑
│   ├── 22-软技能与项目管理.md             需求冲突/带新人/压力/职业规划 15题
│   ├── 23-高频大厂真题沙盘.md             阿里/字节/腾讯/美团 4轮模拟
│   ├── 28-简历精修.md                     简历模板+量化STAR+自查清单
│   ├── 29-自我介绍话术.md                 1/3/5分钟三版本逐字稿
│   └── 30-大厂真题变体.md                 40+变体题（换问法）
│
├── 04-深度专题/                           ← 技术深度专题（100+ 题）
│   ├── 15-中间件选型对比.md               7组对比（Nacos/ES/Seata/RMQ/Redisson）
│   ├── 17-项目流程与协作题.md             Git/CodeReview/接口规范/测试 15题
│   ├── 20-故障排查与事故复盘.md           缓存/MQ/JVM/网关故障 15题
│   ├── 21-手撕代码与系统设计.md           分布式锁/限流/雪花/LRU 15题
│   ├── 24-原理剖析思维链路图.md           10张原理链路图
│   └── 31-源码级深挖.md                   ConcurrentHashMap/Redisson/SpringAOP/RocketMQ 源码
│
└── 05-架构图集/                           ← ASCII 架构图（34张）
    ├── 16-全链路时序图集.md               12张（下单/秒杀/Seata/OAuth2/Gateway...）
    ├── 25-中间件集成应用流程图.md         8张（Nacos/Gateway/Feign/RMQ/ES/Canal/Redisson/ElasticJob）
    ├── 26-业务逻辑处理思维链图.md         8张（下单/秒杀/支付幂等/搜索/SSO...）
    ├── 27-分布式架构全景图.md             8张（服务拓扑/数据流/部署/容错/CI-CD）
    └── 附录-核心场景ASCII架构图.md        12张核心场景图
```

## 面试题模块索引

| 类别 | 文件 | 题数 | 覆盖内容 |
|------|------|------|---------|
| 🔹 基础题库 | 01-Java基础与项目实战.md | 25 | OOP、集合/Stream、反射、注解、多线程、设计模式、IoC、AOP、Lombok、JUnit |
| 🔹 基础题库 | 02-单体架构与数据库设计.md | 25 | 三层架构、SPU/SKU、分类树、联合索引、索引失效、事务隔离、分库分表、雪花算法 |
| 🔹 基础题库 | 03-商品服务全链路.md | 25 | Controller→Service→Mapper全链路、商品详情、缓存、OSS、Feign、幂等 |
| 🔹 基础题库 | 04-用户服务与安全.md | 20 | BCrypt、JWT、登录日志AOP、脱敏/加密、网关鉴权、CORS |
| 🔹 基础题库 | 05-购物车与订单.md | 25 | Mongo购物车、下单流程、Seata、状态机、支付幂等、延时关单、支付宝 |
| 🔹 基础题库 | 06-微服务架构与中间件.md | 30 | 微服务拆分、Nacos、Gateway、Feign、Sentinel、Seata、RocketMQ、链路追踪 |
| 🔹 基础题库 | 07-秒杀与高并发.md | 25 | 秒杀架构、超卖防护、Redisson锁、布隆过滤器、ES搜索、ElasticJob分片 |
| 🔹 基础题库 | 08-分布式任务与运维.md | 25 | ElasticJob、Docker部署、Nacos集群、慢SQL、OOM排查、灰度发布、CI/CD |
| 🔸 场景设计 | 09-场景实战设计题.md | 10 | 秒杀/分布式事务/搜索/锁/超时取消/网关/缓存/配置中心/熔断/K8s |
| 🔸 场景设计 | 10-RAG智能检索与AI应用.md | 20 | RAG架构、向量检索、混合检索、LLM选型、多轮对话、幻觉拦截、M-Schema |
| 🔸 场景设计 | 14-架构设计场景题.md | 15 | 双十一压测/多级缓存/分布式ID/库存演进/灰度发布/慢SQL/权限模型 |
| 🔸 场景设计 | 18-RAG-AI专项.md | 20 | Text2SQL四层架构、DeepSeek调用、SQL四层校验、自动纠错、降级 |
| 🔸 场景设计 | 19-SQL专项实战题库.md | 25 | 手写SQL、EXPLAIN、索引优化、回表/覆盖索引、分库分表 |
| 🎯 面试攻略 | 11-面试追问链.md | 10域×5层 | JWT/Redis/分布式事务/秒杀/ES/Nacos/RocketMQ/Sentinel/MySQL/微服务 |
| 🎯 面试攻略 | 12-模拟面试脚本.md | 1套 | 45-60分钟面试流程(L1-L4)+评分标准+面试官话术卡 |
| 🎯 面试攻略 | 13-底层原理深挖.md | 33 | JVM/并发/Spring核心源码级理解 |
| 🎯 面试攻略 | 13-项目亮点包装与简历话术.md | 1套 | 简历模板、STAR话术、避坑指南 |
| 🎯 面试攻略 | 22-软技能与项目管理.md | 15 | 需求冲突/带新人/压力/学习/职业规划/HR问答 |
| 🎯 面试攻略 | 23-高频大厂真题沙盘.md | 4轮 | 阿里/字节/腾讯/美团 四轮模拟+评分 |
| 🎯 面试攻略 | 28-简历精修.md | 1套 | 简历模板+量化STAR+自查清单 |
| 🎯 面试攻略 | 29-自我介绍话术.md | 3版 | 1/3/5分钟三版本逐字稿+练习方法 |
| 🎯 面试攻略 | 30-大厂真题变体.md | 40+ | 原题变体、换角度追问 |
| 🧠 深度专题 | 15-中间件选型对比.md | 35 | Nacos vs Eureka/Sentinel vs Hystrix/Seata vs TCC/RocketMQ vs Kafka 等7组 |
| 🧠 深度专题 | 17-项目流程与协作题.md | 15 | Git分支、CodeReview、接口规范、异常处理、测试策略、上线流程 |
| 🧠 深度专题 | 20-故障排查与事故复盘.md | 15 | 缓存穿透/消息堆积/Full GC/网关503/Docker退出/事故复盘STAR |
| 🧠 深度专题 | 21-手撕代码与系统设计.md | 15 | 分布式锁/限流器/幂等/雪花算法/LRU/生产者消费者/负载均衡 |
| 🧠 深度专题 | 24-原理剖析思维链路图.md | 10图 | JWT/Seata AT/Redisson/事务消息/AOP/雪花算法/缓存一致性/MP分页/Feign/Nacos |
| 🧠 深度专题 | 31-源码级深挖.md | 10 | ConcurrentHashMap/Redisson/SpringAOP/MP分页/自动配置/@Transactional/RocketMQ/ES/WebFlux/Sentinel |
| 🗺️ 架构图集 | 16-全链路时序图集.md | 12图 | 下单/秒杀/Seata AT/OAuth2/JWT/Gateway/Canal/Sentinel/ElasticJob/缓存/Docker |
| 🗺️ 架构图集 | 25-中间件集成应用流程图.md | 8图 | Nacos/Gateway/Feign+Sentinel/RocketMQ/ES/Canal/Redisson/ElasticJob |
| 🗺️ 架构图集 | 26-业务逻辑处理思维链图.md | 8图 | 下单/秒杀/支付幂等/商品搜索/库存恢复/SSO/分类树/全局异常 |
| 🗺️ 架构图集 | 27-分布式架构全景图.md | 8图 | 微服务全景/服务拓扑/数据流/Docker部署/故障隔离/秒杀削峰/一致性分级/CI-CD |
| 🗺️ 架构图集 | 附录-核心场景ASCII架构图.md | 12图 | 下单Seata/延时关单/秒杀/ES倒排/JWT鉴权/Nacos/Gateway链/ElasticJob分片/Seata状态/事务消息/异步删车/部署拓扑 |

## 总计

**500+ 道面试题 + 34 张 ASCII 架构图/流程图 + 10大域×5层追问链 + 2套模拟面试 + 简历精修 + 自我介绍3版本**，覆盖全项目全链路，每道题标注溯源文档与代码位置。

## 特色

- ✅ **溯源需求分析** — 每道题标注 Word 文档章节位置 + 具体代码文件/方法
- ✅ **三层架构全链路** — DTO→Controller→Service→Mapper 全链路剖析
- ✅ **中间件深度剖析** — 选型对比、底层原理、使用场景、踩坑记录
- ✅ **知其然更知其所以然** — 为什么选、解决了什么问题、怎么设计的
- ✅ **ASCII 架构图** — 时序图、流程图、状态图、部署拓扑图（34张）
- ✅ **场景实战设计题** — 秒杀/分布式事务/搜索/锁/网关等大场景架构设计
- ✅ **RAG + Text2SQL** — 基于 mall-ai/text2sql 真实代码的 AI 专项题
- ✅ **面试追问链** — 10大技术域×5层递进追问
- ✅ **大厂真题沙盘** — 阿里/字节/腾讯/美团 4轮完整模拟
- ✅ **源码级深挖** — ConcurrentHashMap/Redisson/SpringAOP/RocketMQ/ES 等底层源码
- ✅ **简历 + 自我介绍** — STAR量化简历模板 + 3版本自我介绍逐字稿
