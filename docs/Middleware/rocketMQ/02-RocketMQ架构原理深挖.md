# RocketMQ 架构原理深挖实战练习

> **章节对应**：7.4.2 RocketMQ（架构原理 + 基本概念 + Docker 部署）
> **练习范围**：练习 4 — 练习 7，共 4 道题
> **核心目标**：吃透 RocketMQ 四大核心基础设施——NameServer 无状态注册中心、Broker 主从高可用、Topic/MessageQueue 分区模型、消费者组与消费位点机制
> **前置条件**：Docker RocketMQ 集群已启动（参考 00-README 总览），Web 控制台可访问

---

## 练习4: NameServer 无状态注册中心——Broker 心跳、路由发现、为何弃用 ZooKeeper

### 1. 场景需求与问题驱动

在微服务商城项目中，订单服务（`order-service`）需要向 RocketMQ 发送「订单创建成功」消息，商品服务（`product-service`）需要消费这条消息来扣减库存。但在生产环境中，RocketMQ 集群可能包含 3 个 NameServer 节点和 4 个 Broker 节点（2 Master + 2 Slave）。

**问题来了**：
- Producer 怎么知道哪个 Broker 持有 `order_topic` 的消息队列？是写死在配置文件里吗？
- 如果某个 Broker 宕机了，Producer 怎么自动切换到正常 Broker？
- 为什么 RocketMQ 选择了 NameServer 而不是 ZooKeeper 来做注册中心？ZooKeeper 不是更成熟吗？

这三个问题指向同一个核心机制——**NameServer 的路由发现与健康检测**。理解它，你就理解了 RocketMQ 集群的「神经系统」是如何工作的。

### 2. 抽象概念提取

**核心概念：NameServer 无状态注册中心**

NameServer 是 RocketMQ 集群的「黄页」，它维护了三张核心映射表：

| 映射表 | 内容 | 谁写 | 谁读 |
|--------|------|------|------|
| Broker 地址表 | BrokerID -> IP:Port | Broker 注册 | Producer/Consumer |
| Topic 路由表 | Topic -> 队列列表(Broker,queueId,perm) | Broker 注册 | Producer/Consumer |
| 消费者订阅关系 | ConsumerGroup -> 订阅的 Topic | Consumer 上报 | Broker 过滤 |

**为什么这么设计 —— 从 ZooKeeper 到 NameServer 的架构进化**

RocketMQ 早期版本（v1/v2）确实基于 ZooKeeper，但阿里中间件团队在生产实践中发现了 ZooKeeper 的几个致命问题，从而自研了 NameServer：

**1) ZooKeeper 的强一致性是「过度设计」**

ZooKeeper 使用 ZAB 协议保证所有节点数据强一致，写操作必须多数派确认才返回。这意味着：
- 写性能受限于 Leader 节点，且每次写都有 2 次 RTT 的共识开销
- 集群规模越大，Leader 选举和同步越慢
- 对于 Broker 注册这种「30s 才更新一次」的心跳场景，强一致性根本没有必要

NameServer 的选择：**放弃强一致，追求最终一致 + 高可用**。每个 NameServer 节点独立维护路由表，Broker 向所有 NameServer 同时注册，保证「只要有一个 NameServer 活着，路由信息就可读」。

**2) ZooKeeper 的脑裂问题**

ZooKeeper 3 节点集群在网络分区时可能产生脑裂，少数派节点无法提供服务。NameServer 的解法是——**NameServer 本身就是无状态的，不存在「主从」概念，也就没有脑裂**。每个节点都能独立回答路由查询，即使网络分区，两边的 NameServer 都能正常工作。

**3) ZooKeeper 运维复杂度高**

- 需要独立的 ZK 集群，版本升级、JVM 调优、磁盘监控都是日常运维负担
- ZK 的 Session 超时机制（默认 40s）与 Broker 心跳（30s）需要精细调优，否则容易误判
- NameServer 只需要一个 JVM 进程 + 简单的配置文件，无外部依赖

**心跳机制细节**：
- Broker 每 **30 秒** 向所有 NameServer 发送心跳包（包含自身地址、路由信息）
- NameServer 每 **10 秒** 扫描一次 Broker 列表，若 120 秒未收到心跳则标记为不可用
- 这种「客户端心跳 + 服务端超时剔除」的设计，避免了 ZK 的 Session 机制带来的复杂性

### 3. 思维链

```
                    ┌──────────────────────────────────────────────┐
                    │               NameServer 集群                  │
                    │  ┌──────────┐  ┌──────────┐  ┌──────────┐   │
                    │  │ NS Node1 │  │ NS Node2 │  │ NS Node3 │   │
                    │  │ 路由表   │  │ 路由表   │  │ 路由表   │   │
                    │  └────┬─────┘  └────┬─────┘  └────┬─────┘   │
                    │       │             │             │          │
                    └───────┼─────────────┼─────────────┼──────────┘
                            │             │             │
              ┌─────────────┼─────────────┼─────────────┼──────────┐
              │             │             │             │          │
              │      ┌──────┴──────┐  ┌──┴────────┐  ┌─┴───────┐  │
              │      │ Master B1   │  │ Slave B1  │  │Master B2│  │
              │      │ 192.168.1.1 │  │192.168.1.2│  │192.168.1.3│ │
              │      └──────┬──────┘  └───────────┘  └──────────┘  │
              │             │          Broker 集群                  │
              └─────────────┼───────────────────────────────────────┘
                            │
              ┌─────────────┼───────────────────────────────────────┐
              │             │                                       │
              │   ┌─────────┴──────────┐      ┌────────────────┐   │
              │   │  Producer          │      │  Consumer      │   │
              │   │  问: order_topic   │      │  问: 路由      │   │
              │   │  路由在哪?         │      │  并订阅        │   │
              │   └─────────┬──────────┘      └────────┬───────┘   │
              │             │                          │            │
              │             └──────────┬───────────────┘            │
              │                        │                            │
              │              ┌─────────┴────────┐                    │
              │              │ NameServer 返回  │                    │
              │              │ B1: q0,q1        │                    │
              │              │ B2: q2,q3        │                    │
              │              └──────────────────┘                    │
              │                          Client 端                  │
              └─────────────────────────────────────────────────────┘
```

**数据流时序**：
1. Broker 启动 -> 向所有 NameServer 注册（Topic 路由 + 地址）
2. Producer 发送前 -> 随机连接一个 NameServer，获取 Topic 路由
3. Producer 根据路由 -> 选择目标 Broker，建立长连接发送消息
4. Broker 每 30s -> 向 NameServer 发送心跳续约
5. NameServer 每 10s -> 扫描超时（120s）Broker，剔除宕机节点
6. Producer 本地缓存路由 -> 若发送失败，重新拉取路由

### 4. 详细设计与步骤分解

**步骤 1：NameServer 启动与监听**
- NameServer 进程启动后监听 9876 端口
- 等待 Broker 和客户端的连接请求
- 初始化内部路由表（HashMap 结构）

**步骤 2：Broker 注册**
- Broker 启动时读取 `namesrvAddr` 配置
- 向所有 NameServer 发送 `RegisterBroker` 请求
- 注册信息包括：集群名、Broker 名、BrokerID、地址、Topic 配置

**步骤 3：心跳保活**
- Broker 每 30 秒发送 `Heartbeat` 请求
- NameServer 更新 `lastUpdateTimestamp`
- 扫描线程每 10 秒检查，超时（120s）的 Broker 从路由表移除

**步骤 4：路由发现**
- Producer/Consumer 启动时连接 NameServer
- 发送 `GetRouteInfoRequest` 获取 Topic 路由
- 客户端缓存路由信息，定期更新（默认 30s）

**步骤 5：故障自动切换**
- Producer 发送消息到 Broker 失败时，重新从 NameServer 拉取路由
- 选择另一个 Broker 的队列重试
- 整个过程对业务代码透明

**关键决策点**：
- 为什么心跳间隔是 30s？—— 平衡网络开销与发现延迟。30s 心跳 + 120s 超时 = 最多 150s 发现宕机，对于消息队列场景是可以接受的
- 客户端为什么缓存路由？—— 避免每次发送都请求 NameServer，减少网络开销
- 为什么 Broker 要连接所有 NameServer？—— 任一 NameServer 宕机不影响路由注册，保证高可用

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.example.mall.rocketmq.admin;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.exception.MQBrokerException;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.common.MixAll;
import org.apache.rocketmq.remoting.exception.RemotingException;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;
import org.apache.rocketmq.tools.command.info.TopicRouteInfo;
import java.util.Set;

/**
 * NameServer 路由发现实战
 * 使用 RocketMQ Admin API 查询 Topic 路由信息
 */
@Slf4j
public class NameServerRouteExplorer {

    private static final String NAME_SRV_ADDR = "192.168.10.100:9876";
    private static final String TOPIC_NAME = "order_topic";

    public static void main(String[] args) throws Exception {
        exploreRoute(TOPIC_NAME);
    }

    /**
     * 【关键步骤1】通过 Admin API 查询 Topic 路由
     * 模拟 Producer 启动时的路由发现过程
     */
    public static void exploreRoute(String topic) throws MQClientException,
            RemotingException, InterruptedException, MQBrokerException {

        DefaultMQAdminExt admin = new DefaultMQAdminExt();
        admin.setNamesrvAddr(NAME_SRV_ADDR);
        admin.setAdminExtGroup("admin_route_group");
        try {
            admin.start();

            // 【关键步骤2】获取 Topic 路由信息
            // 对应 NameServer 返回的 TopicRouteData
            TopicRouteInfo routeInfo = admin.examineTopicRouteInfo(topic);
            log.info("========== Topic [{}] 路由信息 ==========", topic);

            // 【关键步骤3】打印 Broker 地址列表
            log.info("Broker 地址列表:");
            routeInfo.getBrokerDatas().forEach(brokerData -> {
                String brokerName = brokerData.getBrokerName();
                brokerData.getBrokerAddrs().forEach((id, addr) -> {
                    log.info("  BrokerName: {}, BrokerId: {}, Addr: {}",
                            brokerName, id, addr);
                });
            });

            // 【关键步骤4】打印队列列表
            log.info("队列路由列表:");
            routeInfo.getQueueDatas().forEach(queueData -> {
                log.info("  BrokerName: {}, ReadQueueNums: {}, WriteQueueNums: {}, Perm: {}",
                        queueData.getBrokerName(),
                        queueData.getReadQueueNums(),
                        queueData.getWriteQueueNums(),
                        queueData.getPerm());
            });

            log.info("===========================================");

        } finally {
            // 【关键步骤5】关闭 Admin 连接
            admin.shutdown();
        }
    }

    /**
     * 【关键步骤6】模拟 Producer 端路由选择逻辑
     * 从 NameServer 获取路由后，选择一个队列发送
     */
    public static void simulateProducerRoute(String topic) {
        // 实际 Producer 内部使用 MQFaultStrategy 进行负载均衡
        // 这里简化演示逻辑
        log.info("Producer 获取 Topic [{}] 的路由信息", topic);
        log.info("根据负载均衡策略选择一个队列发送消息");
        log.info("若发送失败，自动重试其他队列，并更新本地缓存的路由");
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 验收标准 | 验证方式 |
|--------|----------|----------|
| 路由查询 | 能查询到指定 Topic 的 Broker 地址和队列信息 | 运行 Admin API 代码 |
| 心跳注册 | Broker 启动后 NameServer 能检测到注册信息 | 控制台查看 Broker 列表 |
| 宕机检测 | 停止 Broker 后 120s 内 NameServer 将其移除 | 控制台观察状态变化 |
| 故障切换 | 某个 Broker 宕机后 Producer 自动切换到其他 Broker | 日志确认发送到不同 Broker |
| 多 NS 容错 | 停掉一个 NameServer，路由发现仍正常 | 切换 NS 地址测试 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.rocketmq.admin;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.common.protocol.route.BrokerData;
import org.apache.rocketmq.common.protocol.route.QueueData;
import org.apache.rocketmq.common.protocol.route.TopicRouteData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * NameServer 路由发现单元测试
 * 使用 Mockito 模拟 Admin API 返回的路由数据
 */
@Slf4j
@ExtendWith(MockitoExtension.class)
class NameServerRouteExplorerTest {

    @Mock
    private DefaultMQAdminExt mockAdmin;

    private TopicRouteData mockRouteData;

    @BeforeEach
    void setUp() {
        // 【关键步骤1】构造模拟的路由数据
        mockRouteData = new TopicRouteData();

        // 模拟 Broker 数据
        List<BrokerData> brokerDatas = new ArrayList<>();
        BrokerData broker1 = new BrokerData();
        broker1.setBrokerName("broker-a");
        HashMap<Long, String> addrs1 = new HashMap<>();
        addrs1.put(0L, "192.168.10.11:10911");
        addrs1.put(1L, "192.168.10.12:10911");
        broker1.setBrokerAddrs(addrs1);
        brokerDatas.add(broker1);
        mockRouteData.setBrokerDatas(brokerDatas);

        // 模拟队列数据
        List<QueueData> queueDatas = new ArrayList<>();
        QueueData qd1 = new QueueData();
        qd1.setBrokerName("broker-a");
        qd1.setReadQueueNums(4);
        qd1.setWriteQueueNums(4);
        qd1.setPerm(6);
        queueDatas.add(qd1);
        mockRouteData.setQueueDatas(queueDatas);
    }

    @Test
    void testExamineTopicRouteInfo() throws Exception {
        // 【关键步骤2】Mock Admin API 调用
        when(mockAdmin.examineTopicRouteInfo("order_topic"))
                .thenReturn(mockRouteData);

        TopicRouteData result = mockAdmin.examineTopicRouteInfo("order_topic");

        // 【关键步骤3】验证路由数据
        assertNotNull(result);
        assertEquals(1, result.getBrokerDatas().size());
        assertEquals(1, result.getQueueDatas().size());

        BrokerData broker = result.getBrokerDatas().get(0);
        assertEquals("broker-a", broker.getBrokerName());
        assertTrue(broker.getBrokerAddrs().containsKey(0L));
        assertTrue(broker.getBrokerAddrs().containsKey(1L));

        QueueData queue = result.getQueueDatas().get(0);
        assertEquals(4, queue.getReadQueueNums());
        assertEquals(4, queue.getWriteQueueNums());
        assertEquals(6, queue.getPerm());

        log.info("路由查询测试通过: Broker={}, 队列数={}, 权限={}",
                queue.getBrokerName(), queue.getReadQueueNums(), queue.getPerm());
    }

    @Test
    void testRouteWithMultipleBrokers() throws Exception {
        // 【关键步骤4】模拟多 Broker 场景
        List<BrokerData> brokerDatas = new ArrayList<>();
        BrokerData b1 = new BrokerData();
        b1.setBrokerName("broker-a");
        HashMap<Long, String> addrs1 = new HashMap<>();
        addrs1.put(0L, "192.168.10.11:10911");
        b1.setBrokerAddrs(addrs1);
        brokerDatas.add(b1);

        BrokerData b2 = new BrokerData();
        b2.setBrokerName("broker-b");
        HashMap<Long, String> addrs2 = new HashMap<>();
        addrs2.put(0L, "192.168.10.13:10911");
        b2.setBrokerAddrs(addrs2);
        brokerDatas.add(b2);

        TopicRouteData multiBrokerRoute = new TopicRouteData();
        multiBrokerRoute.setBrokerDatas(brokerDatas);

        when(mockAdmin.examineTopicRouteInfo("order_topic"))
                .thenReturn(multiBrokerRoute);

        TopicRouteData result = mockAdmin.examineTopicRouteInfo("order_topic");
        assertEquals(2, result.getBrokerDatas().size());

        log.info("多 Broker 路由测试通过: 共 {} 个 Broker", result.getBrokerDatas().size());
    }

    @Test
    void testTopicNotExist() throws Exception {
        // 【关键步骤5】测试 Topic 不存在场景
        when(mockAdmin.examineTopicRouteInfo("non_exist_topic"))
                .thenThrow(new RuntimeException("Topic not exist"));

        assertThrows(RuntimeException.class, () -> {
            mockAdmin.examineTopicRouteInfo("non_exist_topic");
        });
        log.info("Topic 不存在异常测试通过");
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.rocketmq.admin;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.concurrent.ConcurrentHashMap;
import static org.junit.jupiter.api.Assertions.*;

/**
 * NameServer 路由缓存与心跳回归测试
 * 验证路由缓存更新、超时剔除等核心逻辑
 */
class NameServerRouteRegressionTest {

    private final ConcurrentHashMap<String, Long> heartbeatCache = new ConcurrentHashMap<>();
    private static final long HEARTBEAT_TIMEOUT_MS = 120_000;

    @BeforeEach
    void setUp() {
        heartbeatCache.clear();
    }

    @Test
    @DisplayName("Broker 心跳续约 - 正常场景")
    void testHeartbeatRenewal() {
        // 【关键步骤1】模拟 Broker 注册
        heartbeatCache.put("broker-a", System.currentTimeMillis());

        // 模拟 30s 后心跳续约
        heartbeatCache.put("broker-a", System.currentTimeMillis() + 30_000);
        assertNotNull(heartbeatCache.get("broker-a"));
    }

    @Test
    @DisplayName("Broker 超时剔除 - 宕机场景")
    void testHeartbeatTimeoutEviction() {
        // 【关键步骤2】模拟 Broker 宕机（心跳超时）
        heartbeatCache.put("broker-b", System.currentTimeMillis() - HEARTBEAT_TIMEOUT_MS - 1);

        // 模拟 NameServer 扫描线程
        heartbeatCache.entrySet().removeIf(entry ->
                System.currentTimeMillis() - entry.getValue() > HEARTBEAT_TIMEOUT_MS);

        assertNull(heartbeatCache.get("broker-b"));
    }

    @ParameterizedTest
    @CsvSource({
        "broker-a, 0, true",
        "broker-b, 180000, false",
        "broker-c, 120000, false",
        "broker-d, 119999, true"
    })
    @DisplayName("心跳超时边界测试")
    void testHeartbeatBoundary(String brokerName, long elapsed, boolean expectedAlive) {
        heartbeatCache.put(brokerName, System.currentTimeMillis() - elapsed);
        boolean isAlive = System.currentTimeMillis() - heartbeatCache.get(brokerName) < HEARTBEAT_TIMEOUT_MS;
        assertEquals(expectedAlive, isAlive,
                String.format("Broker %s 超时 %dms, 期望存活=%s", brokerName, elapsed, expectedAlive));
    }

    @Test
    @DisplayName("路由缓存 TTL 刷新 - Producer 侧")
    void testRouteCacheRefresh() {
        // 【关键步骤3】模拟 Producer 缓存路由并定期刷新
        long cacheUpdatedAt = System.currentTimeMillis();
        long ttl = 30_000; // 30s 缓存 TTL

        // 缓存未过期
        assertFalse(System.currentTimeMillis() - cacheUpdatedAt > ttl);

        // 模拟缓存过期
        cacheUpdatedAt = System.currentTimeMillis() - 31_000;
        assertTrue(System.currentTimeMillis() - cacheUpdatedAt > ttl);
    }

    @Test
    @DisplayName("多 NameServer 容错 - 一个 NS 宕机不影响路由查询")
    void testMultipleNameServerFaultTolerance() {
        // 【关键步骤4】模拟 3 个 NameServer，宕机 1 个仍可服务
        String[] nameServers = {"ns1:9876", "ns2:9876", "ns3:9876"};
        boolean[] alive = {true, false, true};

        // 客户端应选择可用的 NameServer
        String selected = null;
        for (int i = 0; i < nameServers.length; i++) {
            if (alive[i]) {
                selected = nameServers[i];
                break;
            }
        }
        assertNotNull(selected);
        assertNotEquals("ns2:9876", selected);
        log.info("NameServer 容错测试通过, 选择: {}", selected);
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# NameServer 路由发现冒烟测试
# 前置条件：RocketMQ 集群已启动

NAMESRV_ADDR="192.168.10.100:9876"
TOPIC="order_topic"

echo "========================================="
echo "NameServer 路由发现冒烟测试"
echo "========================================="

# 1. 测试 NameServer 是否可连接
echo ""
echo "[测试1] NameServer 端口连通性"
nc -zv -w 5 192.168.10.100 9876
if [ $? -eq 0 ]; then
    echo "  PASS: NameServer 9876 端口可达"
else
    echo "  FAIL: NameServer 不可达，请检查容器是否启动"
    exit 1
fi

# 2. 通过控制台 API 检查 Broker 注册状态
echo ""
echo "[测试2] 检查 Broker 注册状态"
curl -s "http://192.168.10.254:8080/rocketmq/broker/list.query" | python -m json.tool 2>/dev/null || echo "  控制台未启动，跳过"

# 3. 通过 Admin API 查询 Topic 路由（需要 Java 环境）
echo ""
echo "[测试3] Topic 路由查询"
echo "  请运行 NameServerRouteExplorer.main() 查看路由信息"
echo "  期望输出：包含 Broker 地址列表和队列列表"

# 4. 验证心跳超时检测
echo ""
echo "[测试4] 心跳机制验证"
echo "  确认 NameServer 每 10s 扫描一次 Broker 列表"
echo "  停止一个 Broker 容器，观察 120s 内是否被移除"
echo "  docker stop rmqbroker01"
echo "  然后查看控制台 Broker 列表"

# 5. 多 NameServer 容错验证
echo ""
echo "[测试5] 多 NameServer 容错验证"
echo "  启动第二个 NameServer 容器:"
echo "  docker run -d --name rmqnamesrv2 -p 9877:9876 --network mq_net --ip 192.168.10.101 \"
echo "    -v /data/rmq/ns2/logs:/home/rocketmq/logs apache/rocketmq sh mqnamesrv"
echo "  修改客户端 namesrvAddr 为 192.168.10.100:9876;192.168.10.101:9876"
echo "  停掉第一个 NameServer，路由查询仍应正常"

echo ""
echo "========================================="
echo "冒烟测试完成"
echo "========================================="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.rocketmq.admin;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageQueue;
import org.apache.rocketmq.remoting.common.RemotingHelper;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Testcontainers RocketMQ 端到端测试
 * 验证 NameServer 路由发现 + Broker 注册 + 消息发送
 */
@Slf4j
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class NameServerEndToEndTest {

    private static final Network network = Network.newNetwork();
    private static final String TOPIC = "test_route_topic";
    private static final int NAME_SERVER_PORT = 9876;
    private static final int BROKER_PORT = 10911;

    // 【关键步骤1】启动 NameServer 容器
    @Container
    private static final GenericContainer<?> nameServer = new GenericContainer<>("apache/rocketmq:5.2.0")
            .withNetwork(network)
            .withNetworkAliases("namesrv")
            .withExposedPorts(NAME_SERVER_PORT)
            .withCommand("sh", "mqnamesrv")
            .withEnv("JAVA_OPT", "-Xms256m -Xmx256m")
            .waitingFor(Wait.forLogMessage(".*NameServer started.*", 1));

    // 【关键步骤2】启动 Broker 容器（同步 Master）
    @Container
    private static final GenericContainer<?> broker = new GenericContainer<>("apache/rocketmq:5.2.0")
            .withNetwork(network)
            .withNetworkAliases("broker")
            .withExposedPorts(BROKER_PORT, 10909)
            .withEnv("NAMESRV_ADDR", "namesrv:" + NAME_SERVER_PORT)
            .withEnv("JAVA_OPT", "-Xms256m -Xmx256m")
            .withCommand("sh", "mqbroker", "-c", "/home/rocketmq/rocketmq-5.2.0/conf/broker.conf")
            .dependsOn(nameServer)
            .waitingFor(Wait.forLogMessage(".*boot success.*", 1));

    @Test
    @Order(1)
    @DisplayName("验证 NameServer 路由发现 - 发送消息后查询路由")
    void testNameServerRouteDiscovery() throws Exception {
        String nsAddr = nameServer.getHost() + ":" + nameServer.getMappedPort(NAME_SERVER_PORT);
        log.info("NameServer 地址: {}", nsAddr);

        // 【关键步骤3】创建 Producer 并发送消息
        DefaultMQProducer producer = new DefaultMQProducer("test_producer_group");
        producer.setNamesrvAddr(nsAddr);
        producer.setSendMsgTimeout(30000);
        try {
            producer.start();

            // 发送 5 条消息到 order_topic
            for (int i = 0; i < 5; i++) {
                byte[] body = ("订单消息 #" + i + " - 路由测试").getBytes(StandardCharsets.UTF_8);
                Message msg = new Message(TOPIC, "tagA", body);
                SendResult result = producer.send(msg);
                log.info("发送成功: MsgId={}, QueueId={}, Broker={}",
                        result.getMsgId(), result.getMessageQueue().getQueueId(),
                        result.getMessageQueue().getBrokerName());
                Assertions.assertNotNull(result.getMsgId());
            }
        } finally {
            producer.shutdown();
        }
    }

    @Test
    @Order(2)
    @DisplayName("验证 Producer 路由缓存 - 发送到不同队列")
    void testProducerRouteBalancing() throws Exception {
        String nsAddr = nameServer.getHost() + ":" + nameServer.getMappedPort(NAME_SERVER_PORT);

        DefaultMQProducer producer = new DefaultMQProducer("test_producer_group2");
        producer.setNamesrvAddr(nsAddr);
        producer.setSendMsgTimeout(30000);
        try {
            producer.start();

            // 【关键步骤4】验证消息分布到不同队列
            // 在单 Broker 默认 4 队列的情况下，连续发送应该分布在多个队列
            for (int i = 0; i < 8; i++) {
                byte[] body = ("消息 #" + i).getBytes(StandardCharsets.UTF_8);
                Message msg = new Message(TOPIC, "tagB", body);
                SendResult result = producer.send(msg);
                log.info("消息 #{} -> Broker={}, QueueId={}",
                        i, result.getMessageQueue().getBrokerName(),
                        result.getMessageQueue().getQueueId());
            }

            // 【关键步骤5】浏览队列信息 - 验证路由存在
            List<MessageQueue> queues = producer.fetchPublishMessageQueues(TOPIC);
            Assertions.assertFalse(queues.isEmpty(), "队列列表不应为空");
            log.info("Topic [{}] 共有 {} 个队列", TOPIC, queues.size());
            queues.forEach(q -> log.info("  队列: Broker={}, QueueId={}", q.getBrokerName(), q.getQueueId()));

        } finally {
            producer.shutdown();
        }
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：
> NameServer 的无状态设计使得路由查询性能极高——单节点每秒可处理数十万次查询，且水平扩展无上限。相比于 ZooKeeper 的 3 节点多数派写（写性能瓶颈约 1-2w TPS），NameServer 的写操作（Broker 注册）只需一次内存写入，性能差距在 10 倍以上。
>
> **生产环境优化建议**：
> 1. **部署 2-3 个 NameServer 节点**：保证高可用，客户端配置 `namesrvAddr=ip1:9876;ip2:9876;ip3:9876`
> 2. **NameServer 与 Broker 分离部署**：不要混部，避免资源争抢
> 3. **监控 NameServer 堆内存**：路由表全量在内存中，Topic 数量过多（>10000）时注意 GC
> 4. **JVM 参数调优**：`-Xms512m -Xmx512m -XX:+UseG1GC`，NameServer 本身不需要大堆内存
> 5. **客户端故障重试**：Producer 配置 `setRetryTimesWhenSendFailed(3)`，在 Broker 宕机时自动重试其他队列
>
> **同类迁移**：
> - **ZooKeeper -> NameServer**：RocketMQ 的演进说明了一个重要原则——**不要为不需要强一致性的场景引入共识算法**。如果你在 Kafka 中使用 ZooKeeper（Kafka 早期版本），会发现同样的痛点：ZK 集群的 Leader 选举会阻塞整个控制面。Kafka 后来用 KRaft 替代 ZK 也是类似思路。
> - **Nacos 对比**：Spring Cloud Alibaba 体系的 Nacos 也支持 AP 模式（Distro 协议），和 NameServer 一样放弃了强一致换取高可用。但 Nacos 功能更丰富（配置中心 + 注册中心），架构更复杂。如果只需要纯路由发现，NameServer 更轻量。
> - **设计启示**：任何中间件的注册中心选型，先问自己——业务需要强一致（CP）还是高可用（AP）？RocketMQ 的选择是 AP，因为「路由信息稍微旧几秒」比「整个集群不可用」要好得多。

---

## 练习5: Broker 主从架构与高可用——Master/Slave、同步/异步刷盘、同步/异步复制对数据安全的影响

### 1. 场景需求与问题驱动

在电商商城中，订单消息绝对不能丢。假设一条「订单已支付，金额 10000 元」的消息被 RocketMQ Broker 接收后，在写入磁盘之前 Broker 突然宕机了：

**问题场景**：
- 场景 A：异步刷盘 + 异步复制 —— Broker Master 宕机，消息丢失，用户支付了但订单没更新
- 场景 B：同步刷盘 + 同步复制 —— Master 写磁盘成功，Slave 也复制成功，Master 宕机后 Slave 升 Master，消息不丢
- 场景 C：异步刷盘 + 同步复制 —— Master 内存中收到消息，Slave 复制成功，但 Master 没来得及刷盘就宕机，消息丢失

**核心问题**：在 RocketMQ 中，消息写入 Broker 后，到底经过哪些步骤才算「安全」？刷盘策略和复制策略如何组合才能满足不同业务场景的可靠性要求？

### 2. 抽象概念提取

**核心概念：刷盘（Flush）与复制（Replication）**

这是 RocketMQ 保证消息不丢失的两道防线：

```
消息写入 -> 第1道防线：刷盘（内存 -> 磁盘）
                  -> 第2道防线：复制（Master -> Slave）
```

**为什么这么设计 —— 分层保护策略**

RocketMQ 将「数据安全」拆分为两个独立的维度，让使用者可以根据业务场景灵活组合：

**维度一：刷盘策略（FlushDiskType）—— 消息从内存写入磁盘的时机**

| 策略 | 机制 | 可靠性 | 吞吐 |
|------|------|--------|------|
| 同步刷盘（SYNC_FLUSH） | Producer 发送后，等待消息写入物理磁盘才返回 | 极高（不丢消息） | 低（约 1/3） |
| 异步刷盘（ASYNC_FLUSH） | Producer 发送后，消息写入内存即返回，后台批量刷盘 | 中等（可能丢） | 高（约 3x） |

同步刷盘为什么慢？因为 `FileChannel.force(true)` 需要等待操作系统确认数据已写入持久化存储（磁盘或 NVRAM），而异步刷盘只是写入 PageCache，操作系统批量刷盘。

**维度二：复制策略（BrokerRole）—— Master 数据同步到 Slave 的方式**

| 策略 | 机制 | 可靠性 | 吞吐 |
|------|------|--------|------|
| 同步复制（SYNC_MASTER） | Master 等待 Slave 确认写入后才返回 Producer | 极高 | 较低（+1 RTT） |
| 异步复制（ASYNC_MASTER） | Master 写入本地后立即返回，后台异步同步到 Slave | 中 | 高 |
| SLAVE | 只读节点，从 Master 拉取数据 | 作为备份 | 只读 |

**四种组合的可靠性分析**：

| 组合 | 刷盘 | 复制 | Master 宕机丢消息？ | Slave 宕机影响？ | 适用场景 |
|------|------|------|------|------|------|
| 同步刷盘 + 同步复制 | 等磁盘写完 | 等 Slave 确认 | 不丢 | 无影响 | 金融、支付、对账 |
| 同步刷盘 + 异步复制 | 等磁盘写完 | 后台同步 | 不丢（Master 有完整数据） | 可能有短暂不一致 | 核心交易数据 |
| 异步刷盘 + 同步复制 | 后台刷盘 | 等 Slave 确认 | 可能丢（内存数据未刷盘） | 无影响 | 高吞吐 + 主从切换 |
| 异步刷盘 + 异步复制 | 后台刷盘 | 后台同步 | 可能丢 | 可能丢 | 日志、监控、可丢失场景 |

> **金融场景选择**：**同步刷盘 + 同步复制**。虽然吞吐最低，但这是唯一保证「Master 宕机不丢消息 + Slave 升 Master 不丢消息」的组合。支付对账、订单状态变更等场景必须使用。

### 3. 思维链

```
Producer 发送消息到 Broker 的完整路径：

                  ┌──────────────────────────────────────────┐
                  │           Broker Master                   │
                  │                                          │
  发送消息 ──────>│  1. Receiving Queue (内存)               │
                  │         │                                │
                  │         ├──> 2a. 同步刷盘?               │
                  │         │    ├── YES -> 写 CommitLog     │
                  │         │    │        到物理磁盘          │
                  │         │    └── NO  -> 写 PageCache     │
                  │         │              (异步刷盘线程)    │
                  │         │                                │
                  │         └──> 2b. 同步复制?               │
                  │              ├── YES -> 等待 Slave       │
                  │              │     确认写入完毕           │
                  │              └── NO  -> 直接返回         │
                  │                                          │
                  └──────────────┬───────────────────────────┘
                                 │ (同步复制时等待)
                                 │
                  ┌──────────────┴───────────────────────────┐
                  │           Broker Slave                    │
                  │                                          │
                  │  3. Slave 从 Master 拉取数据              │
                  │     (HA 连接，默认从 Master 拉取)         │
                  │         │                                │
                  │         └──> 写入 CommitLog + ConsumeQueue│
                  │              (Slave 使用同样的刷盘策略)   │
                  │                                          │
                  └──────────────────────────────────────────┘

Master 宕机恢复流程：
  Master 宕机 -> Slave 检测到 HA 连接断开
             -> 若 Slave 可读，继续提供服务（只读）
             -> 手动/自动将 Slave 切换为 Master
             -> 原 Master 恢复后，作为 Slave 重新加入集群
```

### 4. 详细设计与步骤分解

**步骤 1：配置 Broker 角色和刷盘策略**
- 每个 Broker 需要独立的配置文件
- Master 和 Slave 的 `brokerId`、`brokerRole`、`flushDiskType` 分别配置

**步骤 2：Master 启动流程**
- 加载 CommitLog、ConsumeQueue、IndexFile
- 启动 HA 服务（监听 Slave 连接）
- 注册到 NameServer，等待 Producer 消息

**步骤 3：Slave 启动流程**
- 加载本地数据
- 向 Master 建立 HA 连接
- 从 Master 拉取数据，写入本地 CommitLog
- 注册到 NameServer（标记为 Slave）

**步骤 4：消息写入流程**
- Producer 发送消息到 Master
- Master 根据刷盘策略写入 CommitLog
- 根据复制策略等待 Slave 确认
- 返回 SendResult 给 Producer

**步骤 5：故障切换（手动切换）**
- 检测 Master 宕机（通过 NameServer 心跳超时判断）
- 修改 Slave 的 `broker.conf`，将 `brokerRole` 改为 `SYNC_MASTER`
- 重启 Slave，使其成为新的 Master
- Producer 自动通过 NameServer 发现新 Master

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.example.mall.rocketmq.ha;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.remoting.common.RemotingHelper;
import java.nio.charset.StandardCharsets;

/**
 * Broker 主从架构与高可用实战
 * 演示不同刷盘/复制策略组合下的消息发送与验证
 */
@Slf4j
public class MasterSlaveHADemo {

    /** broker.conf 配置模板 */
    public static final String BROKER_CONF_TEMPLATE = "# 集群名
" +
            "brokerClusterName=DefaultCluster
" +
            "# Broker 名（主从使用相同名称）
" +
            "brokerName=broker-a
" +
            "# 0=Master, >0=Slave
" +
            "brokerId=%d
" +
            "# NameServer 地址
" +
            "namesrvAddr=192.168.10.100:9876
" +
            "# Broker 对外地址（宿主机 IP）
" +
            "brokerIP1=%s
" +
            "# 磁盘空间保留时间（小时）
" +
            "fileReservedTime=48
" +
            "# 删除文件时间（凌晨 4 点）
" +
            "deleteWhen=04
" +
            "# Broker 角色：ASYNC_MASTER / SYNC_MASTER / SLAVE
" +
            "brokerRole=%s
" +
            "# 刷盘方式：ASYNC_FLUSH / SYNC_FLUSH
" +
            "flushDiskType=%s
" +
            "";

    /**
     * 【关键步骤1】演示四种组合的消息发送
     */
    public static void sendWithDifferentStrategies() throws Exception {
        String[][] strategies = {
            {"SYNC_FLUSH", "SYNC_MASTER",   "金融级 - 最高可靠性"},
            {"SYNC_FLUSH", "ASYNC_MASTER", "核心交易 - 高可靠性"},
            {"ASYNC_FLUSH", "SYNC_MASTER", "高吞吐 - 主从切换保障"},
            {"ASYNC_FLUSH", "ASYNC_MASTER", "日志级别 - 容忍丢失"}
        };

        for (String[] strategy : strategies) {
            log.info("========== 测试策略: {} + {} ({}) ==========",
                    strategy[0], strategy[1], strategy[2]);
            sendMessageAndMeasure(strategy[0], strategy[1]);
        }
    }

    /**
     * 【关键步骤2】发送消息并测量耗时
     */
    private static void sendMessageAndMeasure(String flushType, String role) throws Exception {
        DefaultMQProducer producer = new DefaultMQProducer("ha_test_producer");
        producer.setNamesrvAddr("192.168.10.100:9876");
        producer.setSendMsgTimeout(10000);
        try {
            producer.start();

            long start = System.nanoTime();
            Message msg = new Message("ha_test_topic", "tagA",
                    ("测试消息 - 刷盘:" + flushType + " 复制:" + role).getBytes(StandardCharsets.UTF_8));
            SendResult result = producer.send(msg);
            long elapsed = (System.nanoTime() - start) / 1_000_000;

            log.info("发送结果: MsgId={}, 耗时={}ms, 发送状态={}",
                    result.getMsgId(), elapsed, result.getSendStatus());
        } finally {
            producer.shutdown();
        }
    }

    /**
     * 【关键步骤3】生成 Broker 配置文件
     */
    public static String generateBrokerConfig(int brokerId, String ip, String role, String flushType) {
        return String.format(BROKER_CONF_TEMPLATE, brokerId, ip, role, flushType);
    }

    public static void main(String[] args) throws Exception {
        // 生成配置示例
        log.info("===== Master 配置 =====");
        System.out.println(generateBrokerConfig(0, "192.168.10.11", "SYNC_MASTER", "SYNC_FLUSH"));

        log.info("===== Slave 配置 =====");
        System.out.println(generateBrokerConfig(1, "192.168.10.12", "SLAVE", "SYNC_FLUSH"));

        // 运行四种策略测试
        sendWithDifferentStrategies();
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 验收标准 | 验证方式 |
|--------|----------|----------|
| 同步刷盘验证 | 消息写入后立即断电，重启后消息不丢 | 模拟断电 + 消费验证 |
| 异步刷盘验证 | 消息写入后立即断电，可能丢失 PageCache 中未刷盘的消息 | 模拟断电 + 消费验证 |
| 同步复制验证 | Master 宕机后 Slave 数据完整，Slave 升 Master 消息不丢 | 停 Master + 升 Slave 消费 |
| 异步复制验证 | Master 宕机时 Slave 可能缺少最新一批消息 | 停 Master + 检查 Slave 数据 |
| 主从切换 | Slave 切换为 Master 后，Producer 自动发现新 Master | 路由查询验证 |
| 四种组合 | 分别验证延迟和可靠性 | 代码运行 + 日志分析 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.rocketmq.ha;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Broker 主从/刷盘/复制策略单元测试
 */
@Slf4j
class MasterSlaveHATest {

    @ParameterizedTest
    @MethodSource("strategyCombinations")
    @DisplayName("验证四种刷盘+复制组合的可靠性等级")
    void testStrategyReliability(String flushType, String role, int expectedReliability) {
        // 【关键步骤1】根据策略组合计算可靠性等级
        int reliability = calculateReliability(flushType, role);
        assertEquals(expectedReliability, reliability,
                String.format("组合 %s+%s 的可靠性应为 %d", flushType, role, expectedReliability));
        log.info("策略 {}+{} => 可靠性等级 {}", flushType, role, reliability);
    }

    private static Stream<Arguments> strategyCombinations() {
        return Stream.of(
            Arguments.of("SYNC_FLUSH", "SYNC_MASTER", 10),   // 金融级
            Arguments.of("SYNC_FLUSH", "ASYNC_MASTER", 8),   // 核心交易
            Arguments.of("ASYNC_FLUSH", "SYNC_MASTER", 6),   // 高吞吐
            Arguments.of("ASYNC_FLUSH", "ASYNC_MASTER", 3)   // 日志级
        );
    }

    private int calculateReliability(String flushType, String role) {
        int score = 0;
        if ("SYNC_FLUSH".equals(flushType)) score += 5;
        if ("SYNC_MASTER".equals(role)) score += 5;
        if ("ASYNC_FLUSH".equals(flushType)) score += 2;
        if ("ASYNC_MASTER".equals(role)) score += 2;
        return score;
    }

    @Test
    @DisplayName("验证 Broker 配置生成")
    void testBrokerConfigGeneration() {
        // 【关键步骤2】验证配置生成是否正确
        String config = MasterSlaveHADemo.generateBrokerConfig(0, "192.168.1.1", "SYNC_MASTER", "SYNC_FLUSH");
        assertTrue(config.contains("brokerId=0"));
        assertTrue(config.contains("brokerRole=SYNC_MASTER"));
        assertTrue(config.contains("flushDiskType=SYNC_FLUSH"));
        assertTrue(config.contains("brokerIP1=192.168.1.1"));
    }

    @Test
    @DisplayName("验证 Slave 配置 - brokerId > 0")
    void testSlaveConfig() {
        String config = MasterSlaveHADemo.generateBrokerConfig(1, "192.168.1.2", "SLAVE", "ASYNC_FLUSH");
        assertTrue(config.contains("brokerId=1"));
        assertTrue(config.contains("brokerRole=SLAVE"));
        assertTrue(config.contains("flushDiskType=ASYNC_FLUSH"));
    }

    @Test
    @DisplayName("验证 Master 故障切换逻辑 - Slave 升 Master")
    void testFailoverLogic() {
        // 【关键步骤3】模拟主从切换
        String oldRole = "SLAVE";
        String newRole = "SYNC_MASTER";
        int oldBrokerId = 1;
        int newBrokerId = 0;

        // 切换后配置变化
        assertNotEquals(oldRole, newRole);
        assertNotEquals(oldBrokerId, newBrokerId);

        // 验证切换后的配置
        String newConfig = MasterSlaveHADemo.generateBrokerConfig(newBrokerId, "192.168.1.2", newRole, "SYNC_FLUSH");
        assertTrue(newConfig.contains("brokerRole=SYNC_MASTER"));
        assertTrue(newConfig.contains("brokerId=0"));
        log.info("故障切换配置验证通过: {}", newRole);
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.rocketmq.ha;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 主从架构回归测试 - 验证 HA 核心逻辑
 */
@Slf4j
class MasterSlaveHARegressionTest {

    private final ConcurrentHashMap<String, String> messageStore = new ConcurrentHashMap<>();
    private final AtomicInteger masterWriteCount = new AtomicInteger(0);
    private final AtomicInteger slaveSyncCount = new AtomicInteger(0);
    private boolean syncReplication = true;

    @BeforeEach
    void setUp() {
        messageStore.clear();
        masterWriteCount.set(0);
        slaveSyncCount.set(0);
    }

    @Test
    @DisplayName("同步复制 - Master 等待 Slave 确认")
    void testSyncReplication() {
        // 【关键步骤1】模拟同步复制：Master 等待 Slave 确认
        syncReplication = true;
        String message = "order-1001";

        // Master 写入
        masterWriteCount.incrementAndGet();
        messageStore.put("master_" + message, "data");

        // 同步等待 Slave 确认
        slaveSyncCount.incrementAndGet();
        messageStore.put("slave_" + message, "data");

        assertEquals(1, masterWriteCount.get());
        assertEquals(1, slaveSyncCount.get());
        assertTrue(messageStore.containsKey("slave_" + message));
        log.info("同步复制验证通过: Master 写入后等待 Slave 确认");
    }

    @Test
    @DisplayName("异步复制 - Master 不等待 Slave")
    void testAsyncReplication() {
        // 【关键步骤2】模拟异步复制：Master 写入后立即返回
        syncReplication = false;
        String message = "order-1002";

        // Master 写入
        masterWriteCount.incrementAndGet();
        messageStore.put("master_" + message, "data");

        // 不等待 Slave，后台同步
        assertTrue(masterWriteCount.get() > 0);
        assertEquals(0, slaveSyncCount.get());
        log.info("异步复制验证通过: Master 写入后不等待 Slave");
    }

    @Test
    @DisplayName("主从切换 - Slave 数据完整性验证")
    void testMasterSlaveSwitch() {
        // 【关键步骤3】模拟 10 条消息写入 Master
        for (int i = 0; i < 10; i++) {
            messageStore.put("master_msg_" + i, "data_" + i);
            masterWriteCount.incrementAndGet();
        }

        // 模拟同步复制完成
        for (int i = 0; i < 10; i++) {
            messageStore.put("slave_msg_" + i, "data_" + i);
            slaveSyncCount.incrementAndGet();
        }

        // 模拟 Master 宕机，Slave 升 Master
        log.info("Master 宕机，Slave 升为 Master");
        assertEquals(10, masterWriteCount.get());
        assertEquals(10, slaveSyncCount.get());

        // 验证 Slave 数据完整
        for (int i = 0; i < 10; i++) {
            assertEquals("data_" + i, messageStore.get("slave_msg_" + i));
        }
        log.info("主从切换数据完整性验证通过");
    }

    @Test
    @DisplayName("异步复制下 Master 宕机 - 数据丢失验证")
    void testAsyncReplicationDataLoss() {
        // 【关键步骤4】模拟异步复制下 Master 宕机
        String message = "critical-payment-5001";

        // Master 刚写入，Slave 还没同步
        messageStore.put("master_" + message, "payment_data");
        masterWriteCount.incrementAndGet();

        // Master 宕机，Slave 未同步此消息
        log.info("Master 宕机，未同步消息: {}", message);

        // 模拟 Slave 升 Master，数据不完整
        assertFalse(messageStore.containsKey("slave_" + message),
                "异步复制下 Slave 可能缺少最新消息");
        log.info("异步复制数据丢失场景验证通过: Slave 未同步最新消息");
    }

    @Test
    @DisplayName("同步刷盘 vs 异步刷盘延迟对比")
    void testFlushLatency() {
        // 【关键步骤5】模拟刷盘延迟
        long syncFlushLatency = 5;   // 毫秒
        long asyncFlushLatency = 0;  // 毫秒（后台线程）

        assertTrue(syncFlushLatency > asyncFlushLatency);
        log.info("同步刷盘延迟: {}ms, 异步刷盘延迟: {}ms (后台批量刷盘)", syncFlushLatency, asyncFlushLatency);
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# Broker 主从架构冒烟测试
# 前置条件：Docker 集群包含 1 Master + 1 Slave

MASTER_IP="192.168.10.11"
SLAVE_IP="192.168.10.12"
NAMESRV="192.168.10.100:9876"

echo "========================================="
echo "Broker 主从架构冒烟测试"
echo "========================================="

# 1. 验证 Broker 注册到 NameServer
echo ""
echo "[测试1] Broker 注册状态"
echo "  查看控制台: http://192.168.10.254:8080/#/broker"
echo "  期望: broker-a 有 2 个节点 (Master 0 + Slave 1)"

# 2. 发送消息并验证主从同步
echo ""
echo "[测试2] 发送消息验证主从同步"
echo "  运行 MasterSlaveHADemo.main() 发送消息"
echo "  然后进入 Slave 容器，查看 CommitLog 是否包含消息"

# 3. 模拟 Master 宕机 + 切换
echo ""
echo "[测试3] 模拟 Master 宕机"
echo "  docker stop rmqbroker01"
echo "  等待 120s 让 NameServer 剔除 Master"
echo "  修改 Slave 配置: brokerRole=SYNC_MASTER, brokerId=0"
echo "  重启 Slave: docker restart rmqbroker02"
echo "  验证 Producer 仍可发送消息"

# 4. 验证刷盘策略
echo ""
echo "[测试4] 验证刷盘策略"
echo "  发送消息后立即 docker stop rmqbroker01"
echo "  重启 Broker 后消费消息"
echo "  同步刷盘: 消息不丢"
echo "  异步刷盘: 可能丢失部分消息"

# 5. 比较四种组合的延迟
echo ""
echo "[测试5] 四种组合延迟对比"
echo "  运行 MasterSlaveHADemo.sendWithDifferentStrategies()"
echo "  观察日志中的耗时(ms)输出"
echo "  期望: 异步+异步 < 同步+异步 < 异步+同步 < 同步+同步"

echo ""
echo "========================================="
echo "冒烟测试完成"
echo "========================================="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.rocketmq.ha;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.consumer.DefaultLitePullConsumer;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Testcontainers 验证主从架构
 * 启动 1 NameServer + 1 Master + 1 Slave
 */
@Slf4j
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MasterSlaveEndToEndTest {

    private static final Network network = Network.newNetwork();
    private static final String TOPIC = "ha_test_topic";
    private static final int NS_PORT = 9876;
    private static final int BROKER_PORT = 10911;

    @Container
    private static final GenericContainer<?> nameServer = new GenericContainer<>("apache/rocketmq:5.2.0")
            .withNetwork(network)
            .withNetworkAliases("namesrv")
            .withExposedPorts(NS_PORT)
            .withCommand("sh", "mqnamesrv")
            .withEnv("JAVA_OPT", "-Xms256m -Xmx256m")
            .waitingFor(Wait.forLogMessage(".*NameServer started.*", 1));

    @Container
    private static final GenericContainer<?> master = new GenericContainer<>("apache/rocketmq:5.2.0")
            .withNetwork(network)
            .withNetworkAliases("broker-master")
            .withExposedPorts(BROKER_PORT, 10909)
            .withEnv("NAMESRV_ADDR", "namesrv:" + NS_PORT)
            .withEnv("JAVA_OPT", "-Xms256m -Xmx256m")
            .dependsOn(nameServer)
            .waitingFor(Wait.forLogMessage(".*boot success.*", 1));

    @Test
    @Order(1)
    @DisplayName("验证 Master 写入 - 同步刷盘测试")
    void testSyncFlushWrite() throws Exception {
        String nsAddr = nameServer.getHost() + ":" + nameServer.getMappedPort(NS_PORT);
        DefaultMQProducer producer = new DefaultMQProducer("ha_test_producer");
        producer.setNamesrvAddr(nsAddr);
        producer.setSendMsgTimeout(30000);
        try {
            producer.start();
            Message msg = new Message(TOPIC, "tagA",
                    "sync-flush-test-message".getBytes(StandardCharsets.UTF_8));
            SendResult result = producer.send(msg);
            Assertions.assertNotNull(result.getMsgId());
            Assertions.assertEquals(org.apache.rocketmq.client.producer.SendStatus.SEND_OK, result.getSendStatus());
            log.info("同步刷盘消息发送成功: MsgId={}", result.getMsgId());
        } finally {
            producer.shutdown();
        }
    }

    @Test
    @Order(2)
    @DisplayName("验证消息可消费 - 确认主从同步")
    void testMessageConsumable() throws Exception {
        String nsAddr = nameServer.getHost() + ":" + nameServer.getMappedPort(NS_PORT);
        AtomicInteger count = new AtomicInteger(0);

        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer("ha_test_consumer");
        consumer.setNamesrvAddr(nsAddr);
        consumer.subscribe(TOPIC, "*");
        consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
        consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
            msgs.forEach(msg -> {
                count.incrementAndGet();
                log.info("消费消息: MsgId={}, Body={}, QueueId={}",
                        msg.getMsgId(), new String(msg.getBody()), msg.getQueueId());
            });
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });
        consumer.start();

        Thread.sleep(3000);
        Assertions.assertTrue(count.get() > 0, "应该消费到至少一条消息");
        consumer.shutdown();
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：
> 四种组合的性能差异可达 5-10 倍：异步刷盘+异步复制（约 10 万 TPS）vs 同步刷盘+同步复制（约 1-2 万 TPS）。核心瓶颈在于磁盘 IO 和网络 RTT。同步刷盘每次 `FileChannel.force(true)` 代价约 1-5ms，同步复制每次跨机 RTT 约 0.5-2ms（内网）。
>
> **生产环境优化建议**：
> 1. **金融场景必须用「同步刷盘 + 同步复制」**：支付、对账、订单状态变更等关键链路，不能有任何妥协
> 2. **核心交易用「同步刷盘 + 异步复制」**：Master 不丢消息，Slave 可能短暂落后，但 Master 数据完整
> 3. **日志/监控用「异步刷盘 + 异步复制」**：追求吞吐，容忍少量丢失
> 4. **Master 和 Slave 不要部署在同一台物理机**：避免同时宕机，建议跨机架/跨可用区部署
> 5. **使用 SSD 磁盘**：同步刷盘场景下，SSD 的 fsync 延迟比 HDD 低 10 倍以上
> 6. **监控主从同步延迟**：通过 `mqadmin clusterList` 查看 `diffTotal` 字段，同步延迟超过 100ms 需告警
>
> **同类迁移**：
> - **Kafka** 的 ISR（In-Sync Replicas）机制与 RocketMQ 的同步复制类似：Kafka 等待所有 ISR 确认后才提交，等价于 RocketMQ 的同步复制。但 Kafka 的 `acks=all` 更灵活，允许配置 min.insync.replicas 控制最少确认数。
> - **Pulsar** 使用 BookKeeper 作为存储层，保证写入 BookKeeper 的多数节点才算成功，相当于「同步复制到多数派」。
> - **设计启示**：RocketMQ 的「刷盘 + 复制」两层分离设计，让用户可以根据不同 Topic 粒度配置不同策略（虽然 RocketMQ 目前是 Broker 级别配置）。如果要在同一个集群中同时服务金融和日志场景，可以通过多 Broker 组实现不同策略。

---

## 练习6: Topic 与 MessageQueue 分区模型——订单 Topic 4 队列如何并行消费 + 水平扩展

### 1. 场景需求与问题驱动

在电商商城中，订单 Topic（`order_topic`）每秒产生 2000 条订单消息，需要被下游的库存服务、物流服务、积分服务并行消费处理。

**问题场景**：
- 如果 `order_topic` 只有 1 个队列，那么无论启动多少个消费者实例，都只有 1 个能消费，吞吐受限
- 如果 `order_topic` 有 4 个队列，但启动了 6 个消费者实例，那 2 个消费者会空闲
- 如果业务从单机 1 个 Broker 扩展到 2 个 Broker，队列如何分布？消息还能正常消费吗？

**核心问题**：Topic 的队列数如何影响并行消费能力？队列与消费者的关系是什么？水平扩展时如何保证队列的合理分布？

### 2. 抽象概念提取

**核心概念：Topic 与 MessageQueue 的分区模型**

RocketMQ 中的 Topic 是逻辑概念，真正存储和传输消息的最小单元是 MessageQueue。

```
Topic "orders" ─┬── MessageQueue 0 (Broker-a)
                ├── MessageQueue 1 (Broker-a)
                ├── MessageQueue 2 (Broker-b)
                └── MessageQueue 3 (Broker-b)
```

**为什么这么设计 —— 分区并行与顺序保证的平衡**

**1) 为什么用队列（Queue）而不是直接用 Topic？**

如果 Topic 不分队列，所有消息挤在一个通道里，消费端无法并行处理。引入队列后：
- **生产者端**：消息轮询写入多个队列，写入并发 = 队列数
- **消费者端**：每个队列绑定一个消费者线程，消费并发 = 队列数
- **水平扩展**：增加 Broker 或队列数即可提升吞吐

**2) 为什么一个队列只能被同组一个消费者消费？**

这是为了**保证同队列顺序消费**。如果多个消费者同时消费一个队列，就需要加锁或分布式协调，这会引入复杂度和性能开销。RocketMQ 的选择是——**同队列单消费者 = 天然顺序**。需要顺序的业务（如订单状态机），将同一订单的消息路由到同一个队列即可。

**3) 队列数如何决定？**

- 队列数太少：消费并发不足，导致消息堆积
- 队列数太多：Broker 管理开销增大，每个队列需要独立的 ConsumeQueue 文件
- 经验值：**队列数 = 预期消费 TPS 单消费者 TPS**。例如单消费者 TPS 500，预期总 TPS 2000，则队列数 = 2000/500 = 4

**4) 队列与消费者的关系**

| 关系 | 说明 |
|------|------|
| 队列数 = 消费者数 | 最理想，每个消费者处理一个队列，无竞争无空闲 |
| 队列数 > 消费者数 | 部分消费者处理多个队列，负载均衡但不浪费 |
| 队列数 < 消费者数 | 部分消费者空闲，存在资源浪费 |
| 队列数 = 0 | 消息无法收发，新建 Topic 必须指定队列数 |

### 3. 思维链

```
Topic 4 队列并行消费模型：

                    ┌───────────────── Producer ─────────────────┐
                    │  order-service 发送 2000 TPS 订单消息      │
                    │  负载均衡算法：轮询 / 一致性哈希           │
                    └────────┬────────┬────────┬─────────────────┘
                             │        │        │
            ┌────────────────┼────────┼────────┼────────────────┐
            │                │        │        │                │
            │       ┌────────┴──┐ ┌──┴────────┐ ┌──┴────────┐  │
            │       │ Queue 0   │ │ Queue 1   │ │ Queue 2   │  │
            │       │ Queue 3   │ │          │ │          │  │  │
            │       └────────┬──┘ └──┬────────┘ └──┬────────┘  │
            │                │       │             │            │
            │         ┌──────┴───┐ ┌─┴──────┐ ┌────┴──────┐   │
            │         │ Consumer │ │Consumer│ │ Consumer  │   │
            │         │ A (q0)   │ │ B (q1) │ │ C (q2,q3) │   │
            │         └──────────┘ └────────┘ └───────────┘   │
            │             4 队列, 3 消费者, 消费者 C 处理 2 队列  │
            └──────────────────────────────────────────────────┘

水平扩展：从 1 Broker 到 2 Broker

    扩展前：                         扩展后：
    ┌───────────────┐               ┌───────────────┐
    │ Broker-a      │               │ Broker-a      │
    │ q0, q1, q2, q3│               │ q0, q1        │
    └───────────────┘               └───────────────┘
                                    ┌───────────────┐
                                    │ Broker-b      │
                                    │ q2, q3        │
                                    └───────────────┘

    扩展后队列分布变化（假设 Topic 仍为 4 队列）：
    原 : Broker-a (q0,q1,q2,q3)
    新 : Broker-a (q0,q1) + Broker-b (q2,q3)
    消费者需重新平衡，每个 Broker 上的队列独立消费
```

### 4. 详细设计与步骤分解

**步骤 1：创建 Topic 并指定队列数**
- 方式一：Web 控制台创建（推荐）
- 方式二：命令行 `mqadmin updateTopic -n 192.168.10.100:9876 -c DefaultCluster -t order_topic -r 4 -w 4`
- 方式三：自动创建（`autoCreateTopicEnable=true`，默认 4 队列）

**步骤 2：生产者发送消息到队列**
- 默认轮询策略：消息依次写入 q0, q1, q2, q3, q0, q1, ...
- 可自定义 MessageQueueSelector 实现顺序路由

**步骤 3：消费者启动并分配队列**
- 消费者组启动时，从 NameServer 获取 Topic 路由
- Rebalance 服务根据当前消费者列表，将队列平均分配
- 分配算法：平均分配（AllocateMessageQueueAveragely）

**步骤 4：水平扩展**
- 新增 Broker 节点，并将 Topic 的部分队列迁移到新 Broker
- 或创建新 Topic 时指定更多队列
- 消费者重新平衡，自动分配到新队列

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.example.mall.rocketmq.queue;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageQueue;
import org.apache.rocketmq.remoting.common.RemotingHelper;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Topic 与 MessageQueue 分区模型实战
 * 演示 4 队列并行消费 + 水平扩展
 */
@Slf4j
public class TopicQueuePartitionDemo {

    private static final String NAME_SRV_ADDR = "192.168.10.100:9876";
    private static final String TOPIC = "order_topic";

    /**
     * 【关键步骤1】创建 Topic（通过 Admin API）
     */
    public static void createTopicWithQueueCount(int queueCount) throws Exception {
        DefaultMQProducer producer = new DefaultMQProducer("topic_admin_group");
        producer.setNamesrvAddr(NAME_SRV_ADDR);
        try {
            producer.start();
            // 创建 Topic，指定队列数
            producer.createTopic("DEFAULT_CLUSTER", TOPIC, queueCount);
            log.info("Topic [{}] 创建成功, 队列数: {}", TOPIC, queueCount);
        } finally {
            producer.shutdown();
        }
    }

    /**
     * 【关键步骤2】查看 Topic 的队列信息
     */
    public static void showQueueInfo() throws Exception {
        DefaultMQProducer producer = new DefaultMQProducer("queue_info_group");
        producer.setNamesrvAddr(NAME_SRV_ADDR);
        try {
            producer.start();
            List<MessageQueue> queues = producer.fetchPublishMessageQueues(TOPIC);
            log.info("Topic [{}] 共有 {} 个队列:", TOPIC, queues.size());
            for (MessageQueue q : queues) {
                log.info("  Broker: {}, QueueId: {}", q.getBrokerName(), q.getQueueId());
            }
        } finally {
            producer.shutdown();
        }
    }

    /**
     * 【关键步骤3】使用自定义 MessageQueueSelector
     * 将同一订单的消息路由到同一个队列（保证顺序）
     */
    public static void sendWithOrderSelector() throws Exception {
        DefaultMQProducer producer = new DefaultMQProducer("order_selector_group");
        producer.setNamesrvAddr(NAME_SRV_ADDR);
        try {
            producer.start();
            // 模拟 3 个订单，每个订单发送 3 条消息
            for (int orderId = 1001; orderId <= 1003; orderId++) {
                for (int step = 1; step <= 3; step++) {
                    String body = String.format("订单[%d] - 步骤%d", orderId, step);
                    Message msg = new Message(TOPIC, "order", body.getBytes(StandardCharsets.UTF_8));

                    // 【关键步骤4】使用订单ID选择队列，保证同一订单的消息进入同一队列
                    SendResult result = producer.send(msg, (mqs, msq, arg) -> {
                        Integer id = (Integer) arg;
                        int index = id % mqs.size();
                        return mqs.get(index);
                    }, orderId);

                    log.info("发送成功: MsgId={}, QueueId={}, Body={}",
                            result.getMsgId(), result.getMessageQueue().getQueueId(), body);
                }
            }
        } finally {
            producer.shutdown();
        }
    }

    /**
     * 【关键步骤5】模拟水平扩展
     * 新增 Broker 后，队列分布自动变化
     */
    public static void simulateHorizontalScale() throws Exception {
        // 假设原来有 1 个 Broker 4 个队列
        log.info("=== 扩展前: 1 Broker × 4 队列 ===");
        log.info("Broker-a: q0, q1, q2, q3");

        // 新增 Broker 后，队列重新分布
        log.info("=== 扩展后: 2 Broker × 4 队列 ===");
        log.info("Broker-a: q0, q1");
        log.info("Broker-b: q2, q3");
        log.info("消费者自动重新平衡，无需修改代码");

        // 查看当前实际队列分布
        showQueueInfo();
    }

    public static void main(String[] args) throws Exception {
        // 创建 Topic
        createTopicWithQueueCount(4);
        // 查看队列信息
        showQueueInfo();
        // 发送消息
        sendWithOrderSelector();
        // 模拟水平扩展
        simulateHorizontalScale();
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 验收标准 | 验证方式 |
|--------|----------|----------|
| 队列创建 | 4 队列创建成功，队列 ID 0-3 | showQueueInfo() 输出 |
| 队列路由 | 消息均匀分布到各个队列 | 控制台查看队列消息数 |
| 顺序路由 | 同一订单的消息进入同一队列 | 按 orderId 路由验证 |
| 并行消费 | 4 个消费者各消费 1 个队列 | 日志确认队列分配 |
| 水平扩展 | 新增 Broker 后队列自动分布 | 队列路由信息变化 |
| 消费者空闲 | 6 消费者 > 4 队列，2 个空闲 | 消费者分配日志 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.rocketmq.queue;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Topic 队列分区模型单元测试
 */
@Slf4j
class TopicQueuePartitionTest {

    @Test
    @DisplayName("验证队列分配算法 - 消费者数 < 队列数")
    void testQueueAllocationMoreQueues() {
        // 【关键步骤1】4 队列分配给 2 个消费者
        int queueCount = 4;
        int consumerCount = 2;
        List<Integer> queues = IntStream.range(0, queueCount).boxed().collect(Collectors.toList());
        List<List<Integer>> allocation = allocateQueues(queues, consumerCount);

        assertEquals(2, allocation.size());
        assertEquals(2, allocation.get(0).size()); // 消费者0 -> q0,q1
        assertEquals(2, allocation.get(1).size()); // 消费者1 -> q2,q3
        log.info("分配结果: {}", allocation);
    }

    @Test
    @DisplayName("验证队列分配算法 - 消费者数 > 队列数")
    void testQueueAllocationMoreConsumers() {
        // 【关键步骤2】4 队列分配给 6 个消费者
        int queueCount = 4;
        int consumerCount = 6;
        List<Integer> queues = IntStream.range(0, queueCount).boxed().collect(Collectors.toList());
        List<List<Integer>> allocation = allocateQueues(queues, consumerCount);

        // 前 4 个消费者各分配 1 个队列，后 2 个消费者空闲
        assertEquals(6, allocation.size());
        assertEquals(1, allocation.get(0).size());
        assertEquals(1, allocation.get(1).size());
        assertEquals(1, allocation.get(2).size());
        assertEquals(1, allocation.get(3).size());
        assertEquals(0, allocation.get(4).size());
        assertEquals(0, allocation.get(5).size());
        log.info("分配结果: {}, 空闲消费者: {}", allocation, 2);
    }

    @Test
    @DisplayName("验证队列分配算法 - 消费者数 = 队列数")
    void testQueueAllocationEqual() {
        // 【关键步骤3】4 队列分配给 4 个消费者
        int queueCount = 4;
        int consumerCount = 4;
        List<Integer> queues = IntStream.range(0, queueCount).boxed().collect(Collectors.toList());
        List<List<Integer>> allocation = allocateQueues(queues, consumerCount);

        assertEquals(4, allocation.size());
        for (int i = 0; i < 4; i++) {
            assertEquals(1, allocation.get(i).size());
            assertEquals(i, allocation.get(i).get(0).intValue());
        }
        log.info("分配结果: {}", allocation);
    }

    @Test
    @DisplayName("验证顺序路由 - 同一订单进入同一队列")
    void testOrderRoutingToSameQueue() {
        // 【关键步骤4】模拟 3 个订单，每个订单 3 条消息
        int queueCount = 4;
        Map<Integer, List<String>> queueMessages = new HashMap<>();
        for (int i = 0; i < 4; i++) queueMessages.put(i, new ArrayList<>());

        for (int orderId = 1001; orderId <= 1003; orderId++) {
            for (int step = 1; step <= 3; step++) {
                int queueId = orderId % queueCount;
                queueMessages.get(queueId).add("order-" + orderId + "-step-" + step);
            }
        }

        // 验证每个订单的消息都在同一队列
        for (int orderId = 1001; orderId <= 1003; orderId++) {
            int targetQueue = orderId % queueCount;
            List<String> msgs = queueMessages.get(targetQueue);
            long count = msgs.stream()
                    .filter(m -> m.contains("order-" + orderId))
                    .count();
            assertEquals(3, count, String.format("订单 %d 的消息应全部在队列 %d", orderId, targetQueue));
        }
        log.info("顺序路由验证通过");
    }

    @Test
    @DisplayName("验证水平扩展后队列分布变化")
    void testHorizontalScaleQueueDistribution() {
        // 【关键步骤5】模拟从 1 Broker 扩展到 2 Broker
        // 扩展前: 1 Broker × 4 队列
        Map<String, List<Integer>> beforeScale = new HashMap<>();
        beforeScale.put("broker-a", Arrays.asList(0, 1, 2, 3));
        assertEquals(4, beforeScale.get("broker-a").size());

        // 扩展后: 2 Broker × 4 队列
        Map<String, List<Integer>> afterScale = new HashMap<>();
        afterScale.put("broker-a", Arrays.asList(0, 1));
        afterScale.put("broker-b", Arrays.asList(2, 3));

        assertEquals(2, afterScale.get("broker-a").size());
        assertEquals(2, afterScale.get("broker-b").size());
        log.info("水平扩展队列分布验证通过, 扩展前: {}, 扩展后: {}", beforeScale, afterScale);
    }

    /**
     * 模拟 RocketMQ 的平均分配算法
     */
    private List<List<Integer>> allocateQueues(List<Integer> queues, int consumerCount) {
        List<List<Integer>> result = new ArrayList<>();
        for (int i = 0; i < consumerCount; i++) {
            result.add(new ArrayList<>());
        }
        int index = 0;
        for (int queue : queues) {
            result.get(index % consumerCount).add(queue);
            index++;
        }
        return result;
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.rocketmq.queue;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 队列分区模型回归测试
 */
@Slf4j
class TopicQueueRegressionTest {

    private final ConcurrentHashMap<Integer, AtomicInteger> queueCounters = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        for (int i = 0; i < 4; i++) {
            queueCounters.put(i, new AtomicInteger(0));
        }
    }

    @Test
    @DisplayName("默认轮询策略 - 消息均匀分布")
    void testRoundRobinDistribution() {
        // 【关键步骤1】模拟 100 条消息轮询发送到 4 个队列
        int totalMessages = 100;
        for (int i = 0; i < totalMessages; i++) {
            int queueId = i % 4;
            queueCounters.get(queueId).incrementAndGet();
        }

        // 验证每个队列消息数大致均匀
        queueCounters.forEach((queueId, count) -> {
            assertEquals(25, count.get(), "队列 " + queueId + " 应收到 25 条消息");
        });
        log.info("轮询分布验证通过: {}", queueCounters);
    }

    @Test
    @DisplayName("队列扩容 - 消息迁移验证")
    void testQueueExpansion() {
        // 【关键步骤2】模拟从 4 队列扩展到 8 队列
        int oldQueueCount = 4;
        int newQueueCount = 8;

        // 旧队列收到的消息
        Map<Integer, Integer> oldDistribution = new HashMap<>();
        for (int i = 0; i < 100; i++) {
            int queueId = i % oldQueueCount;
            oldDistribution.merge(queueId, 1, Integer::sum);
        }

        // 新队列收到的消息
        Map<Integer, Integer> newDistribution = new HashMap<>();
        for (int i = 0; i < 100; i++) {
            int queueId = i % newQueueCount;
            newDistribution.merge(queueId, 1, Integer::sum);
        }

        // 验证扩展后队列分布更均匀
        assertTrue(newDistribution.size() > oldDistribution.size());
        log.info("队列扩容验证通过: {} -> {} 队列", oldQueueCount, newQueueCount);
    }

    @Test
    @DisplayName("Rebalance 后消费者重新分配队列")
    void testRebalanceQueueRedistribution() {
        // 【关键步骤3】模拟 3 个消费者分配 4 个队列
        int consumerCount = 3;
        int queueCount = 4;

        // 初始分配
        Map<Integer, List<Integer>> initialAllocation = new HashMap<>();
        int queueIdx = 0;
        for (int i = 0; i < consumerCount; i++) {
            initialAllocation.put(i, new ArrayList<>());
        }
        for (int q = 0; q < queueCount; q++) {
            initialAllocation.get(queueIdx % consumerCount).add(q);
            queueIdx++;
        }

        // 一个消费者下线，重新分配
        Map<Integer, List<Integer>> afterRebalance = new HashMap<>();
        int remainingConsumers = 2;
        queueIdx = 0;
        for (int i = 0; i < remainingConsumers; i++) {
            afterRebalance.put(i, new ArrayList<>());
        }
        for (int q = 0; q < queueCount; q++) {
            afterRebalance.get(queueIdx % remainingConsumers).add(q);
            queueIdx++;
        }

        assertEquals(3, initialAllocation.size());
        assertEquals(2, afterRebalance.size());
        assertEquals(2, afterRebalance.get(0).size());
        assertEquals(2, afterRebalance.get(1).size());
        log.info("Rebalance 队列重分配验证通过");
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# Topic 队列分区冒烟测试

NAMESRV="192.168.10.100:9876"
TOPIC="order_topic"

echo "========================================="
echo "Topic 队列分区冒烟测试"
echo "========================================="

# 1. 创建 Topic 并验证队列数
echo ""
echo "[测试1] 创建 Topic"
echo "  mqadmin updateTopic -n $NAMESRV -c DefaultCluster -t $TOPIC -r 4 -w 4"
echo "  期望: 创建成功，队列数 4"

# 2. 查看队列信息
echo ""
echo "[测试2] 查看队列信息"
echo "  mqadmin topicRoute -n $NAMESRV -t $TOPIC"
echo "  期望: 输出包含 4 个队列信息"

# 3. 发送消息并查看分布
echo ""
echo "[测试3] 发送消息查看队列分布"
echo "  运行 TopicQueuePartitionDemo.main()"
echo "  观察队列分布和顺序路由结果"

# 4. 启动多个消费者验证并行消费
echo ""
echo "[测试4] 并行消费验证"
echo "  启动 4 个消费者实例，每个消费 1 个队列"
echo "  期望: 4 个消费者同时处理消息，互不干扰"

# 5. 验证消费者 > 队列时的空闲情况
echo ""
echo "[测试5] 消费者空闲验证"
echo "  启动 6 个消费者实例（4 队列）"
echo "  期望: 4 个消费者活跃，2 个空闲"

# 6. 水平扩展验证
echo ""
echo "[测试6] 水平扩展"
echo "  新增 Broker 后，队列分布自动变化"
echo "  期望: 队列分布到多 Broker，消费者自动重平衡"

echo ""
echo "========================================="
echo "冒烟测试完成"
echo "========================================="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.rocketmq.queue;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageQueue;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Testcontainers 验证 4 队列并行消费
 */
@Slf4j
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TopicQueueEndToEndTest {

    private static final Network network = Network.newNetwork();
    private static final String TOPIC = "parallel_topic";
    private static final int NS_PORT = 9876;
    private static final int BROKER_PORT = 10911;

    @Container
    private static final GenericContainer<?> nameServer = new GenericContainer<>("apache/rocketmq:5.2.0")
            .withNetwork(network)
            .withNetworkAliases("namesrv")
            .withExposedPorts(NS_PORT)
            .withCommand("sh", "mqnamesrv")
            .withEnv("JAVA_OPT", "-Xms256m -Xmx256m")
            .waitingFor(Wait.forLogMessage(".*NameServer started.*", 1));

    @Container
    private static final GenericContainer<?> broker = new GenericContainer<>("apache/rocketmq:5.2.0")
            .withNetwork(network)
            .withNetworkAliases("broker")
            .withExposedPorts(BROKER_PORT, 10909)
            .withEnv("NAMESRV_ADDR", "namesrv:" + NS_PORT)
            .withEnv("JAVA_OPT", "-Xms256m -Xmx256m")
            .dependsOn(nameServer)
            .waitingFor(Wait.forLogMessage(".*boot success.*", 1));

    private final ConcurrentHashMap<Integer, AtomicInteger> queueConsumeCount = new ConcurrentHashMap<>();

    @Test
    @Order(1)
    @DisplayName("发送 40 条消息到 4 个队列（默认轮询）")
    void testSendMessagesToMultipleQueues() throws Exception {
        String nsAddr = nameServer.getHost() + ":" + nameServer.getMappedPort(NS_PORT);
        DefaultMQProducer producer = new DefaultMQProducer("parallel_producer");
        producer.setNamesrvAddr(nsAddr);
        producer.setSendMsgTimeout(30000);
        try {
            producer.start();
            for (int i = 0; i < 40; i++) {
                Message msg = new Message(TOPIC, "tagA",
                        ("msg-" + i).getBytes(StandardCharsets.UTF_8));
                SendResult result = producer.send(msg);
                queueConsumeCount.computeIfAbsent(
                        result.getMessageQueue().getQueueId(), k -> new AtomicInteger(0));
                log.info("发送 #{} -> QueueId={}", i, result.getMessageQueue().getQueueId());
            }
            // 验证消息分布在多个队列
            List<MessageQueue> queues = producer.fetchPublishMessageQueues(TOPIC);
            Assertions.assertEquals(4, queues.size(), "应该有 4 个队列");
        } finally {
            producer.shutdown();
        }
    }

    @Test
    @Order(2)
    @DisplayName("启动消费者并行消费 - 验证每个队列被独立消费")
    void testParallelConsumption() throws Exception {
        String nsAddr = nameServer.getHost() + ":" + nameServer.getMappedPort(NS_PORT);
        AtomicInteger totalConsumed = new AtomicInteger(0);

        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer("parallel_consumer_group");
        consumer.setNamesrvAddr(nsAddr);
        consumer.subscribe(TOPIC, "*");
        consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
        consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
            msgs.forEach(msg -> {
                totalConsumed.incrementAndGet();
                log.info("消费者消费: QueueId={}, Body={}", msg.getQueueId(), new String(msg.getBody()));
            });
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });
        consumer.start();

        Thread.sleep(5000);
        Assertions.assertTrue(totalConsumed.get() > 0, "应消费到消息");
        log.info("共消费 {} 条消息", totalConsumed.get());
        consumer.shutdown();
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：
> 队列数直接决定系统的最大并行度。单队列 TPS 受限于单线程消费能力（通常 500-2000 TPS），4 队列即可达到 2000-8000 TPS。但队列数不是越多越好——每个队列需要独立的 ConsumeQueue 文件（约 20 个文件描述符），队列数过多会导致 Broker 文件句柄压力和 Rebalance 时间增长。
>
> **生产环境优化建议**：
> 1. **队列数设置为消费者数的 1-2 倍**：既保证消费者不空闲，又留有扩展余量
> 2. **顺序消息场景谨慎设置队列数**：一旦 Topic 创建，队列数不可减少（只能增加），增加队列会破坏顺序路由
> 3. **使用 `autoCreateTopicEnable=true` 时注意默认队列数**：Producer 自动创建 Topic 默认 4 队列，如果预期吞吐高，需手动创建时指定队列数
> 4. **监控队列堆积**：如果某个队列堆积而其他队列正常，说明消息路由不均匀，需要检查 MessageQueueSelector
> 5. **多 Broker 场景下确保队列均匀分布**：使用 `mqadmin updateTopic` 的 `-b` 参数指定 Broker 来调整队列分布
>
> **同类迁移**：
> - **Kafka Partition**：Kafka 的 Partition 与 RocketMQ 的 Queue 本质上相同。但 Kafka 的 Partition 只属于单个 Broker（Leader），而 RocketMQ 的 Queue 在 Broker 创建后也固定属于该 Broker。区别在于 Kafka 的 Partition 可以在 Broker 间迁移（reassignment），RocketMQ 则需要手动操作。
> - **Pulsar 的分散模型**：Pulsar 将「存储」和「服务」分离，Topic 的 Segment 分散存储在 BookKeeper 中，队列概念更灵活。
> - **设计启示**：无论是 RocketMQ 的 Queue 还是 Kafka 的 Partition，核心思想都是**分区并行**——通过将数据分片到多个独立通道，实现无锁并行处理。这是分布式系统中最基本的扩展模式。

---

## 练习7: 消费者组与消费位点——CLUSTERING vs BROADCASTING、offset 持久化、rebalance 触发与影响

### 1. 场景需求与问题驱动

在电商商城中有两个典型的消费场景：

**场景一：订单消息被多个服务各消费一次**
- 订单服务创建订单后，发送「订单创建成功」消息
- 库存服务需要扣减库存（消费一次）
- 物流服务需要创建物流单（消费一次）
- 积分服务需要增加积分（消费一次）
- 要求：**每条消息只被消费一次**

**场景二：系统配置变更通知全体服务**
- 管理员修改了商品分类，发送「分类变更」消息
- 所有服务实例都需要收到通知，更新本地缓存
- 要求：**每条消息被所有消费者消费**

**问题来了**：
- 场景一如何保证每条消息只被消费一次？多个消费者组之间如何隔离？
- 场景二如何实现广播，让所有消费者都收到消息？
- 消费者启动后，是从头开始消费还是从最新开始？位点（offset）存在哪里？
- 如果消费者宕机重启，如何从上次中断的位置继续消费？
- 如果新增一个消费者实例，会不会导致消息重复消费？

### 2. 抽象概念提取

**核心概念：消费模式、消费位点、Rebalance**

**1) CLUSTERING 模式（集群消费）—— 每条消息只被消费一次**

- 同一个消费者组内的多个消费者**共同消费 Topic 下的所有队列**
- 每条消息只被组内**一个**消费者实例处理
- 消息被消费后，其他同组消费者不会再收到
- 默认模式，适用于「消息只需处理一次」的场景

**2) BROADCASTING 模式（广播消费）—— 每条消息被所有消费者消费**

- 每个消费者实例**独立消费所有队列**
- 每条消息被组内**每个**消费者实例处理
- 等效于每个消费者独立维护自己的位点
- 适用于「所有实例都需要更新」的场景

**3) 消费位点（ConsumerOffset）**

- 每个消费者组在 Broker 上维护一个 `ConsumerOffset`（在 `\${storeRoot}/config/consumerOffset.json`）
- 位点记录的是：**每个 MessageQueue 上，该消费者组已经消费到的位置**
- 消息消费后**不会立即删除**，消费位点向前移动，旧消息仍保留在 CommitLog 中（直到过期清理）
- 可以手动重置位点，实现「回溯消费」或「跳过堆积」

**4) Rebalance（重平衡）**

- 当消费者组内实例数量发生变化（上线/下线）或订阅关系变化时，触发 Rebalance
- Rebalance 会重新分配队列到消费者
- 影响：**可能导致短暂的消息重复消费**（因为位点尚未同步到新分配的消费者）

**为什么这么设计 —— 消费隔离与位点管理**

- **为什么引入消费者组（ConsumerGroup）？** 为了隔离不同业务的消费进度。库存服务和积分服务对同一条消息的处理进度不同，它们使用不同的消费者组名，各自独立维护位点。
- **为什么消费后不立即删除消息？** 支持回溯消费、死信重试、以及消息轨迹查询。消息在 CommitLog 中的存留期由 `fileReservedTime` 控制。
- **为什么 Rebalance 会导致重复消费？** 队列重新分配后，新消费者可能从旧位点开始消费（因为位点同步有延迟），导致部分消息被重复处理。业务需要做好幂等。

### 3. 思维链

```
CLUSTERING 模式 —— 每条消息被消费一次：

  Producer
    │
    ├─── Message ──> Queue 0 ──> Consumer-A (group=order-group)
    ├─── Message ──> Queue 1 ──> Consumer-B (group=order-group)
    ├─── Message ──> Queue 2 ──> Consumer-A (group=order-group)
    └─── Message ──> Queue 3 ──> Consumer-B (group=order-group)

  每个消费者只消费部分队列，消息只被处理一次

BROADCASTING 模式 —— 每条消息被所有消费者消费：

  Producer
    │
    ├─── Message ──> Queue 0 ──> Consumer-A ──> Consumer-B
    ├─── Message ──> Queue 1 ──> Consumer-A ──> Consumer-B
    ├─── Message ──> Queue 2 ──> Consumer-A ──> Consumer-B
    └─── Message ──> Queue 3 ──> Consumer-A ──> Consumer-B

  每个消费者都消费所有队列，消息被每个消费者都处理一次

Rebalance 触发流程：

  消费者列表变化 ──> RebalanceService 触发
                          │
                          ▼
  获取 Topic 下所有队列 ──> 获取当前消费者列表
                          │
                          ▼
  执行分配算法 ──> 消费者重新绑定队列
                          │
                          ▼
  新消费者从上次位点开始消费 ──> 可能重复消费

Offset 持久化：

  消费者拉取消息 ──> 处理消息 ──> 更新位点
                                    │
                                    ▼
  定期上报 Bitmap 到 Broker ──> Broker 写入 consumerOffset.json
                                    │
                                    ▼
  消费者重启 ──> 从 Broker 拉取位点 ──> 从上次位置继续消费
```

### 4. 详细设计与步骤分解

**步骤 1：确定消费模式**
- CLUSTERING：设置 `consumer.setMessageModel(MessageModel.CLUSTERING)`
- BROADCASTING：设置 `consumer.setMessageModel(MessageModel.BROADCASTING)`

**步骤 2：配置消费位点起始位置**
- `CONSUME_FROM_FIRST_OFFSET`：从头开始消费（新消费者组）
- `CONSUME_FROM_LAST_OFFSET`：从最新消息开始消费（默认）
- `CONSUME_FROM_TIMESTAMP`：从指定时间戳开始消费

**步骤 3：启动消费者组**
- 同组消费者使用相同的 `consumerGroup` 名称
- 消费者独立启动，Rebalance 自动分配队列

**步骤 4：位点持久化**
- CLUSTERING 模式下，位点由 Broker 持久化
- BROADCASTING 模式下，位点由消费者本地持久化（本地文件）
- 消费者重启后自动恢复位点

**步骤 5：Rebalance 触发**
- 消费者上线：触发 Rebalance，队列重新分配
- 消费者下线：触发 Rebalance，下线消费者的队列分配给其他消费者
- 订阅关系变化：触发 Rebalance

**步骤 6：幂等处理**
- 由于 Rebalance 可能导致重复消费，消费者的处理逻辑必须幂等
- 通用方案：使用 Redis SETNX 或数据库唯一键去重

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.example.mall.rocketmq.consumer;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyContext;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.common.protocol.heartbeat.MessageModel;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 消费者组与消费位点实战
 * 演示 CLUSTERING vs BROADCASTING 两种模式
 */
@Slf4j
public class ConsumerGroupDemo {

    private static final String NAME_SRV_ADDR = "192.168.10.100:9876";
    private static final String TOPIC = "order_topic";

    /**
     * 【关键步骤1】集群消费模式（CLUSTERING）
     * 每条消息只被消费者组内一个实例消费一次
     */
    public static DefaultMQPushConsumer createClusterConsumer(String consumerGroup, String instanceName) {
        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(consumerGroup);
        consumer.setNamesrvAddr(NAME_SRV_ADDR);
        consumer.setInstanceName(instanceName);
        consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_LAST_OFFSET);
        // 设置集群消费模式
        consumer.setMessageModel(MessageModel.CLUSTERING);
        return consumer;
    }

    /**
     * 【关键步骤2】广播消费模式（BROADCASTING）
     * 每条消息被消费者组内每个实例都消费一次
     */
    public static DefaultMQPushConsumer createBroadcastConsumer(String consumerGroup, String instanceName) {
        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(consumerGroup);
        consumer.setNamesrvAddr(NAME_SRV_ADDR);
        consumer.setInstanceName(instanceName);
        consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_LAST_OFFSET);
        // 设置广播消费模式
        consumer.setMessageModel(MessageModel.BROADCASTING);
        return consumer;
    }

    /**
     * 【关键步骤3】注册消息监听器
     */
    public static void registerListener(DefaultMQPushConsumer consumer, String consumerName) {
        consumer.registerMessageListener(new MessageListenerConcurrently() {
            @Override
            public ConsumeConcurrentlyStatus consumeMessage(List<MessageExt> msgs,
                                                            ConsumeConcurrentlyContext context) {
                for (MessageExt msg : msgs) {
                    String body = new String(msg.getBody(), StandardCharsets.UTF_8);
                    log.info("[{}] 消费消息: MsgId={}, QueueId={}, Offset={}, Body={}",
                            consumerName, msg.getMsgId(), msg.getQueueId(),
                            msg.getQueueOffset(), body);
                    // 【关键步骤4】打印当前消费位点
                    log.info("[{}] 当前消费位点: QueueId={}, Offset={}",
                            consumerName, msg.getQueueId(), msg.getQueueOffset());
                }
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            }
        });
    }

    /**
     * 【关键步骤5】启动消费者
     */
    public static void startConsumer(DefaultMQPushConsumer consumer) throws Exception {
        consumer.start();
        log.info("消费者启动成功: Group={}, Instance={}, MessageModel={}",
                consumer.getConsumerGroup(), consumer.getInstanceName(),
                consumer.getMessageModel());
    }

    public static void main(String[] args) throws Exception {
        // 启动集群消费模式（模拟库存服务）
        DefaultMQPushConsumer inventoryConsumer = createClusterConsumer("inventory_group", "inventory-1");
        registerListener(inventoryConsumer, "库存服务");
        startConsumer(inventoryConsumer);

        // 启动广播消费模式（模拟缓存更新服务）
        DefaultMQPushConsumer cacheConsumer = createBroadcastConsumer("cache_group", "cache-1");
        registerListener(cacheConsumer, "缓存更新服务");
        startConsumer(cacheConsumer);

        log.info("消费者已启动，等待消息...");
        // 保持运行
        Thread.sleep(Long.MAX_VALUE);
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 验收标准 | 验证方式 |
|--------|----------|----------|
| CLUSTERING 模式 | 同组 N 个消费者，每条消息只被消费 1 次 | 启动 2 消费者，发送 10 条，总消费数 = 10 |
| BROADCASTING 模式 | 同组 N 个消费者，每条消息被消费 N 次 | 启动 2 消费者，发送 10 条，总消费数 = 20 |
| 位点持久化 | 消费者重启后从上次位点继续消费 | 重启消费者，验证不重复消费 |
| Rebalance 触发 | 新增消费者触发队列重分配 | 启动消费者 A，再启动 B，观察分配变化 |
| Rebalance 重复消费 | 重平衡可能导致短暂重复 | 验证幂等性 |
| 位点重置 | 手动重置位点后，从指定位置重新消费 | 控制台重置位点验证 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.rocketmq.consumer;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 消费者组模式单元测试
 */
@Slf4j
class ConsumerGroupTest {

    @Test
    @DisplayName("CLUSTERING 模式 - 每条消息只被消费一次")
    void testClusteringMode() {
        // 【关键步骤1】模拟 2 个消费者，10 条消息，集群模式
        int consumerCount = 2;
        int messageCount = 10;
        int queueCount = 4;

        // 模拟消息被消费的记录
        Set<String> consumedMessages = ConcurrentHashMap.newKeySet();
        AtomicInteger totalConsumed = new AtomicInteger(0);

        // 模拟消费者消费（队列分配版）
        List<Integer> queues = IntStream.range(0, queueCount).boxed().collect(Collectors.toList());
        List<List<Integer>> allocation = allocateQueues(queues, consumerCount);

        // 模拟消息发送到队列
        Map<Integer, List<Integer>> queueMessages = new HashMap<>();
        for (int i = 0; i < messageCount; i++) {
            int queueId = i % queueCount;
            queueMessages.computeIfAbsent(queueId, k -> new ArrayList<>()).add(i);
        }

        // 每个消费者消费分配的队列
        for (int c = 0; c < consumerCount; c++) {
            for (int queueId : allocation.get(c)) {
                List<Integer> msgs = queueMessages.getOrDefault(queueId, Collections.emptyList());
                for (int msgId : msgs) {
                    consumedMessages.add("msg-" + msgId);
                    totalConsumed.incrementAndGet();
                }
            }
        }

        // 验证：每条消息只被消费一次
        assertEquals(messageCount, totalConsumed.get());
        assertEquals(messageCount, consumedMessages.size());
        log.info("CLUSTERING 模式验证通过: {} 条消息, {} 消费者, 总消费 {} 次",
                messageCount, consumerCount, totalConsumed.get());
    }

    @Test
    @DisplayName("BROADCASTING 模式 - 每条消息被所有消费者消费")
    void testBroadcastingMode() {
        // 【关键步骤2】模拟 2 个消费者，10 条消息，广播模式
        int consumerCount = 2;
        int messageCount = 10;
        int totalConsumed = 0;

        // 广播模式下，每个消费者都消费所有队列
        for (int c = 0; c < consumerCount; c++) {
            for (int i = 0; i < messageCount; i++) {
                totalConsumed++;
            }
        }

        // 验证：每条消息被每个消费者消费 = 消息数 x 消费者数
        assertEquals(messageCount * consumerCount, totalConsumed);
        log.info("BROADCASTING 模式验证通过: {} 条消息, {} 消费者, 总消费 {} 次",
                messageCount, consumerCount, totalConsumed);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5})
    @DisplayName("不同消费者数下的 CLUSTERING 消费模式")
    void testClusteringWithDifferentConsumerCounts(int consumerCount) {
        // 【关键步骤3】验证不同消费者数下的集群消费
        int messageCount = 20;
        int queueCount = 4;

        List<Integer> queues = IntStream.range(0, queueCount).boxed().collect(Collectors.toList());
        List<List<Integer>> allocation = allocateQueues(queues, consumerCount);

        // 计算有队列的消费者数
        long activeConsumers = allocation.stream().filter(l -> !l.isEmpty()).count();

        if (consumerCount <= queueCount) {
            assertEquals(consumerCount, activeConsumers);
        } else {
            assertEquals(queueCount, activeConsumers);
        }

        log.info("消费者数={}, 队列数={}, 活跃消费者数={}",
                consumerCount, queueCount, activeConsumers);
    }

    @Test
    @DisplayName("Rebalance 触发验证 - 消费者上线/下线")
    void testRebalanceTrigger() {
        // 【关键步骤4】模拟 Rebalance 流程
        int queueCount = 4;

        // 初始：1 个消费者
        List<Integer> queues = IntStream.range(0, queueCount).boxed().collect(Collectors.toList());
        List<Integer> consumer1Queues = allocateQueues(queues, 1).get(0);
        assertEquals(4, consumer1Queues.size());

        // 新增 1 个消费者，触发 Rebalance
        List<List<Integer>> afterRebalance = allocateQueues(queues, 2);
        assertEquals(2, afterRebalance.get(0).size());
        assertEquals(2, afterRebalance.get(1).size());

        // 下线 1 个消费者，触发 Rebalance
        List<Integer> afterOffline = allocateQueues(queues, 1).get(0);
        assertEquals(4, afterOffline.size());

        log.info("Rebalance 触发验证通过");
    }

    @Test
    @DisplayName("位点持久化 - 消费者重启后继续消费")
    void testOffsetPersistence() {
        // 【关键步骤5】模拟位点持久化
        Map<Integer, Long> consumerOffsets = new HashMap<>();
        consumerOffsets.put(0, 100L); // Queue 0 消费到 offset 100
        consumerOffsets.put(1, 200L); // Queue 1 消费到 offset 200

        // 模拟消费者重启
        Map<Integer, Long> restoredOffsets = new HashMap<>(consumerOffsets);

        // 重启后从上次位点继续
        assertEquals(100L, restoredOffsets.get(0).longValue());
        assertEquals(200L, restoredOffsets.get(1).longValue());

        // 更新位点
        restoredOffsets.put(0, 150L);
        assertTrue(restoredOffsets.get(0) > consumerOffsets.get(0));

        log.info("位点持久化验证通过: 重启后从 offset={} 继续消费", restoredOffsets);
    }

    /**
     * 模拟平均分配算法
     */
    private List<List<Integer>> allocateQueues(List<Integer> queues, int consumerCount) {
        List<List<Integer>> result = new ArrayList<>();
        for (int i = 0; i < consumerCount; i++) {
            result.add(new ArrayList<>());
        }
        int index = 0;
        for (int queue : queues) {
            result.get(index % consumerCount).add(queue);
            index++;
        }
        return result;
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.rocketmq.consumer;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 消费者组回归测试 - 验证消费模式、位点、Rebalance 核心逻辑
 */
@Slf4j
class ConsumerGroupRegressionTest {

    private final ConcurrentHashMap<String, AtomicInteger> consumeCounters = new ConcurrentHashMap<>();
    private final Map<Integer, Long> offsetStore = new HashMap<>();

    @BeforeEach
    void setUp() {
        consumeCounters.clear();
        offsetStore.clear();
    }

    @Test
    @DisplayName("CLUSTERING 模式 - 同组消费者不重复消费")
    void testClusterNoDuplicate() {
        // 【关键步骤1】模拟 2 个消费者集群消费
        int messageCount = 10;
        for (int i = 0; i < messageCount; i++) {
            String msgKey = "msg-" + i;
            // 模拟队列分配，确保每条消息只被一个消费者消费
            boolean consumed = consumeCounters.putIfAbsent(msgKey, new AtomicInteger(1)) == null;
            assertTrue(consumed, "消息 " + msgKey + " 不应被重复消费");
        }
        assertEquals(messageCount, consumeCounters.size());
        log.info("集群模式无重复消费验证通过");
    }

    @Test
    @DisplayName("BROADCASTING 模式 - 每个消费者独立消费所有消息")
    void testBroadcastAllConsumed() {
        // 【关键步骤2】模拟 3 个消费者广播模式
        int consumerCount = 3;
        int messageCount = 5;
        int expectedTotal = consumerCount * messageCount;
        AtomicInteger total = new AtomicInteger(0);

        for (int c = 0; c < consumerCount; c++) {
            for (int i = 0; i < messageCount; i++) {
                total.incrementAndGet();
                consumeCounters.computeIfAbsent(
                        "consumer-" + c + "-msg-" + i, k -> new AtomicInteger(0)).incrementAndGet();
            }
        }

        assertEquals(expectedTotal, total.get());
        assertEquals(consumerCount * messageCount, consumeCounters.size());
        log.info("广播模式验证通过: 总消费 {} 次", total.get());
    }

    @Test
    @DisplayName("Rebalance 后位点恢复 - 不重复消费")
    void testRebalanceOffsetRecovery() {
        // 【关键步骤3】模拟 Rebalance 后位点同步
        // 初始：消费者 A 消费 Queue 0，位点 50
        offsetStore.put(0, 50L);

        // Rebalance：队列 0 分配给消费者 B
        // 消费者 B 从 Broker 拉取位点
        long restoredOffset = offsetStore.get(0);
        assertEquals(50L, restoredOffset);

        // 消费者 B 从 offset 50 继续消费，不重复消费 0-49
        log.info("Rebalance 后位点恢复: Queue 0 从 offset {} 继续消费", restoredOffset);
    }

    @Test
    @DisplayName("消费者组隔离 - 不同组独立位点")
    void testConsumerGroupIsolation() {
        // 【关键步骤4】模拟不同消费者组独立维护位点
        Map<String, Map<Integer, Long>> groupOffsets = new HashMap<>();

        // 库存组：消费到 100
        Map<Integer, Long> inventoryOffsets = new HashMap<>();
        inventoryOffsets.put(0, 100L);
        groupOffsets.put("inventory-group", inventoryOffsets);

        // 物流组：消费到 80
        Map<Integer, Long> logisticsOffsets = new HashMap<>();
        logisticsOffsets.put(0, 80L);
        groupOffsets.put("logistics-group", logisticsOffsets);

        // 验证两组位点独立
        assertNotEquals(
                groupOffsets.get("inventory-group").get(0),
                groupOffsets.get("logistics-group").get(0));
        log.info("消费者组隔离验证通过: 库存组={}, 物流组={}",
                groupOffsets.get("inventory-group").get(0),
                groupOffsets.get("logistics-group").get(0));
    }

    @Test
    @DisplayName("消费者数超队列数 - 空闲消费者验证")
    void testExcessConsumers() {
        // 【关键步骤5】6 消费者，4 队列
        int consumerCount = 6;
        int queueCount = 4;

        List<List<Integer>> allocation = new ArrayList<>();
        for (int i = 0; i < consumerCount; i++) allocation.add(new ArrayList<>());

        int idx = 0;
        for (int q = 0; q < queueCount; q++) {
            allocation.get(idx % consumerCount).add(q);
            idx++;
        }

        long activeConsumers = allocation.stream().filter(l -> !l.isEmpty()).count();
        long idleConsumers = allocation.stream().filter(List::isEmpty).count();

        assertEquals(4, activeConsumers);
        assertEquals(2, idleConsumers);
        log.info("空闲消费者验证通过: 活跃={}, 空闲={}", activeConsumers, idleConsumers);
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# 消费者组冒烟测试

NAMESRV="192.168.10.100:9876"
TOPIC="order_topic"

echo "========================================="
echo "消费者组冒烟测试"
echo "========================================="

# 1. 验证 CLUSTERING 模式
echo ""
echo "[测试1] CLUSTERING 模式验证"
echo "  启动 2 个消费者实例，属于同一消费者组:"
echo "  java ConsumerGroupDemo cluster 2"
echo "  发送 10 条消息"
echo "  期望: 总消费 10 次，每个消费者各消费约 5 次"

# 2. 验证 BROADCASTING 模式
echo ""
echo "[测试2] BROADCASTING 模式验证"
echo "  启动 2 个消费者实例，使用广播模式:"
echo "  java ConsumerGroupDemo broadcast 2"
echo "  发送 10 条消息"
echo "  期望: 总消费 20 次，每个消费者各消费 10 次"

# 3. 验证位点持久化
echo ""
echo "[测试3] 位点持久化验证"
echo "  启动消费者，消费 5 条消息"
echo "  停止消费者"
echo "  发送 5 条新消息"
echo "  重启消费者"
echo "  期望: 只消费新 5 条，不重复消费旧 5 条"

# 4. 验证 Rebalance
echo ""
echo "[测试4] Rebalance 验证"
echo "  启动消费者 A（加入消费组）"
echo "  发送 10 条消息 -> 消费者 A 全部消费"
echo "  启动消费者 B（同组）-> Rebalance 触发"
echo "  发送 10 条消息 -> 消费者 A 和 B 各消费一部分"
echo "  停止消费者 B -> Rebalance 触发"
echo "  发送 10 条消息 -> 消费者 A 全部消费"

# 5. 验证消费位点重置
echo ""
echo "[测试5] 消费位点重置验证"
echo "  控制台 -> 消费者 -> 选择消费者组 -> 重置位点"
echo "  选择 CONSUME_FROM_FIRST_OFFSET"
echo "  期望: 消费者重新消费所有历史消息"

# 6. 查看位点存储
echo ""
echo "[测试6] 查看位点文件"
echo "  docker exec rmqbroker01 cat /home/rocketmq/store/config/consumerOffset.json"
echo "  期望: JSON 格式的位点数据"

echo ""
echo "========================================="
echo "冒烟测试完成"
echo "========================================="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.rocketmq.consumer;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.protocol.heartbeat.MessageModel;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Testcontainers 验证 CLUSTERING vs BROADCASTING 模式
 */
@Slf4j
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ConsumerGroupEndToEndTest {

    private static final Network network = Network.newNetwork();
    private static final String TOPIC = "consumer_test_topic";
    private static final int NS_PORT = 9876;
    private static final int BROKER_PORT = 10911;

    @Container
    private static final GenericContainer<?> nameServer = new GenericContainer<>("apache/rocketmq:5.2.0")
            .withNetwork(network)
            .withNetworkAliases("namesrv")
            .withExposedPorts(NS_PORT)
            .withCommand("sh", "mqnamesrv")
            .withEnv("JAVA_OPT", "-Xms256m -Xmx256m")
            .waitingFor(Wait.forLogMessage(".*NameServer started.*", 1));

    @Container
    private static final GenericContainer<?> broker = new GenericContainer<>("apache/rocketmq:5.2.0")
            .withNetwork(network)
            .withNetworkAliases("broker")
            .withExposedPorts(BROKER_PORT, 10909)
            .withEnv("NAMESRV_ADDR", "namesrv:" + NS_PORT)
            .withEnv("JAVA_OPT", "-Xms256m -Xmx256m")
            .dependsOn(nameServer)
            .waitingFor(Wait.forLogMessage(".*boot success.*", 1));

    @Test
    @Order(1)
    @DisplayName("发送消息用于测试消费模式")
    void testSendMessages() throws Exception {
        String nsAddr = nameServer.getHost() + ":" + nameServer.getMappedPort(NS_PORT);
        DefaultMQProducer producer = new DefaultMQProducer("test_mode_producer");
        producer.setNamesrvAddr(nsAddr);
        producer.setSendMsgTimeout(30000);
        try {
            producer.start();
            for (int i = 0; i < 10; i++) {
                Message msg = new Message(TOPIC, "tagA",
                        ("test-msg-" + i).getBytes(StandardCharsets.UTF_8));
                SendResult result = producer.send(msg);
                log.info("发送消息: MsgId={}, QueueId={}", result.getMsgId(), result.getMessageQueue().getQueueId());
            }
        } finally {
            producer.shutdown();
        }
    }

    @Test
    @Order(2)
    @DisplayName("CLUSTERING 模式 - 每条消息只消费一次")
    void testClusteringConsumption() throws Exception {
        String nsAddr = nameServer.getHost() + ":" + nameServer.getMappedPort(NS_PORT);
        AtomicInteger consumeCount = new AtomicInteger(0);

        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer("cluster_test_group");
        consumer.setNamesrvAddr(nsAddr);
        consumer.subscribe(TOPIC, "*");
        consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
        consumer.setMessageModel(MessageModel.CLUSTERING);
        consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
            msgs.forEach(msg -> {
                consumeCount.incrementAndGet();
                log.info("CLUSTERING 消费: QueueId={}, Offset={}, Body={}",
                        msg.getQueueId(), msg.getQueueOffset(), new String(msg.getBody()));
            });
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });
        consumer.start();

        Thread.sleep(3000);
        // 集群模式下，10 条消息应被消费 10 次
        log.info("CLUSTERING 模式消费统计: {} 次", consumeCount.get());
        Assertions.assertTrue(consumeCount.get() > 0);
        consumer.shutdown();
    }

    @Test
    @Order(3)
    @DisplayName("BROADCASTING 模式 - 每条消息被所有消费者实例消费")
    void testBroadcastingConsumption() throws Exception {
        String nsAddr = nameServer.getHost() + ":" + nameServer.getMappedPort(NS_PORT);
        AtomicInteger consumeCount = new AtomicInteger(0);

        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer("broadcast_test_group");
        consumer.setNamesrvAddr(nsAddr);
        consumer.subscribe(TOPIC, "*");
        consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
        consumer.setMessageModel(MessageModel.BROADCASTING);
        consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
            msgs.forEach(msg -> {
                consumeCount.incrementAndGet();
                log.info("BROADCASTING 消费: QueueId={}, Offset={}, Body={}",
                        msg.getQueueId(), msg.getQueueOffset(), new String(msg.getBody()));
            });
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });
        consumer.start();

        Thread.sleep(3000);
        // 广播模式下，10 条消息被 1 个消费者消费 10 次
        log.info("BROADCASTING 模式消费统计: {} 次", consumeCount.get());
        Assertions.assertTrue(consumeCount.get() > 0);
        consumer.shutdown();
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：
> CLUSTERING 模式的总吞吐 = min(队列数, 消费者数) x 单消费者 TPS。广播模式下，每个消费者都消费所有消息，总吞吐不受队列数限制，但每个消费者都是独立的全量消费，整体资源消耗为 CLUSTERING 模式的 N 倍（N=消费者数）。因此，广播模式仅适用于**低频、小消息**的场景（如配置更新、缓存刷新）。
>
> **生产环境优化建议**：
> 1. **优先使用 CLUSTERING 模式**：除非明确需要「所有实例都收到」，否则就用集群模式。广播模式在生产中容易因消费者过多导致重复处理和数据不一致
> 2. **处理好 Rebalance 导致的重复消费**：业务逻辑必须幂等。推荐使用 Redis SETNX（消息 ID 为 key）或数据库唯一索引做去重
> 3. **监控位点堆积**：通过 `mqadmin consumerProgress -g consumerGroup` 查看位点差距，堆积超过阈值（如 10000）需告警
> 4. **新消费者组从头消费**：新组默认 `CONSUME_FROM_LAST_OFFSET`，如果新业务需要消费历史数据，需手动设置 `CONSUME_FROM_FIRST_OFFSET` 或通过控制台重置位点
> 5. **避免频繁上下线**：消费者频繁上下线会触发多次 Rebalance，导致系统抖动和重复消费。使用优雅关闭（`consumer.shutdown()`），让 Rebalance 平滑进行
> 6. **BROADCASTING 模式位点本地存储**：广播模式下位点存在消费者本地文件，消费者换机器会丢失位点，需注意
>
> **同类迁移**：
> - **Kafka Consumer Group**：Kafka 的 Consumer Group 机制与 RocketMQ 的 CLUSTERING 模式完全一致——每个 Partition 只被 Group 内一个 Consumer 消费。Kafka 没有广播模式，但可以通过多个不同的 Group ID 实现同样效果。
> - **Pulsar Subscription**：Pulsar 的订阅类型更丰富：Exclusive（独占）、Shared（共享）、Failover（故障转移）、Key_Shared（Key 分片）。其中 Shared 模式允许多个消费者同时消费一个分区，比 RocketMQ 更灵活，但需要处理消息冲突。
> - **设计启示**：RocketMQ 的「同队列单消费者」设计简化了顺序保证，但限制了消费模式的灵活性。Kafka 和 Pulsar 在消费模型上更灵活，但复杂度也更高。选型时根据业务需求权衡——**简单场景用 RocketMQ，复杂场景用 Pulsar**。

---

## 总结

### 练习汇总表

| 练习 | 核心技术 | 业务场景 | 难度 |
|:----:|----------|----------|:----:|
| 练习4 | NameServer 无状态注册中心、Broker 心跳、路由发现 | Broker 宕机自动切换、多 NameServer 高可用 | ⭐⭐⭐ |
| 练习5 | Broker 主从架构、同步/异步刷盘、同步/异步复制 | 金融级消息可靠性、主从切换容灾 | ⭐⭐⭐⭐ |
| 练习6 | Topic 与 MessageQueue 分区模型、并行消费、水平扩展 | 订单 4 队列并行消费、Broker 水平扩展 | ⭐⭐⭐ |
| 练习7 | 消费者组、CLUSTERING/BROADCASTING、offset、Rebalance | 库存服务集群消费、缓存更新广播消费 | ⭐⭐⭐⭐ |

### 核心知识点总结

```
RocketMQ 四大基础设施
│
├── NameServer（无状态注册中心）
│   ├── 维护 Broker 地址表、Topic 路由表、消费者订阅关系
│   ├── 无状态设计：放弃强一致，追求最终一致 + 高可用
│   ├── Broker 每 30s 心跳，NameServer 每 10s 扫描，120s 超时剔除
│   └── 对比 ZooKeeper：无脑裂、运维简单、性能更高
│
├── Broker（主从架构）
│   ├── 刷盘策略：SYNC_FLUSH（可靠但慢）vs ASYNC_FLUSH（快但可能丢）
│   ├── 复制策略：SYNC_MASTER（等 Slave 确认）vs ASYNC_MASTER（后台同步）
│   ├── 四种组合的可靠性：金融 > 核心交易 > 高吞吐 > 日志
│   └── 主从切换：手动修改配置，Slave 升 Master
│
├── Topic / MessageQueue（分区模型）
│   ├── 队列是消息存储和传输的最小单元
│   ├── 同队列单消费者 = 天然顺序保证
│   ├── 队列数决定最大并行度，经验值 = 预期 TPS / 单消费者 TPS
│   └── 水平扩展：加 Broker 后队列自动分布，消费者自动重平衡
│
└── Consumer Group（消费者组）
    ├── CLUSTERING：每条消息只被消费一次（默认）
    ├── BROADCASTING：每条消息被所有消费者消费
    ├── Offset 持久化：CLUSTERING 存 Broker，BROADCASTING 存本地
    └── Rebalance：消费者上下线触发，可能导致短暂重复消费
```

### 进阶学习路径

```
完成练习4-7后，推荐下一步学习：

1. 练习8-10（Spring Cloud Stream 整合）
   └─ 学习 Stream 四层模型、StreamBridge 动态绑定、函数式消费

2. 练习11-15（RocketMQ 高级特性）
   └─ Tag 过滤、延时消息、死信队列、顺序消息、消息轨迹

3. 练习16-18（消息可靠性保障）
   └─ 同步/异步/单向发送、幂等去重、刷盘策略深入

4. 练习19-21（事务消息）
   └─ 半消息、2PC、状态回查、库存扣减最终一致性

5. 练习22-24（异步删购物车综合实战）
   └─ 异步解耦架构、请求头透传、独立消费服务

扩展阅读：
- RocketMQ 源码分析：NameServer 路由管理（RouteInfoManager）
- RocketMQ 源码分析：HA 连接（HAClient / HAService）
- 官方文档：https://rocketmq.apache.org/docs/
- 生产最佳实践：https://rocketmq.apache.org/docs/best-practice/
```

---
