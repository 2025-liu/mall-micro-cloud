# Redis CLI 速查手册

> **一句话定位**：Redis 是高性能键值缓存系统，本手册覆盖 mall-micro-cloud 项目中 Redis 的安装、配置、运维全流程命令。
> **主要命令**：redis-cli / redis-server / redis-sentinel / redis-benchmark
> **关联项目模块**：mall-cart-service、mall-common、mall-seckill-service

---

## 1. 安装部署

### 1.1 Linux 安装
```bash
# Ubuntu/Debian
sudo apt-get update
sudo apt-get install redis-server

# CentOS/RHEL
sudo yum install epel-release
sudo yum install redis

# 源码编译安装
wget https://download.redis.io/releases/redis-5.0.14.tar.gz
tar xzf redis-5.0.14.tar.gz
cd redis-5.0.14
make && make install
```

### 1.2 Docker 部署
```bash
docker run -d --name redis \
  -p 6379:6379 \
  -v redis-data:/data \
  redis:5.0.14 \
  redis-server --appendonly yes
```

### 1.3 Docker Compose
```yaml
version: '3.8'
services:
  redis:
    image: redis:5.0.14
    container_name: mall-redis
    ports:
      - "6379:6379"
    volumes:
      - redis-data:/data
      - ./redis.conf:/usr/local/etc/redis/redis.conf
    command: redis-server /usr/local/etc/redis/redis.conf
    restart: always
    networks:
      - mall-net
volumes:
  redis-data:
networks:
  mall-net:
    driver: bridge
```

---

## 2. 常用命令

### 2.1 启动/停止
```bash
# 启动
redis-server /path/to/redis.conf

# 停止
redis-cli shutdown
redis-cli SHUTDOWN SAVE   # 安全停止
redis-cli SHUTDOWN NOSAVE # 强制停止
```

### 2.2 客户端连接
```bash
redis-cli
redis-cli -h 192.168.150.101 -p 6379
redis-cli -h 192.168.150.101 -p 6379 -a yourpassword
redis-cli -n 0
SELECT 1
```

### 2.3 键操作
```bash
SET user:name "张三" EX 3600
GET user:name
EXPIRE user:token 3600
TTL user:token
DEL user:token
EXISTS user:name
KEYS user:*
SCAN 0 MATCH user:* COUNT 100
TYPE user:name
RENAME user:name user:username
```

### 2.4 字符串操作
```bash
MSET key1 value1 key2 value2
MGET key1 key2
INCR counter
INCRBY counter 10
DECR counter
STRLEN key
APPEND key "suffix"
```

### 2.5 Hash 操作
```bash
HSET cart:1001 sku:1001 2
HMSET user:1001 name "张三" age 25
HGET cart:1001 sku:1001
HGETALL cart:1001
HKEYS cart:1001
HVALS cart:1001
HINCRBY cart:1001 sku:1001 1
HDEL cart:1001 sku:1002
HLEN cart:1001
HEXISTS cart:1001 sku:1001
```

### 2.6 列表操作
```bash
LPUSH queue task1
RPUSH queue task2
LPOP queue
RPOP queue
BLPOP queue 0    # 阻塞弹出，0 无限等待
BRPOP queue 30   # 超时 30s
LRANGE queue 0 -1
LLEN queue
```

### 2.7 集合操作
```bash
SADD tags:product java redis spring
SREM tags:product redis
SMEMBERS tags:product
SISMEMBER tags:product java
SCARD tags:product
SINTER set1 set2
SUNION set1 set2
SDIFF set1 set2
```

### 2.8 有序集合
```bash
ZADD leaderboard 100 "user1" 200 "user2"
ZRANGE leaderboard 0 -1 WITHSCORES
ZREVRANGE leaderboard 0 2 WITHSCORES
ZRANK leaderboard user1
ZSCORE leaderboard user1
ZREM leaderboard user1
ZCARD leaderboard
```

### 2.9 持久化
```bash
SAVE        # 同步 RDB
BGSAVE      # 异步 RDB
LASTSAVE    # 上次成功快照时间
BGREWRITEAOF # AOF 重写
INFO persistence
```

### 2.10 集群管理
```bash
# 创建集群
redis-cli --cluster create 192.168.1.1:6379 192.168.1.2:6379 \
  192.168.1.3:6379 --cluster-replicas 1
# 检查集群
redis-cli --cluster check 192.168.150.101:6379
# 集群信息
redis-cli -c CLUSTER INFO
redis-cli -c CLUSTER NODES
redis-cli -c CLUSTER SLOTS
# 重新分片
redis-cli --cluster rebalance host:6379
```

---

## 3. 参数速查表

### 3.1 redis.conf 核心参数
| 参数 | 说明 | 默认值 | 生产建议 |
|------|------|--------|---------|
| daemonize | 后台运行 | no | yes |
| port | 端口 | 6379 | 6379 |
| bind | 绑定地址 | 127.0.0.1 | 0.0.0.0 |
| requirepass | 密码 | (空) | 复杂密码 |
| timeout | 连接超时(秒) | 0 | 300 |
| loglevel | 日志级别 | notice | notice |
| maxclients | 最大连接数 | 10000 | 50000 |
| maxmemory | 最大内存 | 0(不限) | 80% 物理内存 |
| maxmemory-policy | 淘汰策略 | noeviction | allkeys-lru |
| appendonly | 启用 AOF | no | yes |
| appendfsync | AOF 同步策略 | everysec | everysec |

### 3.2 redis-cli 参数
| 参数 | 说明 | 示例 |
|------|------|------|
| -h | 主机地址 | redis-cli -h 192.168.150.101 |
| -p | 端口 | redis-cli -p 6380 |
| -a | 密码 | redis-cli -a yourpass |
| -n | 数据库 | redis-cli -n 1 |
| --raw | 原始输出 | redis-cli --raw get key |
| --stat | 实时统计 | redis-cli --stat |
| --bigkeys | 扫描大 key | redis-cli --bigkeys |
| --latency | 延迟测试 | redis-cli --latency -h remote |
| --eval | 执行 Lua | redis-cli --eval script.lua |

---

## 4. 故障排查

### 4.1 常见错误
```bash
# 连接被拒：检查是否运行
ps -ef | grep redis
redis-cli ping

# 需要认证
redis-cli -a yourpassword

# RDB 写入失败（磁盘空间）
redis-cli CONFIG SET stop-writes-on-bgsave-error no

# 内存超限
redis-cli CONFIG SET maxmemory 2gb
redis-cli CONFIG SET maxmemory-policy allkeys-lru
```

### 4.2 诊断命令
```bash
redis-cli PING                  # 存活检查
redis-cli INFO memory           # 内存使用
redis-cli INFO replication      # 复制状态
redis-cli INFO cpu              # CPU 使用
redis-cli INFO commandstats     # 命令统计
redis-cli --latency             # 延迟测试
redis-cli MONITOR               # 实时监控（慎用）
```

### 4.3 日志分析
```bash
tail -f /var/log/redis/redis-server.log
redis-cli SLOWLOG GET 50
redis-cli CONFIG SET slowlog-log-slower-than 10000
```

---

## 5. 运维脚本

### 5.1 健康检查
```bash
#!/bin/bash
# redis-healthcheck.sh
REDIS_HOST="192.168.150.101"
REDIS_PORT="6379"
PONG=$(redis-cli -h $REDIS_HOST -p $REDIS_PORT PING)
if [ "$PONG" = "PONG" ]; then
  echo "Redis is healthy"; exit 0
else
  echo "Redis is unhealthy"; exit 1
fi
```

### 5.2 备份恢复
```bash
#!/bin/bash
# redis-backup.sh
BACKUP_DIR="/backup/redis"
DATE=$(date +%Y%m%d_%H%M%S)
redis-cli BGSAVE
sleep 5
cp /var/lib/redis/dump.rdb $BACKUP_DIR/dump_$DATE.rdb
# 保留最近 7 天
find $BACKUP_DIR -name "dump_*.rdb" -mtime +7 -delete
```

### 5.3 监控指标
```bash
#!/bin/bash
# redis-monitor.sh
INFO=$(redis-cli -h 192.168.150.101 INFO)
USED_MEMORY=$(echo "$INFO" | grep "used_memory_human" | cut -d: -f2)
CONNECTED_CLIENTS=$(echo "$INFO" | grep "connected_clients" | cut -d: -f2)
TOTAL_KEYS=$(redis-cli DBSIZE)
echo "Memory: $USED_MEMORY | Clients: $CONNECTED_CLIENTS | Keys: $TOTAL_KEYS"
```

---

## 6. 参考链接

- [Redis 官方文档](https://redis.io/docs/)
- [Redis 命令参考](https://redis.io/commands/)
- [Spring Data Redis](https://docs.spring.io/spring-data/redis/docs/current/reference/html/)