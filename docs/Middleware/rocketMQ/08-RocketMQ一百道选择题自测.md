# RocketMQ 深度学习自测 100 题（00–03 文档配套）

> **编写说明**：本题库严格依据当前目录下 00–03 四份文档内容编制，用于检验学习效果。
>
> **覆盖范围**：
> - 00-README 总览（前置环境、学习路径、四类测试）→ 第 1–10 题
> - 01 选型与价值剖析（异步化 / 解耦 / 选型）→ 第 11–35 题
> - 02 架构原理深挖（NameServer / Broker 主从 / Topic 队列 / 消费者组）→ 第 36–70 题
> - 03 Spring Cloud Stream 整合（四层模型 / StreamBridge / 函数式消费）→ 第 71–100 题

## 使用方式

1. 先不看答案，逐题作答，记录不确定的题号；
2. 点击 `点击查看答案` 折叠块核对；
3. 对照文末「答案速查表」统计正确率；
4. 答错的题回到对应文档原文（题后已标注来源小节）复习。

---

## 第一部分：总览与前置环境（00-README，第 1–10 题）

### 第 1 题
本练习集是基于《第七章 云商城购物车和订单服务的设计与实现》文档的哪个章节重构而成？

- A. 7.2 购物车设计
- B. 7.3 订单服务实现
- C. 7.4 消息队列
- D. 7.5 缓存设计

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：练习集基于「7.4 消息队列」章节重构，由「讲解型」改造为「场景驱动 + 编码落地 + 四类测试验收」的实战练习。（来源：00-README 编写说明）
</details>

### 第 2 题
本练习集适用并围绕的技术栈版本是？

- A. RocketMQ 4.x + Spring Cloud Stream 3.x
- B. RocketMQ 5.x + Spring Cloud Stream 4.x
- C. RocketMQ 5.x + Kafka Stream
- D. Kafka 3.x + Spring Cloud Stream 4.x

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：练习集基于「RocketMQ 5.x + Spring Cloud Stream 4.x」，对应 Spring Cloud Alibaba 微服务商城项目。（来源：00-README 适用场景）
</details>

### 第 3 题
本练习集一共包含多少道实战题？

- A. 10 道
- B. 18 道
- C. 24 道
- D. 30 道

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：24 道，分布在 7 个文件中，从选型、架构、Stream 整合、高级特性、可靠性、事务消息到异步删购物车综合实战。（来源：00-README 24 题总览表）
</details>

### 第 4 题
前置环境中，RocketMQ NameServer 对外映射的端口是？

- A. 10911
- B. 9876
- C. 10909
- D. 8080

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：NameServer 默认监听 9876 端口；`docker run` 中 `-p 9876:9876` 暴露。（来源：00-README 前置环境）
</details>

### 第 5 题
RocketMQ Broker 对外服务（消息收发）端口是？

- A. 10911
- B. 9876
- C. 3306
- D. 6379

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：Broker 默认端口 10911（remoting server），`-p 10911:10911` 暴露。（来源：00-README 前置环境）
</details>

### 第 6 题
Web 控制台容器将内部 8080 映射到宿主机的端口是？

- A. 8080
- B. 9999
- C. 9876
- D. 9092

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`docker run -d --name rmqadmin -p 9999:8080`，浏览器访问 IP:9999。（来源：00-README 前置环境）
</details>

### 第 7 题
若控制台 Topic 下看不到消息，最常见的原因是什么？

- A. Broker 未启动
- B. 生产者组未配置
- C. 时钟不同步
- D. 消费者未启动

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：文档明确提示「多半是时钟不同步」，可用 `ntpdate -u ntp.aliyun.com && hwclock --systohc` 校准。（来源：00-README 环境注意）
</details>

### 第 8 题
练习集宣称的「四类测试」中，不包含下列哪一项？

- A. 单元测试
- B. 回归测试
- C. 压力测试
- D. 中间件使用测试（Testcontainers）

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：四类测试 = 单元测试（JUnit5 + Mockito）、回归测试（JUnit5 测试套件）、冒烟测试（curl + Shell）、中间件使用测试（Testcontainers）。（来源：00-README 测试技术栈说明）
</details>

### 第 9 题
中间件测试推荐用什么技术自动启动 RocketMQ 容器？

- A. Docker Compose
- B. Testcontainers
- C. VirtualBox
- D. minikube

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：中间件测试提供双方案，方案 A（推荐 CI）用 Testcontainers（rocketmq + redis）自动起容器，方案 B 连本地真实 Docker RocketMQ。（来源：00-README 测试技术栈）
</details>

### 第 10 题
推荐学习路径中，紧跟「Stream 整合（练习 8–10）」之后的一步是？

- A. 架构原理
- B. 高级特性
- C. 事务消息
- D. 综合实战

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：路径为 选型 → 架构 → Stream 整合 → **高级特性** → 可靠性 → 事务消息 → 综合实战。（来源：00-README 推荐学习路径）
</details>

---

## 第二部分：选型与价值（01 文档，第 11–35 题）

### 第 11 题
同步订单创建链路中，下列哪一项不属于「用户必须同步等待」的核心环节？

- A. 订单校验与写入 DB（20ms）
- B. 增加积分（100ms）
- C. 校验参数
- D. 订单主表写入

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：积分、优惠券、通知等是后置环节，用户只关心「订单是否创建成功」，不必同步等待。真正串行的只有校验 + 写订单表（20ms）。（来源：练习1 场景需求）
</details>

### 第 12 题
异步化后，用户感知耗时从 220ms 降至多少？

- A. 20ms
- B. 25ms
- C. 50ms
- D. 30ms

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：同步耗时 20+30+50+100+20=220ms；异步后仅 校验+写订单表(20ms) + 发 MQ(5ms) = 25ms。（来源：练习1 思维链）
</details>

### 第 13 题
异步化采用的核心机制是生产者-消费者模式中的哪一种？

- A. Request-Reply
- B. Fire-and-Forget
- C. Callback
- D. Polling

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：订单服务只负责创建订单并发送事件，不关心事件何时被消费，即「发后即忘」。（来源：练习1 抽象概念提取）
</details>

### 第 14 题
关于异步化的理论依据，下列说法正确的是？

- A. 追求强一致（CP）
- B. 引入 MQ 后仍要求所有后置服务同步完成
- C. 本质是选择最终一致性（BASE 理论）
- D. 与 CAP 无关

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：同步调用追求强一致（CP），异步化本质选择「最终一致性」（BASE）——订单写表 + 发消息，后置服务各自保证处理成功。（来源：练习1 原理剖析）
</details>

### 第 15 题
根据 Amdahl 定律，订单创建链路中真正必须串行的部分是？

- A. 扣减库存
- B. 发放优惠券
- C. 校验 + 写订单表（20ms）
- D. 发送通知

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：系统响应时间受限于必须串行的部分，订单创建中串行的只有「校验+写订单表」20ms，其余 200ms 可并行化后置。（来源：练习1 Amdahl 定律）
</details>

### 第 16 题
异步化后，同样 1000 QPS 下订单服务 Tomcat 线程占用从约 200 个降至约多少？

- A. 25 个
- B. 50 个
- C. 100 个
- D. 10 个

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：同步时一个线程阻塞 200ms，1000 QPS 需 200 线程；异步后只阻塞 25ms，仅需 25 线程，线程利用率提升 8 倍。（来源：练习1 原理剖析）
</details>

### 第 17 题
练习1 中 StreamBridge 发送订单事件使用的 binding 名称是？

- A. order-event
- B. order-event-out-0
- C. orderOutput-out-0
- D. order-event-in-0

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：代码中为 `streamBridge.send("order-event-out-0", event)`，符合 `{function}-out-{index}` 规范。（来源：练习1 具体实现）
</details>

### 第 18 题
练习1 中 `streamBridge.send` 返回 false 时的处理方式是？

- A. 忽略并继续
- B. 只记录日志
- C. 抛异常使订单事务回滚
- D. 重试 3 次后继续

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：扣减库存属于核心操作，练习1 中发送失败即 `throw new RuntimeException("消息发送失败，订单已回滚")`，配合 `@Transactional(rollbackFor = Exception.class)` 回滚。（来源：练习1 具体实现、单元测试）
</details>

### 第 19 题
练习1 推荐的消费幂等唯一键是？

- A. userId + 时间
- B. 订单号 + 事件类型
- C. skuId
- D. totalAmount

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：关键决策点表明确「用订单号+事件类型做唯一键」，事件中预留 `eventId` 用于幂等去重。（来源：练习1 关键决策点）
</details>

### 第 20 题
解耦的本质是把直接依赖（同步 RPC）转化为？

- A. 缓存依赖
- B. 间接依赖（异步消息）
- C. 数据库依赖
- D. 本地调用

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：解耦将直接依赖（同步 RPC）转化为间接依赖（异步消息），订单服务不再依赖购物车服务的实时可用性。（来源：练习2 抽象概念提取）
</details>

### 第 21 题
关于 Hystrix 线程隔离与 MQ 隔离的区别，下列说法正确的是？

- A. 两者完全等价
- B. Hystrix 是「延迟联系」，MQ 是「切断联系」
- C. Hystrix 是「切断联系」，MQ 是「延迟联系」
- D. 两者都基于消息队列

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：Hystrix 舱壁模式是「熔断+降级」——故障时主动断开返回降级结果（切断联系）；MQ 隔离是「异步+缓冲」——故障时消息堆积、恢复后继续消费（延迟联系）。（来源：练习2 原理剖析）
</details>

### 第 22 题
服务 SLA 为 99.9% 时，每月宕机时间约为？

- A. 43 分钟
- B. 8.7 小时
- C. 52 分钟
- D. 5 分钟

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：文档原文：购物车服务 SLA 99.9%（月宕机 43 分钟），订单服务可用性随之被拖到 99.9%。（来源：练习2 耦合的代价）
</details>

### 第 23 题
练习2 中购物车同步事件发送失败时，订单服务的处理是？

- A. 抛异常回滚订单
- B. 记录 warn 日志，由定时任务补偿，不影响主流程
- C. 阻塞重试
- D. 同步降级为 Feign 调用

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：发送失败不抛异常（`log.warn("...将依赖定时任务补偿")`），购物车同步属非关键链路，不影响下单主流程。（来源：练习2 具体实现 关键步骤2）
</details>

### 第 24 题
CartSyncConsumer 中幂等性校验调用的是？

- A. `cartService.isSyncCompleted(eventId)`
- B. Redis `setnx`
- C. 数据库唯一索引
- D. `eventId == null` 判断

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：消费者先 `isSyncCompleted(eventId)`，已处理则跳过，处理后再 `markSyncCompleted(eventId)`。（来源：练习2 具体实现 关键步骤4）
</details>

### 第 25 题
练习2 的核心目标是？

- A. 提升下单吞吐量
- B. 购物车服务宕机不影响下单主流程
- C. 保证强一致
- D. 减少消息体大小

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：练习2 主题即「解耦与故障隔离」——购物车服务宕机时，用户仍能用前端缓存的购物车数据下单。（来源：练习2 场景需求）
</details>

### 第 26 题
解耦后订单服务可用性从 99.9% 提升到 99.99%+，全年不可用时间约为？

- A. 8.7 小时
- B. 52 分钟
- C. 43 分钟
- D. 24 小时

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：99.9% 全年宕机 8.7 小时，99.99% 全年宕机约 52 分钟。（来源：练习2 架构师点评）
</details>

### 第 27 题
练习2 中购物车同步消费者使用的注解是？

- A. `@Bean Consumer`
- B. `@RocketMQMessageListener`
- C. `@StreamListener`
- D. `@EnableBinding`

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`@RocketMQMessageListener(topic="cart-sync", consumerGroup="cart-sync-group", consumeThreadMax=10)` + 实现 `RocketMQListener<CartSyncEvent>`。（来源：练习2 具体实现）
</details>

### 第 28 题
RocketMQ 单机吞吐量可达到？

- A. 1 万 TPS
- B. 5 万 TPS
- C. 10 万+ TPS
- D. 100 万 TPS

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：RocketMQ 单机吞吐 10 万+ TPS，是 RabbitMQ、ActiveMQ 的 10 倍，与 Kafka 持平。（来源：练习3 架构师点评）
</details>

### 第 29 题
吞吐量受限在 1 万级、但可靠性强的中间件是？

- A. ActiveMQ
- B. RabbitMQ
- C. RocketMQ
- D. Kafka

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：RabbitMQ 优先保证可靠性（不丢消息），但吞吐受限（1 万级），适合「量不大但必须可靠」的场景。（来源：练习3 CAP 剖析）
</details>

### 第 30 题
选型决策树中，「高吞吐 + 大数据场景」应选择？

- A. RocketMQ
- B. RabbitMQ
- C. ActiveMQ
- D. Kafka

<details>
<summary>点击查看答案</summary>

**答案**：D
**解析**：决策树：高吞吐 → 大数据场景 → Kafka（大数据日志采集）。（来源：练习3 决策树）
</details>

### 第 31 题
下列哪种能力是 RocketMQ 独有、而 RabbitMQ 与 Kafka 均不具备的？

- A. 死信队列
- B. 消息回溯
- C. 事务消息
- D. 顺序消息

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：功能对比表：事务消息仅 RocketMQ 为 Y（ActiveMQ/RabbitMQ/Kafka 均 N）。消息回溯 Kafka 也有，死信 RabbitMQ 也有，顺序 RabbitMQ/Kafka 也有。（来源：练习3 功能特性对比表）
</details>

### 第 32 题
功能对比表中，支持「消息轨迹」的中间件是？

- A. 仅 RocketMQ
- B. RocketMQ 和 Kafka
- C. 全部支持
- D. 都不支持

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：消息轨迹仅 RocketMQ 为 Y，其余均 N。（来源：练习3 功能特性对比表）
</details>

### 第 33 题
选型评估维度中，权重最高的是？

- A. 功能性 20%
- B. 运维成本 15%
- C. 吞吐量 25%（与可靠性并列最高）
- D. 社区活跃度 10%

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：吞吐量 25% 与可靠性 25% 并列最高，随后是功能性 20%、运维 15%、社区 10%、Java 生态 5%。（来源：练习3 评估指标体系）
</details>

### 第 34 题
选型决策树中，「低吞吐 + 高可靠」应选择？

- A. RocketMQ
- B. RabbitMQ
- C. ActiveMQ
- D. Kafka

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：决策树：不需要高吞吐 → 强可靠 → RabbitMQ；不要求可靠 → ActiveMQ。（来源：练习3 决策树）
</details>

### 第 35 题
加权评分后，RocketMQ 的总分约为？

- A. 3.75
- B. 4.75
- C. 3.45
- D. 5.00

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：RocketMQ 4.75（吞吐5×25% + 可靠5×25% + 功能5×20% + 运维4×15% + 社区4×10% + Java5×5%）；RabbitMQ 3.75、Kafka 3.45、ActiveMQ 2.70。（来源：练习3 打分表）
</details>

---

## 第三部分：架构原理（02 文档，第 36–70 题）

### 第 36 题
NameServer 维护的核心映射表中，哪一张表由 Consumer 上报？

- A. Broker 地址表
- B. Topic 路由表
- C. 消费者订阅关系
- D. 消息索引表

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：三张表——Broker 地址表（Broker 注册）、Topic 路由表（Broker 注册）、消费者订阅关系（Consumer 上报，Broker 过滤用）。（来源：练习4 核心概念）
</details>

### 第 37 题
Broker 向 NameServer 发送心跳的间隔是？

- A. 10s
- B. 30s
- C. 60s
- D. 120s

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：Broker 每 30 秒向所有 NameServer 发送心跳包（含自身地址、路由信息）。（来源：练习4 心跳机制细节）
</details>

### 第 38 题
NameServer 扫描 Broker 列表、检查超时的间隔是？

- A. 10s
- B. 30s
- C. 60s
- D. 5s

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：NameServer 每 10 秒扫描一次 Broker 列表。（来源：练习4 心跳机制细节）
</details>

### 第 39 题
Broker 心跳超时多少秒会被 NameServer 剔除？

- A. 30s
- B. 60s
- C. 120s
- D. 300s

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：120 秒未收到心跳则标记为不可用并剔除。30s 心跳 + 120s 超时 = 最多 150s 发现宕机。（来源：练习4 心跳机制细节）
</details>

### 第 40 题
RocketMQ 弃用 ZooKeeper、自研 NameServer 的原因中，不包括下列哪一项？

- A. ZK 强一致性对心跳场景是「过度设计」
- B. ZK 存在脑裂问题
- C. ZK 运维复杂度高
- D. ZK 无法做注册中心

<details>
<summary>点击查看答案</summary>

**答案**：D
**解析**：ZK 完全能做注册中心（早期版本就基于 ZK），弃用是因为强一致过度设计、脑裂、运维复杂三大问题。（来源：练习4 从 ZooKeeper 到 NameServer）
</details>

### 第 41 题
NameServer 默认监听的端口是？

- A. 10911
- B. 9876
- C. 10909
- D. 8848

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：NameServer 监听 9876 端口，等待 Broker 与客户端的连接请求。（来源：练习4 详细设计）
</details>

### 第 42 题
关于 NameServer 的设计，下列说法错误的是？

- A. 放弃强一致，追求最终一致 + 高可用
- B. 每个节点独立维护路由表
- C. Broker 只需向主 NameServer 注册
- D. 只要有一个 NameServer 活着，路由信息就可读

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：Broker 向**所有** NameServer 同时注册，任一 NameServer 宕机不影响路由注册，保证高可用。（来源：练习4 设计决策）
</details>

### 第 43 题
Producer 获取路由后本地缓存，默认每隔多少秒刷新一次？

- A. 10s
- B. 30s
- C. 120s
- D. 60s

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：客户端缓存路由信息，定期更新（默认 30s），避免每次发送都请求 NameServer。（来源：练习4 路由发现步骤）
</details>

### 第 44 题
「客户端心跳 + 服务端超时剔除」相比 ZK 的 Session 机制，主要优势是？

- A. 保证强一致
- B. 避免 Session 机制带来的复杂性
- C. 延迟更低
- D. 数据不丢失

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：ZK 的 Session 超时机制（默认 40s）与 Broker 心跳（30s）需精细调优易误判；NameServer 的心跳+超时剔除更简单可靠。（来源：练习4 ZooKeeper 运维复杂度）
</details>

### 第 45 题
RocketMQ 保证消息不丢失的两道防线是？

- A. 主从复制 + 消费者重试
- B. 刷盘（内存→磁盘）+ 复制（Master→Slave）
- C. 同步双写 + 幂等
- D. 事务消息 + 死信队列

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：第一道防线刷盘（内存→磁盘），第二道防线复制（Master→Slave），两道独立维度可灵活组合。（来源：练习5 抽象概念提取）
</details>

### 第 46 题
同步刷盘（SYNC_FLUSH）相对异步刷盘，吞吐约为？

- A. 相同
- B. 高 3 倍
- C. 低约 1/3
- D. 高 10 倍

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：同步刷盘可靠性极高但吞吐低（约 1/3）；异步刷盘吞吐高（约 3x）但可能丢消息。（来源：练习5 刷盘策略表）
</details>

### 第 47 题
同步刷盘为什么慢？

- A. 需要等待 Slave 确认
- B. `FileChannel.force(true)` 需等待操作系统确认数据写入持久化存储
- C. 需要序列化两次
- D. 需要加分布式锁

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：异步刷盘只写 PageCache 由操作系统批量刷盘；同步刷盘 `FileChannel.force(true)` 需等待 OS 确认写入磁盘或 NVRAM。（来源：练习5 刷盘原理）
</details>

### 第 48 题
金融、支付、对账场景应选择的组合是？

- A. 同步刷盘 + 异步复制
- B. 异步刷盘 + 同步复制
- C. 异步刷盘 + 异步复制
- D. 同步刷盘 + 同步复制

<details>
<summary>点击查看答案</summary>

**答案**：D
**解析**：同步刷盘 + 同步复制是唯一保证「Master 宕机不丢 + Slave 升 Master 不丢」的组合，虽吞吐最低但必须用于金融场景。（来源：练习5 四种组合分析）
</details>

### 第 49 题
四种「刷盘 + 复制」组合的可靠性排序正确的是？

- A. 同步+同步 > 同步+异步 > 异步+同步 > 异步+异步
- B. 同步+异步 > 同步+同步 > 异步+同步 > 异步+异步
- C. 异步+同步 > 同步+同步 > 同步+异步 > 异步+异步
- D. 四种完全相同

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：同步刷盘+同步复制（金融，不丢）> 同步刷盘+异步复制（核心交易，Master 数据完整）> 异步刷盘+同步复制（高吞吐+主从切换保障）> 异步刷盘+异步复制（日志，容忍丢失）。（来源：练习5 四种组合表）
</details>

### 第 50 题
「异步刷盘 + 同步复制」下 Master 宕机可能丢消息的原因是？

- A. Slave 未复制
- B. Master 内存中的数据尚未刷盘就宕机
- C. 生产者超时
- D. 消费者未确认

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：场景 C：Master 内存中收到消息、Slave 复制成功，但 Master 没来得及刷盘就宕机，内存数据丢失。（来源：练习5 场景 C）
</details>

### 第 51 题
broker.conf 中 `brokerId` 的语义是？

- A. 0=Master，>0=Slave
- B. 0=Slave，>0=Master
- C. 随机分配
- D. 表示机房编号

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：`brokerId`：0=Master，>0=Slave；主从使用相同 brokerName。（来源：练习5 配置模板）
</details>

### 第 52 题
RocketMQ 主从切换（手动）的步骤是？

- A. 直接重启 Master
- B. 修改 Slave 的 brokerRole 为 SYNC_MASTER、brokerId 为 0，重启 Slave
- C. 删除 Slave 数据
- D. 重启 NameServer

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：修改 Slave 配置 brokerRole=SYNC_MASTER、brokerId=0，重启使 Slave 成为新 Master，Producer 自动通过 NameServer 发现。（来源：练习5 故障切换）
</details>

### 第 53 题
同步复制相对异步复制，增加的主要开销是？

- A. 磁盘 IO
- B. 一次跨机 RTT
- C. 序列化
- D. 内存拷贝

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：同步复制 Master 等 Slave 确认，增加一次跨机 RTT（约 0.5-2ms 内网）。（来源：练习5 复制策略表、架构师点评）
</details>

### 第 54 题
「异步刷盘 + 异步复制」适用于哪种场景？

- A. 支付对账
- B. 订单状态变更
- C. 日志、监控等可丢失场景
- D. 库存扣减

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：异步+异步追求吞吐、容忍少量丢失，适用于日志、监控等可丢失场景。（来源：练习5 四种组合表、架构师点评）
</details>

### 第 55 题
RocketMQ 中消息存储和传输的最小单元是？

- A. Topic
- B. MessageQueue
- C. Broker
- D. CommitLog

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：Topic 是逻辑概念，真正存储和传输消息的最小单元是 MessageQueue。（来源：练习6 核心概念）
</details>

### 第 56 题
「一个队列只能被同组一个消费者消费」的根本原因是？

- A. 队列容量限制
- B. 保证同队列顺序消费
- C. 减少 Broker 负载
- D. 简化路由计算

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：多消费者同时消费一个队列需加锁或分布式协调；同队列单消费者 = 天然顺序，是 RocketMQ 的选择。（来源：练习6 顺序保证）
</details>

### 第 57 题
Topic 队列数的经验公式是？

- A. 预期消费 TPS × 单消费者 TPS
- B. 预期消费 TPS ÷ 单消费者 TPS
- C. 消费者数 × 2
- D. 固定 4

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：队列数 = 预期消费 TPS / 单消费者 TPS。例：单消费者 500 TPS、预期 2000 TPS，队列数 = 4。（来源：练习6 队列数决定）
</details>

### 第 58 题
4 队列、3 消费者时，消费者的队列分配情况是？

- A. 消费者 C 空闲
- B. 消费者 C 处理 2 个队列（q2、q3）
- C. 消费者 C 处理全部 4 个队列
- D. 每个消费者各处理 1 个队列，1 个队列空闲

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：4 队列 3 消费者，平均分配后消费者 C 处理 2 个队列（q2,q3），A、B 各 1 个队列。（来源：练习6 思维链）
</details>

### 第 59 题
6 消费者、4 队列时，空闲消费者数量是？

- A. 0
- B. 2
- C. 4
- D. 6

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：消费者数 > 队列数时，只有 4 个消费者活跃，2 个空闲，存在资源浪费。（来源：练习6 队列与消费者关系表）
</details>

### 第 60 题
用命令行创建 Topic 并指定读写队列数的命令是？

- A. `mqadmin createTopic`
- B. `mqadmin updateTopic -n <ns> -c DefaultCluster -t order_topic -r 4 -w 4`
- C. `mqadmin topicRoute`
- D. `producer.createQueue`

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`updateTopic` 用 `-r`（读队列）与 `-w`（写队列）指定队列数；也可 Web 控制台或自动创建（默认 4 队列）。（来源：练习6 步骤1）
</details>

### 第 61 题
保证同一订单的消息进入同一队列（顺序路由）的方法是？

- A. 使用默认轮询
- B. 自定义 MessageQueueSelector，按 orderId 对队列数取模
- C. 使用单队列
- D. 增大队列数

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：练习6 用 `producer.send(msg, (mqs,msg,arg) -> mqs.get(id % mqs.size()), orderId)` 使同一订单消息进同一队列。（来源：练习6 sendWithOrderSelector）
</details>

### 第 62 题
关于队列数，下列说法错误的是？

- A. 顺序消息场景一旦 Topic 创建，队列数不可减少（只能增加）
- B. 队列数设为消费者数的 1-2 倍较合适
- C. 队列数越多越好
- D. 队列过多会增加 Broker 文件句柄与 Rebalance 时间压力

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：队列数不是越多越好——每队列需独立 ConsumeQueue 文件（约 20 个文件描述符），过多导致句柄压力和 Rebalance 时间增长。（来源：练习6 架构师点评）
</details>

### 第 63 题
CLUSTERING（集群消费）模式下，一条消息会被？

- A. 组内所有消费者各消费一次
- B. 组内一个消费者消费一次
- C. 随机消费多次
- D. 不被消费

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：集群模式下同组消费者共同消费 Topic 下所有队列，每条消息只被组内一个实例处理，是默认模式。（来源：练习7 CLUSTERING）
</details>

### 第 64 题
BROADCASTING（广播消费）模式下，一条消息会被？

- A. 组内一个消费者消费一次
- B. 组内每个消费者各消费一次
- C. 不被消费
- D. 只消费一次

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：广播模式下每个消费者实例独立消费所有队列，每条消息被组内每个实例各处理一次。（来源：练习7 BROADCASTING）
</details>

### 第 65 题
CLUSTERING 模式下，消费位点（offset）由谁持久化？

- A. 消费者本地文件
- B. Broker（`consumerOffset.json`）
- C. NameServer
- D. Redis

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：CLUSTERING 模式位点由 Broker 持久化，存放在 `${storeRoot}/config/consumerOffset.json`。（来源：练习7 消费位点、冒烟测试）
</details>

### 第 66 题
BROADCASTING 模式下，消费位点存储在哪里？

- A. Broker
- B. 消费者本地文件
- C. NameServer
- D. 数据库

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：广播模式位点由消费者本地持久化（本地文件），消费者换机器会丢失位点，需注意。（来源：练习7 详细设计、架构师点评）
</details>

### 第 67 题
下列哪一项会触发 Rebalance（重平衡）？

- A. 消费者组内实例数量变化（上线/下线）
- B. 消息开始堆积
- C. 生产者重启
- D. 修改消息 Tag

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：消费者上线、下线、订阅关系变化都会触发 Rebalance，重新分配队列。（来源：练习7 Rebalance 触发）
</details>

### 第 68 题
Rebalance 可能导致短暂重复消费，因此消费者业务逻辑必须？

- A. 快速
- B. 幂等
- C. 串行
- D. 无状态

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：队列重新分配后新消费者可能从旧位点开始，导致部分消息重复处理，业务必须做幂等（如 Redis SETNX 或唯一键）。 （来源：练习7 为什么 Rebalance 导致重复消费）
</details>

### 第 69 题
新消费者组默认的消费起始位置是？

- A. CONSUME_FROM_FIRST_OFFSET
- B. CONSUME_FROM_LAST_OFFSET
- C. CONSUME_FROM_TIMESTAMP
- D. 随机

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：新组默认从最新消息开始消费（CONSUME_FROM_LAST_OFFSET）；若需消费历史数据，手动设为 FIRST 或控制台重置位点。（来源：练习7 架构师点评）
</details>

### 第 70 题
消息消费后不立即删除，原因不包括下列哪一项？

- A. 支持回溯消费
- B. 支持死信重试
- C. 支持消息轨迹查询
- D. 减少磁盘占用

<details>
<summary>点击查看答案</summary>

**答案**：D
**解析**：消息在 CommitLog 中的存留期由 `fileReservedTime` 控制（默认保留 72 小时），不立即删除是为了回溯消费、死信重试、轨迹查询，与减少磁盘占用无关。（来源：练习7 消费位点、01 架构师点评）
</details>

---

## 第四部分：Spring Cloud Stream（03 文档，第 71–100 题）

### 第 71 题
Spring Cloud Stream 四层抽象模型，从上到下的顺序是？

- A. Binder → Binding → 业务代码 → 外部中间件
- B. 业务代码 → Binding → Binder → 外部中间件
- C. 业务代码 → Binder → Binding → 外部中间件
- D. Binding → 业务代码 → Binder → 外部中间件

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：自上而下：业务代码（@Bean Consumer / StreamBridge）→ Binding（通道绑定）→ Binder（中间件适配）→ 外部中间件。（来源：练习8 四层模型图）
</details>

### 第 72 题
Binder 层主要体现了哪种设计模式？

- A. 单例模式
- B. 适配器模式
- C. 建造者模式
- D. 模板方法模式

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：每种中间件对应一个 Binder 实现（RocketMQMessageChannelBinder / KafkaBinder），将 MessageChannel 映射为中间件原生概念，即适配器模式。（来源：练习8 Binder 层）
</details>

### 第 73 题
Binding 层的核心作用是？

- A. 管理连接生命周期
- B. 将逻辑通道名映射到物理目的地，配置外置
- C. 序列化消息
- D. 实现消息重试

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：Binding 是一个配置单元，把逻辑通道名（如 testOutput-out-0）映射到物理目的地（destination: testA），并承载 group、consumer、producer 等配置。（来源：练习8 Binding 层）
</details>

### 第 74 题
Binding 的命名规范是？

- A. `{function}-{in|out}-{index}`
- B. `{topic}-{group}`
- C. `{service}-{channel}`
- D. `{name}-{type}`

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：如 testOutput-out-0、testInput-in-0，`in` 为消费者通道、`out` 为生产者通道。（来源：练习8 命名规范）
</details>

### 第 75 题
把消息中间件从 RocketMQ 切换到 Kafka 时，需要改动的是？

- A. 所有 Java 业务代码
- B. 仅 Binder 依赖与配置，Java 代码不动
- C. Binding 的 destination
- D. 消费者逻辑

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：只需 ①改 pom.xml Binder 依赖 ②改 yml 连接配置，Binding 的 destination（业务概念）保持不变，Java 代码一行不改。（来源：练习8 核心价值）
</details>

### 第 76 题
RocketMQ 对应的 Binder 实现类是？

- A. KafkaMessageChannelBinder
- B. RocketMQMessageChannelBinder
- C. RabbitMessageChannelBinder
- D. StreamBridge

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：RocketMQ 对应 `RocketMQMessageChannelBinder`，Kafka 对应 `KafkaMessageChannelBinder`。（来源：练习8 Binder 层）
</details>

### 第 77 题
业务代码生产消息（Output）使用的统一 API 是？

- A. `MessageChannel.send`
- B. `StreamBridge.send`
- C. `RocketMQTemplate.send`
- D. `KafkaTemplate.send`

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：业务通过 `StreamBridge.send(bindingName, payload)` 生产，面向 Spring Messaging 编程模型，与具体中间件解耦。（来源：练习8 Input/Output）
</details>

### 第 78 题
四层抽象层带来的性能损耗约为？

- A. 0.1-0.5ms/消息
- B. 5ms/消息
- C. 10ms/消息
- D. 无损耗

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：损耗主要来自 MessageChannel 的 AOP 拦截和序列化转换，约 0.1-0.5ms/消息，生产环境可忽略。（来源：练习8 架构师点评）
</details>

### 第 79 题
多 Binder 共存时，指定某 Binding 使用哪个 Binder 的配置项是？

- A. `spring.cloud.stream.bindings.{name}.binder`
- B. `spring.cloud.stream.binder.name`
- C. `spring.cloud.stream.default-binder`
- D. `spring.cloud.stream.rocketmq.binder`

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：通过 `spring.cloud.stream.bindings.{name}.binder` 指定，可同时连接 RocketMQ 和 Kafka 实现平滑迁移。（来源：练习8 举一反三）
</details>

### 第 80 题
关于四层模型的核心价值，最准确的描述是？

- A. 提升吞吐量
- B. 换中间件不改业务代码
- C. 降低消息延迟
- D. 减少消息体积

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：核心价值是「业务代码不感知中间件」，切换中间件仅改依赖与配置，业务零改动。（来源：练习8 需求与设计哲学）
</details>

### 第 81 题
Spring Cloud Stream 4.x 废弃 `@Output` 注解的首要原因是？

- A. 性能差
- B. 编译期绑定通道名，无法运行时动态选择
- C. 不支持 JSON
- D. 兼容性问题

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`@Output("orderOutput")` 在编译期将通道名硬编码到接口，无法在运行时根据业务逻辑决定发到哪个通道；`StreamBridge` 第一参数是运行时字符串。（来源：练习9 废弃原因1）
</details>

### 第 82 题
Stream 3.x 中用于声明绑定接口的注解是？

- A. `@Bean`
- B. `@EnableBinding`
- C. `@Mapper`
- D. `@Component`

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：3.x 用 `@EnableBinding(OrderSource.class)` 声明绑定接口，4.x 已废弃，改为函数式模型。（来源：练习9 3.x 注解式模型）
</details>

### 第 83 题
`StreamBridge.send` 方法的第一个参数是？

- A. Topic 名称
- B. Binding 名称（运行时字符串）
- C. 消费者组
- D. Message 对象

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`send(bindingName, payload)`，bindingName 可从配置、请求参数、数据库动态获取，实现真正动态绑定。（来源：练习9 抽象概念）
</details>

### 第 84 题
「接口爆炸」问题指的是？

- A. Topic 数量过多
- B. 每增加一个通道就要在接口中增加一个 `@Output` 方法
- C. 消费者数量过多
- D. Binding 配置文件过长

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：10 个 Topic 对应 10 个接口方法，还要在 @EnableBinding 中全部列出，代码膨胀严重；函数式只需一个 StreamBridge。（来源：练习9 废弃原因2）
</details>

### 第 85 题
用于消息 Tag 过滤的 Header 是？

- A. KEYS
- B. ROCKET_TAGS
- C. DELAY
- D. TRANSACTION_ID

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`ROCKET_TAGS` 表示消息 Tag，用于过滤，如 `setHeader("ROCKET_TAGS", "orderTag")`。（来源：练习9 RocketMQ 内置 Header 表）
</details>

### 第 86 题
用于业务 Key、查询与分区路由的 Header 是？

- A. ROCKET_TAGS
- B. KEYS
- C. DELAY
- D. CONTENT_TYPE

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`KEYS` 是业务 Key，用于查询和分区路由，如 `setHeader("KEYS", "ORDER_20240801_001")`。（来源：练习9 RocketMQ 内置 Header 表）
</details>

### 第 87 题
`DELAY` Header 表示延迟级别，取值范围是？

- A. 1-10
- B. 1-18
- C. 0-18
- D. 1-30

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：延迟级别 1-18，例：`setHeader("DELAY", 3)` 对应 10 秒。（来源：练习9 RocketMQ 内置 Header 表）
</details>

### 第 88 题
若 yml 中未预先声明某 binding，StreamBridge 发送到该 binding 时会？

- A. 直接报错
- B. 自动动态创建 Binding 并缓存，后续复用
- C. 静默丢弃消息
- D. 发送到默认 Topic

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：首次调用未知 bindingName 时，StreamBridge 自动创建 Binding 并缓存（创建开销约 1-5ms），后续走缓存。（来源：练习9 思维链、架构师点评）
</details>

### 第 89 题
`StreamBridge.send` 的返回值类型及其含义是？

- A. void，无需关心
- B. boolean，表示是否发送成功，应检查并处理失败
- C. Message，返回发送结果
- D. int，表示重试次数

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：返回 boolean，始终检查返回值并处理失败（记录失败日志、放入重试队列）。（来源：练习9 架构师点评）
</details>

### 第 90 题
避免生产流量首次调用动态 Binding 创建延迟的优化是？

- A. 增大发送超时
- B. 应用启动时在 `@PostConstruct` 中预热 Binding
- C. 改用同步发送
- D. 减小消息体积

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：在 @PostConstruct 中 `streamBridge.send("preheat-out-0", "warmup")` 触发 Binding 创建，避免生产流量首次调用的高延迟。（来源：练习9 架构师点评）
</details>

### 第 91 题
`@Bean Consumer<Message<T>>` 注册到 FunctionCatalog 时使用的名称是？

- A. 全限定类名
- B. Bean 方法名
- C. binding 名称
- D. 随机 UUID

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：每个函数 Bean 被注册到 FunctionCatalog，名称为 Bean 方法名，如 `testInput`。（来源：练习10 绑定机制）
</details>

### 第 92 题
`spring.cloud.function.definition` 中多个消费者用什么分隔？

- A. 逗号
- B. 分号
- C. 竖线
- D. 空格

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`definition: orderConsumer;paymentConsumer;refundConsumer`，分号分隔。（来源：练习10 多消费者配置）
</details>

### 第 93 题
函数 `testInput` 对应的 Input Binding 名称是？

- A. testInput-output-0
- B. testInput-in-0
- C. testInput-input-0
- D. input-testInput-0

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`{function-name}-in-{index}`，即 testInput-in-0，其 destination 决定从哪个 Topic 消费。（来源：练习10 绑定机制）
</details>

### 第 94 题
关于多个消费者，下列说法正确的是？

- A. 共享同一个线程池
- B. 每个消费者有独立线程池，一个 Topic 消费阻塞不影响其他
- C. 一个应用只能定义一个消费者
- D. 多个消费者必须使用同一 Topic

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：框架为每个消费者创建独立 MessageListenerContainer，线程池相互隔离。（来源：练习10 架构师点评）
</details>

### 第 95 题
消费者声明为 `Consumer<Message<OrderDTO>>` 时，框架会如何处理 JSON payload？

- A. 当作字符串处理
- B. 自动反序列化为 OrderDTO 对象
- C. 抛出异常
- D. 需要手动类型转换

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：泛型 Message<OrderDTO> 编译期检查类型，运行时自动将 JSON payload 反序列化为 OrderDTO。（来源：练习10 类型安全、步骤6）
</details>

### 第 96 题
函数组合实现「先记日志、后执行业务」的方法是？

- A. `Consumer.compose`
- B. `Consumer.andThen`
- C. `Function.apply`
- D. `Supplier.get`

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`log.andThen(business)` 实现链式调用，先执行 log 再执行 business。（来源：练习10 loggingConsumer）
</details>

### 第 97 题
配置消费失败重试次数的配置项是？

- A. `consumer.concurrency`
- B. `consumer.max-attempts`
- C. `consumer.batch-enabled`
- D. `producer.sync`

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：`max-attempts: 3` 配置消费失败重试次数，超过后进死信队列 `%DLQ%{group}`。（来源：练习10 架构师点评）
</details>

### 第 98 题
高吞吐消费场景下设置每个消费者并发线程数的配置项是？

- A. `consumer.concurrency`
- B. `consumer.max-attempts`
- C. `consumer.group`
- D. `consumer.destination`

<details>
<summary>点击查看答案</summary>

**答案**：A
**解析**：`concurrency: 5-10` 适用于订单等高吞吐场景，低频场景保留默认 1。（来源：练习10 架构师点评）
</details>

### 第 99 题
启用批量消费的配置是？

- A. `consumer.concurrency`
- B. `consumer.batch-enabled: true`，配合 `Consumer<Message<List<T>>>`
- C. `consumer.max-attempts`
- D. `consumer.retry`

<details>
<summary>点击查看答案</summary>

**答案**：B
**解析**：高吞吐场景配置 `consumer.batch-enabled: true` 并使用 `Consumer<Message<List<T>>>` 批量消费，大幅提升吞吐。（来源：练习10 架构师点评）
</details>

### 第 100 题
函数式模型中，「消费-处理-转发」（接收消息处理后返回新消息）对应哪种模式？

- A. `Consumer<Message<T>>`
- B. `Supplier<Flux<T>>`
- C. `Function<Message<T>, Message<R>>`
- D. `Runnable`

<details>
<summary>点击查看答案</summary>

**答案**：C
**解析**：`@Bean Function<Message<T>, Message<R>>` 接收消息并处理后返回新消息，框架自动把返回消息发送到 Output Binding，适合「消费-处理-转发」。（来源：练习10 举一反三）
</details>

---

## 答案速查表

| 题号 | 答案 | 题号 | 答案 | 题号 | 答案 | 题号 | 答案 | 题号 | 答案 |
|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| 1 | C | 21 | C | 41 | B | 61 | B | 81 | B |
| 2 | B | 22 | A | 42 | C | 62 | C | 82 | B |
| 3 | C | 23 | B | 43 | B | 63 | B | 83 | B |
| 4 | B | 24 | A | 44 | B | 64 | B | 84 | B |
| 5 | A | 25 | B | 45 | B | 65 | B | 85 | B |
| 6 | B | 26 | B | 46 | C | 66 | B | 86 | B |
| 7 | C | 27 | B | 47 | B | 67 | A | 87 | B |
| 8 | C | 28 | C | 48 | D | 68 | B | 88 | B |
| 9 | B | 29 | B | 49 | A | 69 | B | 89 | B |
| 10 | B | 30 | D | 50 | B | 70 | D | 90 | B |
| 11 | B | 31 | C | 51 | A | 71 | B | 91 | B |
| 12 | B | 32 | A | 52 | B | 72 | B | 92 | B |
| 13 | B | 33 | C | 53 | B | 73 | B | 93 | B |
| 14 | C | 34 | B | 54 | C | 74 | A | 94 | B |
| 15 | C | 35 | B | 55 | B | 75 | B | 95 | B |
| 16 | A | 36 | C | 56 | B | 76 | B | 96 | B |
| 17 | B | 37 | B | 57 | B | 77 | B | 97 | B |
| 18 | C | 38 | A | 58 | B | 78 | A | 98 | A |
| 19 | B | 39 | C | 59 | B | 79 | A | 99 | B |
| 20 | B | 40 | D | 60 | B | 80 | B | 100 | C |

> **答题建议**：首次自测目标正确率 ≥ 80%（80/100）。若低于 60%，建议回到 00-03 文档按推荐路径重学一轮后再测。
