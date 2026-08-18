# RocketMQ CLI 速查手册

> **一句话定位**：RocketMQ 是分布式消息中间件，本手册覆盖 mall-micro-cloud 中 RocketMQ 的部署、管理、排障全流程命令。
> **主要命令**：mqnamesrv / mqbroker / mqadmin / mqshutdown
> **关联项目模块**：mall-order-service、mall-pay-service、mall-consumer-service、mall-seckill-service

---

## 1. 安装部署

### 1.1 环境要求
- JDK 8+（推荐 11）
- Linux 64bit / macOS / Windows
- 内存 ≥ 4GB（推荐 8GB+）

### 1.2 下载与安装
```bash
# 下载 RocketMQ
wget https://dist.apache.org/repos/dist/release/rocketmq/5.1.0/rocketmq-all-5.1.0-bin-release.zip
unzip rocketmq-all-5.1.0-bin-release.zip
cd rocketmq-5.1.0

# 调整内存（默认 JVM 参数较大，测试环境需调小）
# 修改 runserver.sh 和 runbroker.sh
export JAVA_OPT="-Xms256m -Xmx256m"
```

### 1.3 启动 NameServer
```bash
# 启动 NameServer
nohup sh bin/mqnamesrv > namesrv.log 2>&1 &

# 验证启动（返回 namesrv 版本信息）
sh bin/mqadmin namesrv -n 127.0.0.1:9876

# 查看日志
tail -f ~/logs/rocketmqlogs/namesrv.log
```

### 1.4 启动 Broker
```bash
# 单机启动 (Broker 自动注册到 NameServer)
nohup sh bin/mqbroker -n 127.0.0.1:9876 > broker.log 2>&1 &

# 指定 Broker 名称和端口
nohup sh bin/mqbroker -n 127.0.0.1:9876 -c conf/broker.conf > broker.log 2>&1 &

# 查看 Broker 日志
tail -f ~/logs/rocketmqlogs/broker.log
```

### 1.5 Docker 部署
```bash
# 启动 NameServer
docker run -d --name rmqnamesrv \
  -p 9876:9876 \
  apache/rocketmq:5.1.0 \
  sh mqnamesrv

# 启动 Broker
docker run -d --name rmqbroker \
  --link rmqnamesrv:namesrv \
  -p 10911:10911 -p 10909:10909 \
  -e "NAMESRV_ADDR=namesrv:9876" \
  apache/rocketmq:5.1.0 \
  sh mqbroker -n namesrv:9876
```

### 1.6 Docker Compose
```yaml
version: '3.8'
services:
  namesrv:
    image: apache/rocketmq:5.1.0
    container_name: mall-namesrv
    ports:
      - "9876:9876"
    command: sh mqnamesrv
    networks:
      - rocketmq-net

  broker:
    image: apache/rocketmq:5.1.0
    container_name: mall-broker
    depends_on:
      - namesrv
    ports:
      - "10911:10911"
      - "10909:10909"
    environment:
      - NAMESRV_ADDR=namesrv:9876
    command: sh mqbroker -n namesrv:9876
    networks:
      - rocketmq-net

networks:
  rocketmq-net:
    driver: bridge
```

---

## 2. 常用命令

### 2.1 mqadmin 管理命令
```bash
# 查看集群信息
mqadmin clusterList -n 192.168.150.101:9876

# 查看集群的 Broker 状态
mqadmin brokerStatus -n 192.168.150.101:9876 -b 192.168.150.101:10911

# 查看 Topic 列表
mqadmin topicList -n 192.168.150.101:9876

# 创建 Topic
mqadmin updateTopic -n 192.168.150.101:9876 \
  -b 192.168.150.101:10911 -t order-topic -p 8

# 删除 Topic
mqadmin deleteTopic -n 192.168.150.101:9876 -t order-topic

# 查看 Topic 信息
mqadmin topicStatus -n 192.168.150.101:9876 -t order-topic

# 查看 Topic 路由
mqadmin topicRoute -n 192.168.150.101:9876 -t order-topic

# 查看消费组列表
mqadmin consumerGroupList -n 192.168.150.101:9876

# 查看消费进度
mqadmin consumerProgress -n 192.168.150.101:9876 -g order-consumer-group

# 查看消费状态
mqadmin consumerStatus -n 192.168.150.101:9876 -g order-consumer-group

# 查看生产者状态
mqadmin producerConnection -n 192.168.150.101:9876 -g order-producer-group -t order-topic

# 重置消费位点
mqadmin resetOffsetByTime -n 192.168.150.101:9876 \
  -g order-consumer-group -t order-topic -s $(date +%s)

# 查看消息轨迹
mqadmin queryMsgByKey -n 192.168.150.101:9876 -t order-topic -k <msgKey>

# 按消息 ID 查询
mqadmin queryMsgById -n 192.168.150.101:9876 -i <msgId>
```

### 2.2 消息发送测试
```bash
# 发送测试消息
mqadmin sendMessage -n 192.168.150.101:9876 \
  -t order-topic -p "hello rocketmq" \
  -k "msg-key-001" -c "tag-a"

# 发送延时消息（delayLevel 3 表示 10 秒）
mqadmin sendMessage -n 192.168.150.101:9876 \
  -t order-topic -p "delay msg" -d 3
```

### 2.3 消息消费测试
```bash
# 启动一个临时消费者测试消息
mqadmin consumeMessage -n 192.168.150.101:9876 \
  -t order-topic -g test-consumer-group -c 1
```

### 2.4 停止服务
```bash
# 停止 Broker
sh bin/mqshutdown broker

# 停止 NameServer
sh bin/mqshutdown namesrv
```

---

## 3. 参数速查表

### 3.1 mqbroker 启动参数
| 参数 | 说明 | 默认值 |
|------|------|--------|
| -n | NameServer 地址 | 127.0.0.1:9876 |
| -c | 配置文件路径 | conf/broker.conf |
| -p | 端口 | 10911 |
| -h | 帮助 | - |

### 3.2 broker.conf 核心配置
| 配置 | 说明 | 推荐值 |
|------|------|--------|
| brokerClusterName | 集群名称 | DefaultCluster |
| brokerName | Broker 名称 | broker-a |
| brokerId | 0 主 1 从 | 0 |
| storePathRootDir | 存储根目录 | /home/rocketmq/store |
| autoCreateTopicEnable | 自动创建 Topic | true（生产 false）|
| flushDiskType | 刷盘方式 | ASYNC_FLUSH / SYNC_FLUSH |
| brokerRole | 主从角色 | SYNC_MASTER / ASYNC_MASTER |
| deleteWhen | 过期文件删除时间 | 04 |
| fileReservedTime | 文件保留时间 | 48（小时）|
| maxMessageSize | 最大消息大小 | 4194304 |

### 3.3 mqadmin 通用参数
| 参数 | 说明 |
|------|------|
| -n | NameServer 地址 |
| -b | Broker 地址 |
| -g | 消费组名称 |
| -t | Topic 名称 |
| -p | 消息内容 |
| -s | 时间戳（秒）|
| -k | 消息 Key |
| -c | Tag 或数量 |

---

## 4. 故障排查

### 4.1 常见错误
```bash
# Broker 启动失败：端口被占用
lsof -i:10911
netstat -tulnp | grep 10911

# 消息发送失败：No route info of this topic
# 原因：Topic 未创建且 autoCreateTopicEnable=false
mqadmin updateTopic -n 192.168.150.101:9876 -t order-topic -p 8

# 消费不进度的消息：消费组不存在
# 重新创建消费组并重置位点
mqadmin resetOffsetByTime -n 192.168.150.101:9876 \
  -g order-consumer-group -t order-topic -s 0
```

### 4.2 诊断命令
```bash
# 查看集群整体状态
mqadmin clusterList -n 192.168.150.101:9876

# 查看 Broker 运行时状态
mqadmin brokerStatus -n 192.168.150.101:9876 -b 192.168.150.101:10911
# 关注指标：
# - commitLogDiffTotalSize（积压量）
# - putTps / getTps（吞吐）
# - msgPutTotalTodayNow / msgGetTotalTodayNow

# 查看 Topic 消费进度
mqadmin consumerProgress -n 192.168.150.101:9876 -g order-consumer-group
# Diff 列 = Broker 最大 offset - 消费 offset，即积压量

# 查看线程状态
mqadmin consumerStatus -n 192.168.150.101:9876 -g order-consumer-group
```

### 4.3 日志分析
```bash
# Broker 日志
tail -f ~/logs/rocketmqlogs/broker.log
# NameServer 日志
tail -f ~/logs/rocketmqlogs/namesrv.log
# 消费进度日志
tail -f ~/logs/rocketmqlogs/consumer.log
# 消息轨迹日志
tail -f ~/logs/rocketmqlogs/error.log
```

### 4.4 常见问题排查表
| 问题 | 排查方向 | 解决 |
|------|---------|------|
| 消息积压 | consumerProgress 看 Diff | 扩容 consumer、重置位点 |
| 消息丢失 | 检查刷盘/复制配置 | SYNC_FLUSH + SYNC_MASTER |
| 重复消费 | 网络重试 | 消费端幂等 |
| 顺序乱 | 消费模式 | 顺序消费模式 |
| 延迟高 | brokerStatus 看队列 | 增加 Topic 队列数 |

---

## 5. 运维脚本

### 5.1 健康检查脚本
```bash
#!/bin/bash
# rocketmq-healthcheck.sh
NAMESRV="192.168.150.101:9876"

# 检查 NameServer
if mqadmin clusterList -n $NAMESRV > /dev/null 2>&1; then
  echo "NameServer OK"
else
  echo "NameServer DOWN"
  exit 1
fi

# 检查 Broker 状态
mqadmin brokerStatus -n $NAMESRV -b 192.168.150.101:10911 | grep "putTps"
echo "RocketMQ health check completed"
```

### 5.2 积压监控脚本
```bash
#!/bin/bash
# rocketmq-backlog-monitor.sh
NAMESRV="192.168.150.101:9876"
GROUP="order-consumer-group"
TOPIC="order-topic"

# 获取消费进度
OUTPUT=$(mqadmin consumerProgress -n $NAMESRV -g $GROUP | grep "$TOPIC")
echo "== 消费进度 =="
echo "$OUTPUT"

# 提取 Diff（积压量）
DIFF=$(echo "$OUTPUT" | awk '{print $NF}')
echo "当前积压: $DIFF 条"

# 告警阈值
if [ "$DIFF" -gt 100000 ]; then
  echo "WARNING: 消息积压超过 10 万条!"
fi
```

### 5.3 备份与清理脚本
```bash
#!/bin/bash
# rocketmq-cleanup.sh
# 清理超过保留期的日志文件（默认 48h）
find ~/logs/rocketmqlogs -name "*.log.*" -mtime +2 -delete

# 清理 store 目录过期文件
# Broker 配置 fileReservedTime=48 会自动清理
echo "RocketMQ cleanup completed"
```

---

## 6. 参考链接

- [RocketMQ 官方文档](https://rocketmq.apache.org/docs/)
- [RocketMQ mqadmin 命令详解](https://rocketmq.apache.org/docs/4.x/operator/02CLI/)
- [Spring Cloud Stream](https://docs.spring.io/spring-cloud-stream/docs/current/reference/html/)