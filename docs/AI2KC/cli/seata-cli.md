# Seata CLI 速查手册

> **一句话定位**：Seata 是分布式事务解决方案，本手册覆盖 mall-micro-cloud 中 Seata Server 的部署、配置、排障全流程命令。
> **主要命令**：seata-server.sh / seata-server.bat
> **关联项目模块**：mall-order-service、mall-product-service、mall-pay-service

---

## 1. 安装部署

### 1.1 环境要求
- JDK 8+（推荐 11）
- 支持数据库：MySQL / PostgreSQL / Oracle
- 注册中心：Nacos / Eureka / Consul / ZooKeeper / etcd

### 1.2 下载与启动
```bash
# 下载 Seata Server
wget https://github.com/seata/seata/releases/download/v2.0.0/seata-server-2.0.0.tar.gz
tar -xzf seata-server-2.0.0.tar.gz
cd seata-2.0.0

# 启动（默认 8091 端口）
./bin/seata-server.sh -p 8091 -h 192.168.150.101 -m file

# 指定 Nacos 注册中心
./bin/seata-server.sh -p 8091 -h 192.168.150.101 -m nacos
```

### 1.3 Docker 部署
```bash
docker run -d --name seata-server \
  -p 8091:8091 \
  -p 7091:7091 \
  -e SEATA_IP=192.168.150.101 \
  -e SEATA_PORT=8091 \
  -v seata-config:/seata-server/resources \
  seataio/seata-server:2.0.0
```

### 1.4 Docker Compose
```yaml
version: '3.8'
services:
  seata-server:
    image: seataio/seata-server:2.0.0
    container_name: mall-seata-server
    ports:
      - "8091:8091"
      - "7091:7091"
    environment:
      - SEATA_IP=192.168.150.101
      - SEATA_PORT=8091
      - SEATA_CONFIG_NAME=file:/root/seata-config/registry
    volumes:
      - ./seata-config:/root/seata-config
    restart: always
```

---

## 2. 常用命令

### 2.1 启动/停止
```bash
# 启动
./bin/seata-server.sh -p 8091 -h 192.168.150.101

# 后台启动
nohup ./bin/seata-server.sh -p 8091 -h 192.168.150.101 > seata.log 2>&1 &

# 停止
ps -ef | grep seata
kill -9 <pid>
```

### 2.2 连接参数
```bash
# 端口说明
# 8091: RPC 通信端口（业务服务连接）
# 7091: HTTP 管理端口（控制台）

# 启动参数
# -p: 端口
# -h: 绑定 IP
# -m: 存储模式（file / db / nacos）
# -n: 节点 ID（集群模式）
```

---

## 3. 参数速查表

### 3.1 file.conf 核心配置
| 参数 | 说明 | 默认值 |
|------|------|--------|
| store.mode | 存储模式 | file |
| store.db.driverClassName | 数据库驱动 | com.mysql.cj.jdbc.Driver |
| store.db.url | 数据库 URL | jdbc:mysql://... |
| store.db.user | 数据库用户 | root |
| store.db.password | 数据库密码 | |
| store.db.minConn | 最小连接数 | 5 |
| store.db.maxConn | 最大连接数 | 30 |

### 3.2 registry.conf 核心配置
| 参数 | 说明 | 推荐值 |
|------|------|--------|
| registry.type | 注册中心类型 | nacos |
| registry.nacos.application | 应用名 | seata-server |
| registry.nacos.serverAddr | Nacos 地址 | 192.168.150.101:8848 |
| config.type | 配置中心类型 | nacos |
| config.nacos.serverAddr | Nacos 地址 | 192.168.150.101:8848 |

---

## 4. 故障排查

### 4.1 日志查看
```bash
# 服务端日志
tail -f ~/logs/seata/seata-server.2026-08-12.log
# 客户端日志
tail -f logs/seata/order-service.log
```

### 4.2 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 连接失败 | telnet 192.168.150.101 8091 | 检查防火墙、端口 |
| 全局事务超时 | 查看日志 timeout | 增加 timeoutMills |
| undo_log 找不到 | 检查表是否存在 | 创建 undo_log 表 |
| 回滚失败 | 查看前后镜像 | 检查表主键和字段 |

---

## 5. 参考链接

- [Seata 官方文档](https://seata.apache.org/docs/)
- [Seata 部署指南](https://seata.apache.org/docs/ops/deploy-guide-beginner/)