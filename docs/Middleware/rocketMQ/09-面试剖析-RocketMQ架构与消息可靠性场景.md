# 面试剖析 09 · RocketMQ 架构与消息可靠性场景

> 配套：RocketMQ 文档 01-04 篇 + `mall-consumer-service` / `mall-order-service` 源码
> 定位：RocketMQ 是电商系统的消息中枢。面试核心考点集中在：架构组件、高可用、消息可靠性、顺序消息、消息重复消费。本文用场景驱动打通这些概念。

---

## 学习目标

| 专业目标 | 达成标准 |
|---|---|
| G1 Broker 架构 | 能画出 NameServer / Broker / Producer / Consumer 的交互图 |
| G2 高可用机制 | 能说出主从复制 + 故障切换 + NameServer 无状态路由的原理 |
| G3 消息可靠性 | 能说出"三层保证"（发送端/Broker/消费端）的完整链路 |
| G4 顺序消息 | 能说出全局顺序和分区顺序的区别，及本项目如何使用 |

---

## 目录

- [场景 1：RocketMQ 架构组件——NameServer、Broker、Producer、Consumer](#场景-1rocketmq-架构组件nameserverbrokerproducerconsumer)
- [场景 2：RocketMQ 高可用——主从复制与故障切换](#场景-2rocketmq-高可用主从复制与故障切换)
- [场景 3：消息可靠性——从发送到消费的层层保障](#场景-3消息可靠性从发送到消费的层层保障)
- [场景 4：顺序消息——全局顺序与分区顺序](#场景-4顺序消息全局顺序与分区顺序)

---

## 场景 1：RocketMQ 架构组件——NameServer、Broker、Producer、Consumer

### 1.1 面试官为什么问这道题

这是 RocketMQ 面试的"第一问"。面试官要看你对 RocketMQ 架构的理解深度，而不是只会说"RocketMQ 有四个组件"。

### 1.2 业务全流程数据流思维链

```text
RocketMQ 四组件架构：
┌────────────────────────────────────────────────────────────────┐
│ NameServer 集群（无状态，互相独立）                             │
│ 作用：路由注册中心，管理 Broker 信息                           │
│ ├─ 接收 Broker 心跳（Topic 路由信息）                          │
│ └─ 为 Producer/Consumer 提供路由查询                            │
│ 特点：轻量级、无状态、可水平扩展                                │
└──────────────────────┬─────────────────────────────────────────┘
          ▲              │
          │ 心跳         │ 路由查询
          │              ▼
┌────────────────────────────────────────────────────────────────┐
│ Producer 集群                                                  │
│ 作用：发送消息                                                  │
│ ├─ 从 NameServer 获取 Topic 路由（Broker 地址）                 │
│ ├─ 选择 Queue（默认轮询）                                      │
│ └─ 发送消息到 Broker                                            │
│ 特点：自动容错（Broker 故障时切换到其他 Broker）               │
└────────────────────────────────────────────────────────────────┘
               │
               │ 发送消息
               ▼
┌────────────────────────────────────────────────────────────────┐
│ Broker 集群（主从架构）                                         │
│ 作用：消息存储 + 转发                                          │
│ ├─ Master：处理读写请求，CommitLog 存储                        │
│ ├─ Slave：从 Master 复制数据，提供读服务                       │
│ ├─ Topic：逻辑分类，创建时指定 Queue 数                        │
│ └─ Queue：物理分片，一个 Topic 有多个 Queue                    │
│ 特点：读写分离、主从复制、自动故障转移                          │
└────────────────────────────────────────────────────────────────┘
               │
               │ 消费消息
               ▼
┌────────────────────────────────────────────────────────────────┐
│ Consumer 集群                                                  │
│ 作用：消费消息                                                  │
│ ├─ 从 NameServer 获取 Topic 路由                                │
│ ├─ 分配到 Queue（集群模式：负载均衡；广播模式：全量消费）       │
│ └─ 拉取消息 → 消费 → 提交消费进度（Offset）                    │
│ 特点：集群消费 / 广播消费、重试队列 / 死信队列                  │
└────────────────────────────────────────────────────────────────┘

本项目 RocketMQ 部署：
NameServer 集群（3 节点） ← 无状态，任一节点可用
    │
    ├── Broker Master（写入） ← 部署在 192.168.100.101
    │       └── Topic 队列：deletecart, orderstatus, es-sync
    │
    └── Broker Slave（读取） ← 从 Master 异步复制
            └── 提供读服务，Master 故障时切换
```

### 1.3 STAR 法则答案模板

| 维度 | 内容 |
|---|---|
| **S 情境** | 电商系统需要消息中间件解耦服务（异步删购物车、异步更新订单、ES 增量同步）。 |
| **T 任务** | 选择 RocketMQ 作为消息中间件，并搭建高可用集群。 |
| **A 行动** | ① NameServer 集群（3 节点，无状态，互相独立），为 Producer/Consumer 提供路由信息；② Broker 主从部署（Master 写、Slave 读），CommitLog 持久化消息；③ Spring Cloud Stream 整合，`StreamBridge` 发送消息，`@Bean Consumer<Message<String>>` 消费消息。 |
| **R 结果** | 消息可靠、高可用，项目三个异步场景（删购物车、更新订单、ES 同步）均基于 RocketMQ。 |

### 1.4 知其然更知其所以然

**为什么 NameServer 是无状态的？**
NameServer 只存储 Broker 的路由信息（Topic → Queue → Broker 地址），这些信息是从 Broker 心跳中学习的。NameServer 之间不互相通信，**每个 NameServer 都是独立的**。Producer/Consumer 需要从 NameServer 获取路由，连接到任意一个 NameServer 即可。这种设计使 NameServer 可以水平扩展，不存在单点瓶颈。

**Broker 为什么不直接向 NameServer 注册，而是通过心跳？**
Broker 启动时向所有 NameServer 注册，之后每 30 秒发送一次心跳，包含 Topic 路由信息。NameServer 如果 120 秒未收到心跳，认为 Broker 已下线。**心跳机制+过期淘汰**，不需要额外的注册中心协调。

**Queue（队列）和 Topic 的关系**
一个 Topic 有多个 Queue（默认 4 个），消息写入时选择一个 Queue。Consumer 消费时，一个 Queue 在同一个 Consumer Group 中只能被一个 Consumer 实例消费。**Queue 是 RocketMQ 的并行度单元**——Queue 越多，Consumer 实例越多，并行度越高。

### 1.5 高频追问与应对

- **追问①：NameServer 挂了怎么办？** NameServer 是无状态的，多个 NameServer 实例互相独立，一个挂了不影响其他实例。Producer/Consumer 连接其他 NameServer 即可。
- **追问②：Broker 的 Master 挂了怎么办？** 如果 Master 挂了，Slave 自动切换为新的 Master（需要开启 `enableSlaveActingMaster=true`）。但切换到 Slave 期间，消息写入会短暂中断，由 Producer 的重试机制自动恢复。
- **追问③：Topic 的 Queue 数量能改吗？** 可以。`UPDATE TOPIC` 命令修改 Queue 数量，但修改后消息在原有 Queue 中的分布不变，新消息按新 Queue 数量分布。**建议创建 Topic 时就想好 Queue 数量**。

### 1.6 选择题（含解析）

1. NameServer 的核心作用是？
   A. 存储消息  B. 管理 Broker 路由信息，提供 Topic 地址查询  C. 消费消息  D. 发送消息

   【答案】B。解析：NameServer 是轻量级的路由注册中心，管理 Broker 的 Topic 路由信息，为 Producer/Consumer 提供地址查询服务。

2. RocketMQ 的消息模型是？
   A. Topic 发布/订阅  B. Queue 点对点  C. Topic + Queue 组合，一个 Topic 多个 Queue  D. 广播

   【答案】C。解析：RocketMQ 结合 Topic（逻辑分类）和 Queue（物理分片），一个 Topic 有多个 Queue，Producer 选择 Queue 写入，Consumer 分配 Queue 消费。

3. 本项目 RocketMQ 的整合方式是？
   A. 原生 RocketMQ Client  B. Spring Cloud Stream + StreamBridge  C. JMS  D. Kafka API

   【答案】B。解析：本项目使用 Spring Cloud Stream 整合 RocketMQ，通过 StreamBridge 发送消息，`@Bean Consumer<Message<String>>` 消费消息。

### 1.7 简答题（含参考回答）

**Q：请画出 RocketMQ 的四组件架构图，并说明各组件的职责。**
参考回答：NameServer 是无状态路由注册中心，管理 Broker 的 Topic 路由信息，通过心跳机制感知 Broker 状态。Broker 主从部署，Master 处理写入、Slave 提供读服务，CommitLog 持久化消息。Producer 从 NameServer 获取路由后，选择 Queue 发送消息，支持自动容错。Consumer 从 NameServer 获取路由，分配到 Queue 消费消息。本项目通过 Spring Cloud Stream 整合，`StreamBridge` 发送消息，`Consumer<Message<String>>` 消费，简化了 RocketMQ 原生 API 的使用。

---

## 场景 2：RocketMQ 高可用——主从复制与故障切换

### 2.1 面试官为什么问这道题

面试官要确认：你理解 RocketMQ 的主从复制机制（同步复制 vs 异步复制），知道 NameServer 的故障感知能力，理解 Broker 故障时的消息不丢失保证。

### 2.2 业务全流程数据流思维链

```text
RocketMQ 高可用架构：
┌───────────────────────────────────────────────────────────────┐
│ NameServer 集群（无状态）                                      │
│ 每 30s 接收 Broker 心跳，120s 未收到标记为下线               │
└──────────────────────────┬────────────────────────────────────┘
                           │
┌──────────────────────────┴────────────────────────────────────┐
│ Broker 主从集群                                                │
│                                                                │
│ Broker Master（可写）          Broker Slave（可读）            │
│ ┌────────────────────┐        ┌────────────────────┐         │
│ │ CommitLog (磁盘)   │ ─复制→ │ CommitLog (磁盘)   │         │
│ │ ConsumerQueue (内存)│        │ ConsumerQueue (内存)│         │
│ │ IndexFile           │        │ IndexFile           │         │
│ └────────────────────┘        └────────────────────┘         │
│                                                                │
│ 复制方式：                                                     │
│ ├─ 同步复制（SYNC_MASTER）：Master 写入后等待 Slave 写入确认   │
│ │    优点：数据不丢失（主从都写成功才算成功）                  │
│ │    缺点：延迟增加（等待 Slave 确认）                         │
│ └─ 异步复制（ASYNC_MASTER）：Master 写入后立即返回            │
│      优点：延迟低                                               │
│      缺点：Master 宕机时未同步到 Slave 的数据可能丢失          │
│                                                                │
│ 故障切换：                                                     │
│ ├─ Master 宕机：Slave 自动提升为 Master（需开启配置）          │
│ ├─ Producer 自动切换到新 Master（通过 NameServer 感知）        │
│ └─ Consumer 自动切换到新 Master 消费                          │
└───────────────────────────────────────────────────────────────┘
```

### 2.3 STAR 法则答案模板

| 维度 | 内容 |
|---|---|
| **S 情境** | RocketMQ 作为消息中枢，必须保证高可用，任何一个 Broker 宕机都不能丢失消息或中断服务。 |
| **T 任务** | 配置 Master 主从复制和故障切换机制。 |
| **A 行动** | ① Broker 主从部署，Master 写、Slave 读；② 配置异步复制（`brokerRole=ASYNC_MASTER`），优先保证写入性能；③ 配置 `enableSlaveActingMaster=true`，Master 宕机时 Slave 自动切换；④ Producer 配置重试机制（`retryTimesWhenSendFailed=3`），自动切换可用 Broker。 |
| **R 结果** | 任一 Broker 故障，消息不丢、服务不中断。 |

### 2.4 知其然更知其所以然

**同步复制 vs 异步复制的取舍**
同步复制保证数据不丢（主从都写成功才算成功），但延迟增加。异步复制延迟低，但 Master 宕机时未同步的消息可能丢失。**生产环境建议：高可用要求高用同步复制，性能要求高用异步复制**。本项目教学环境用异步复制。

**NameServer 的故障感知延迟**
Broker 每 30s 发送心跳，NameServer 120s 未收到心跳才标记为下线。这意味着从 Broker 宕机到 NameServer 感知，最长有 120 秒的延迟。期间 Producer 可能继续向宕机的 Broker 发送消息，导致发送失败。**Producer 侧的失败重试（`retryTimesWhenSendFailed`）就是在覆盖这个延迟窗口**。

**Consumer 的负载均衡**
Consumer 实例启动时，向 Broker 注册，Broker 触发 Rebalance 重新分配 Queue。Rebalance 期间，部分 Queue 可能暂时无人消费，导致消息消费延迟。**Rebalance 是"最终一致的"，短暂的不均衡是正常现象**。

### 2.5 高频追问与应对

- **追问①：如果 Master 宕机时 Slave 的数据还没同步完，消息会丢失吗？** 异步复制模式下会。同步复制模式下不会。所以对消息可靠性要求极高的场景（如支付消息），应使用同步复制。
- **追问②：故障切换时，Consumer 的消费进度会丢失吗？** Consumer 的消费进度（Offset）存储在 Broker 上，Master 宕机后 Slave 提升为 Master，Offset 由 Slave 继承。但如果是 Master 宕机后数据丢失，Offset 可能回退，导致消息重复消费——**幂等消费是最终保障**。
- **追问③：Master 和 Slave 的配置参数？** `brokerRole=ASYNC_MASTER`（或 `SYNC_MASTER`）、`flushDiskType=ASYNC_FLUSH`（或 `SYNC_FLUSH`）、`enableSlaveActingMaster=true`。

### 2.6 选择题（含解析）

1. RocketMQ 异步复制模式下，Master 宕机时可能发生的是？
   A. 消息不丢失  B. 未同步到 Slave 的消息可能丢失  C. 自动创建新 Master  D. 消息自动恢复

   【答案】B。解析：异步复制模式下，Master 写入后不等 Slave 确认就返回成功。Master 宕机时，未同步到 Slave 的数据可能丢失。

2. NameServer 感知 Broker 宕机的最大延迟是？
   A. 30 秒  B. 120 秒  C. 10 秒  D. 60 秒

   【答案】B。解析：Broker 每 30 秒发送心跳，NameServer 120 秒未收到心跳才标记为下线。从宕机到感知最长 120 秒。

3. Consumer 在 Broker 故障时的 Offset 处理方式是？
   A. 手动重置  B. 自动从 Slave 继承 Offset，可能回退导致重复消费  C. 丢弃所有 Offset  D. 消费者重新计算

   【答案】B。解析：故障切换后，Consumer 从新 Master 读取 Offset，可能回退到故障前的 Offset，导致消息重复消费，需要幂等操作兜底。

### 2.7 简答题（含参考回答）

**Q：请说明 RocketMQ 的高可用机制，包括主从复制、故障切换和 NameServer 的故障感知。**
参考回答：主从复制分同步和异步两种模式：同步复制（SYNC_MASTER）保证数据不丢但延迟高，异步复制（ASYNC_MASTER）延迟低但可能丢数据。Master 宕机时，Slave 自动提升为新 Master（需配置 `enableSlaveActingMaster=true`），Producer 通过重试机制切换到新 Master。NameServer 通过心跳机制（30s 发送、120s 过期）感知 Broker 状态。故障切换期间，Consumer 基于继承的 Offset 继续消费，Offset 可能回退导致重复消费，因此幂等消费是最终保障。

---

## 场景 3：消息可靠性——从发送到消费的层层保障

### 3.1 面试官为什么问这道题

消息可靠性是 MQ 面试的"核心题"。面试官要确认：你理解消息从发送到消费的完整链路，知道每层可能出现什么问题，以及 RocketMQ 如何保证不丢消息。

### 3.2 业务全流程数据流思维链

```text
消息可靠性"三层保障"：

┌── 发送端（Producer）保障
│     ① 同步发送：等待 Broker 确认（SendResult.SEND_OK）
│     ② 重试机制：retryTimesWhenSendFailed=3，切换 Broker 重试
│     ③ 事务消息：半消息 + 回查，保证消息和本地事务一致
│     ④ 发送端兜底：发送失败记录日志，定时任务补偿
│
├── Broker 端保障
│     ① 消息持久化：CommitLog 顺序写入磁盘
│     ② 刷盘策略：SYNC_FLUSH（同步刷盘） / ASYNC_FLUSH（异步刷盘）
│     ③ 主从复制：SYNC_MASTER（同步复制） / ASYNC_MASTER（异步复制）
│     ④ 过期清理：文件过期自动删除（默认 72 小时）
│
└── 消费端（Consumer）保障
       ① 消费确认：消息消费后手动 ACK，确认后才更新 Offset
       ② 重试机制：消费失败自动重试（max-attempts=3）
       ③ 死信队列：重试超过上限进入死信队列（%DLQ%）
       ④ 幂等消费：Redis SETNX 幂等，防止重复消费

本项目消息可靠性配置：
┌─ 发送端：StreamBridge 同步发送 + 异常日志
├─ Broker：异步刷盘（ASYNC_FLUSH）+ 异步复制（ASYNC_MASTER）
└─ 消费端：手动 ACK + max-attempts=3 + 死信 + Redis 幂等
```

### 3.3 STAR 法则答案模板

| 维度 | 内容 |
|---|---|
| **S 情境** | 消息是系统解耦和数据一致性的核心，不能丢失（如删购物车消息、更新订单状态消息）。 |
| **T 任务** | 从发送端、Broker、消费端三个层面保证消息不丢失。 |
| **A 行动** | ① 发送端：同步发送 + 重试 3 次 + 异常日志；② Broker：异步刷盘 + 异步复制 + 文件定期清理；③ 消费端：手动 ACK + 重试 3 次 + 死信队列 + Redis 幂等。 |
| **R 结果** | 三层保障，任何一层失败都有兜底，消息最终可达。 |

### 3.4 知其然更知其所以然

**为什么"三层保障"不是"三层保证 100% 不丢"？**
分布式系统中没有"100% 不丢"。三层保障的目的是：**任何单点故障都不导致消息丢失，且多重故障时有兜底机制**。例如：发送端重试 + Broker 异步复制 + 消费端死信。如果三层同时失效（几乎不可能），才可能丢消息。

**同步刷盘 vs 异步刷盘**
- 同步刷盘（SYNC_FLUSH）：消息写入 CommitLog 后，等待磁盘 flush 完成才返回成功。性能差（磁盘 I/O 瓶颈），但消息不丢。
- 异步刷盘（ASYNC_FLUSH）：消息写入页缓存就返回成功，后台线程 flush 到磁盘。性能好，但操作系统崩溃时可能丢数据（页缓存中的消息）。
- **本项目用异步刷盘**，教学环境对可靠性要求不高。

**死信队列的兜底价值**
重试 3 次后仍失败的消息进入死信队列（`%DLQ%consumerGroup`）。死信队列中的消息需要人工介入处理：查看失败原因、修复问题、重新投递。**死信队列不是"消息丢了"，而是"消息等待人工处理"**。

### 3.5 高频追问与应对

- **追问①：如果 StreamBridge 发送消息失败了，当前消息怎么处理？** 本项目 `sendDeleteCartMsg` 中，`streamBridge.send` 失败会 catch 异常并 log.error，不会阻塞主流程。但消息丢失了。**这是本项目的可靠性缺陷**——生产环境应记录失败日志，由定时任务补偿发送。
- **追问②：消费端重试 3 次都失败，消息进入死信队列，然后怎么办？** 人工介入：查看日志判断失败原因，修复代码或数据后，从死信队列重新投递到原队列。本项目 `DeleteCartHandler` 重试 3 次失败后进入死信。
- **追问③：同步刷盘和异步刷盘怎么选？** 对消息可靠性要求极高（如支付消息）用同步刷盘，一般业务用异步刷盘。本项目教学环境用异步刷盘。

### 3.6 选择题（含解析）

1. 消息可靠性保障的"三层"是？
   A. 发送端、路由端、消费端  B. 发送端、Broker 端、消费端  C. 生产者、消费者、管理员  D. 网络层、应用层、持久层

   【答案】B。解析：发送端保障（同步发送 + 重试）、Broker 端保障（持久化 + 复制）、消费端保障（ACK + 重试 + 幂等）。

2. 消费端消息进入死信队列后，正确的处理方式是？
   A. 丢弃  B. 人工介入，查看日志修复后重新投递  C. 自动重试 100 次  D. 忽略

   【答案】B。解析：死信队列中的消息需要人工排查原因，修复问题后重新投递到原队列消费。

3. 本项目消费端重试次数配置为？
   A. 1 次  B. 3 次  C. 5 次  D. 无限重试

   【答案】B。解析：`max-attempts: 3`（在删除购物车、更新订单状态、ES 同步三个消费者的配置中均使用）。

### 3.7 简答题（含参考回答）

**Q：请说明 RocketMQ 从发送到消费的消息可靠性保障机制。**
参考回答：发送端：同步发送等待 Broker 确认，失败重试 3 次，事务消息保证本地事务和消息发送一致。Broker 端：CommitLog 顺序写入磁盘，同步/异步刷盘 + 同步/异步主从复制，保证消息持久化。消费端：手动 ACK 确认消费成功后才更新 Offset，消费失败出现异常时自动重试（max-attempts=3），超限进入死信队列人工处理。三层保障，任何单点故障都不导致消息丢失。本项目消费端还额外增加了 Redis SETNX 幂等校验，防止重复消费。

---

## 场景 4：顺序消息——全局顺序与分区顺序

### 4.1 面试官为什么问这道题

顺序消息是 MQ 面试的高频考点。面试官想确认：你理解全局顺序和分区顺序的区别，知道 RocketMQ 如何实现顺序消息，能用 PartitionKeyExtractor 保证同一条消息的顺序。

### 4.2 业务全流程数据流思维链

```text
顺序消息的两种模式：

┌── 全局顺序：一个 Topic 只有一个 Queue，所有消息按发送顺序消费
│     适用场景：日志、流水记录（需要全局严格有序）
│     代价：单 Queue 无并行度，吞吐量低
│
└── 分区顺序：一个 Topic 多个 Queue，同一个业务 key 的消息进入同一个 Queue
       适用场景：订单状态变更、库存变更（同一个订单的消息必须有序）
       原理：根据 Message Queue Selector 选择 Queue
             同一订单 ID 的消息始终进入同一个 Queue
             同一个 Queue 中的消息按顺序消费
       代价：不同 Queue 的消息无序，但这是业务可接受的

本项目实现（OrderPartitionKeyExtractor）：
@Bean
public PartitionKeyExtractor orderPartitionKeyExtractor() {
    return message -> {
        // 从消息头中提取 orderId
        String orderId = message.getHeaders().get("ORDER_ID", String.class);
        if (orderId == null) {
            return message.getPayload().hashCode();
        }
        return orderId;
    };
}
同一订单的所有消息（创建、支付、发货、完成）进入同一个 Queue，
保证同一订单的状态变更有序。
```

### 4.3 STAR 法则答案模板

| 维度 | 内容 |
|---|---|
| **S 情境** | 订单状态变更消息（创建→支付→发货→完成），必须按顺序消费，否则状态机跳转错误。 |
| **T 任务** | 保证同一订单的消息按发送顺序消费。 |
| **A 行动** | ① 使用分区顺序消息，同一订单 ID 的消息进入同一个 Queue；② 实现 `PartitionKeyExtractor`，从消息头提取 `ORDER_ID` 作为分区 key；③ 配置消息队列选择器（MessageQueueSelector），相同 key 选择相同 Queue。 |
| **R 结果** | 同一订单的消息顺序消费，不同订单的消息可并行。 |

### 4.4 知其然更知其所以然

**为什么全局顺序不实用？**
全局顺序要求一个 Topic 只有一个 Queue，所有消息排队。RocketMQ 的并行度=Queue 数，单 Queue 意味着吞吐量极低，不适合高并发场景。**分区顺序在"保证业务有序"和"保持高吞吐"之间找到了平衡**。

**RocketMQ 如何保证分区顺序？**
通过 `MessageQueueSelector`：发送时根据 key 选择固定的 Queue。同一个 Queue 的消息是**严格有序**的（FIFO）。Consumer 消费时，一个 Queue 只能被一个 Consumer 实例消费，所以不会出现"同一个 Queue 的消息被不同 Consumer 并行消费"的情况。

**顺序消费的代价**
- 如果同一个 Queue 的消息消费失败，会阻塞后续消息的消费（因为顺序消费要求前一条确认后才能消费下一条）。**所以顺序消费的消费者必须幂等且健壮**。
- 增加 Queue 会提高并行度，但会降低分区内的顺序性保证。

### 4.5 高频追问与应对

- **追问①：顺序消息中，如果一条消息消费失败，后面的消息怎么办？** 顺序消费模式下，如果一条消息消费失败，默认会一直重试直到成功，阻塞后面的消息。可以配置重试次数（`max-attempts`），超过后挂起，但同样会阻塞后续消息。**顺序消息的消费者必须非常稳定**。
- **追问②：PartitionKeyExtractor 的 key 选择有什么注意事项？** key 必须能唯一标识业务顺序。订单状态变更用 `orderId`，商品库存变更用 `skuId`。key 不能是随机值，否则消息会分布到不同 Queue，失去顺序。
- **追问③：RocketMQ 的普通消息是无序的吗？** 普通消息是"尽最大努力有序"——同一个 Queue 中的消息有序，但 Producer 发送时轮询 Queue，不同 Queue 有序但不同 Queue 之间无序。所以普通消息不保证全局或分区顺序。

### 4.6 选择题（含解析）

1. 分区顺序消息相比全局顺序消息的核心优势是？
   A. 实现更简单  B. 同一业务 key 的消息有序，不同 key 的消息可并行，吞吐更高  C. 不需要配置  D. 消息不丢失

   【答案】B。解析：分区顺序在保证同一业务 key 的顺序性的同时，不同 key 可以并行消费，兼顾顺序和吞吐。

2. 分区顺序消息中，同一个 Queue 的消息消费失败会怎样？
   A. 跳过继续消费下一条  B. 阻塞后续消息，直到当前消息消费成功  C. 丢弃当前消息  D. 重新发送到其他 Queue

   【答案】B。解析：顺序消费模式下，同一个 Queue 的消息必须顺序消费，前一条确认后才能消费下一条。失败后会阻塞，直到处理成功。

3. 本项目消息队列选择器的 PartitionKey 是基于什么提取的？
   A. 随机数  B. 消息头中的 ORDER_ID  C. 消息体长度  D. 时间戳

   【答案】B。解析：`OrderPartitionKeyExtractor` 从消息头提取 `ORDER_ID` 作为分区 key，同一订单的消息进入同一个 Queue。

### 4.7 简答题（含参考回答）

**Q：请解释 RocketMQ 的全局顺序消息和分区顺序消息的区别，以及本项目如何实现订单状态变更的顺序消费。**
参考回答：全局顺序是 Topic 只有一个 Queue，所有消息严格有序，但吞吐量低。分区顺序是同一业务 key（如订单 ID）的消息进入同一个 Queue，Queue 内有序，不同 Queue 可并行消费。本项目 `OrderPartitionKeyExtractor` 从消息头提取 `ORDER_ID` 作为分区 key，同一订单的创建、支付、发货、完成消息进入同一个 Queue，保证订单状态变更有序。代价是单 Queue 内消息消费失败会阻塞后续消息，因此消费者必须稳定且幂等。

---

## 附录：本文件涉及源码索引

| 类 / 文件 | 关键点 |
|---|---|
| `mall-consumer-service/.../handler/DeleteCartHandler.java` | 删除购物车消费者（手动 ACK + 重试） |
| `mall-consumer-service/.../handler/UpdateOrderHandler.java` | 更新订单状态消费者 |
| `mall-consumer-service/.../handler/SyncDataToEsHandler.java` | ES 同步消费者 |
| `mall-consumer-service/.../handler/OrderPaymentCallbackVerifyHandler.java` | 支付回查消费者 |
| `mall-test-service/.../mq/OrderPartitionKeyExtractor.java` | 分区顺序消息 key 提取器 |
| `mall-test-service/.../mq/ConsumerHandler.java` | 测试消费者 |
| RocketMQ 文档 01-04 篇 | 架构、原理、整合、高级特性 |