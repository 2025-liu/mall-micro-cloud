# Nacos CLI 速查手册

> **一句话定位**：Nacos 是服务发现和配置管理平台，本手册覆盖 mall-micro-cloud 中 Nacos 的部署、管理、排障全流程命令。
> **主要命令**：startup.sh / startup.cmd / curl Nacos OpenAPI
> **关联项目模块**：所有微服务模块

---

## 1. 安装部署

### 1.1 环境要求
- JDK 8+（推荐 11）
- 内存 ≥ 2GB（推荐 4GB+）
- MySQL 5.7+（集群模式需要）

### 1.2 单机部署
```bash
# 下载
wget https://github.com/alibaba/nacos/releases/download/2.2.3/nacos-server-2.2.3.tar.gz
tar -xzf nacos-server-2.2.3.tar.gz
cd nacos/bin

# Linux 启动（单机模式）
sh startup.sh -m standalone

# Windows 启动
startup.cmd -m standalone

# 查看日志
tail -f ../logs/nacos.log
```

### 1.3 Docker 部署
```bash
# 单机模式
docker run -d --name nacos \
  -p 8848:8848 \
  -p 9848:9848 \
  -e MODE=standalone \
  -e JVM_XMS=256m \
  -e JVM_XMX=512m \
  nacos/nacos-server:2.2.3
```

### 1.4 Docker Compose（集群模式）
```yaml
version: '3.8'
services:
  nacos1:
    image: nacos/nacos-server:2.2.3
    container_name: nacos-1
    ports:
      - "8848:8848"
    environment:
      - MODE=cluster
      - NACOS_SERVERS=nacos1:8848 nacos2:8848 nacos3:8848
      - MYSQL_SERVICE_HOST=mysql
      - MYSQL_SERVICE_DB_NAME=nacos_config
    volumes:
      - nacos-data1:/home/nacos/data
    networks:
      - nacos-net

  nacos2: &nacos-cluster
    image: nacos/nacos-server:2.2.3
    ports: ["8849:8848"]
    environment: &nacos-env
      - MODE=cluster
      - NACOS_SERVERS=nacos1:8848 nacos2:8848 nacos3:8848
      - MYSQL_SERVICE_HOST=mysql
      - MYSQL_SERVICE_DB_NAME=nacos_config
    volumes: ["nacos-data2:/home/nacos/data"]
    networks: ["nacos-net"]

  nacos3:
    <<: *nacos-cluster
    ports: ["8850:8848"]
    volumes: ["nacos-data3:/home/nacos/data"]

networks:
  nacos-net:
volumes:
  nacos-data1: nacos-data2: nacos-data3:
```

---

## 2. 常用命令

### 2.1 启动/停止
```bash
# Linux 启动
sh startup.sh -m standalone        # 单机
sh startup.sh                       # 集群
sh startup.sh -m cluster            # 集群

# 停止
sh shutdown.sh

# 查看状态
ps -ef | grep nacos
```

### 2.2 服务注册与发现 API
```bash
# 注册服务
curl -X POST "http://192.168.150.101:8848/nacos/v1/ns/instance" \
  -d "serviceName=order-service&ip=192.168.1.10&port=8082"

# 注销服务
curl -X DELETE "http://192.168.150.101:8848/nacos/v1/ns/instance" \
  -d "serviceName=order-service&ip=192.168.1.10&port=8082"

# 获取服务列表
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/service/list"

# 获取服务实例
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=order-service"
```

### 2.3 配置管理 API
```bash
# 发布配置
curl -X POST "http://192.168.150.101:8848/nacos/v1/cs/configs" \
  -d "dataId=mall-order-service-dev.yaml&group=DEFAULT_GROUP&content=server:\n  port: 8082"

# 获取配置
curl -X GET "http://192.168.150.101:8848/nacos/v1/cs/configs?dataId=mall-order-service-dev.yaml&group=DEFAULT_GROUP"

# 删除配置
curl -X DELETE "http://192.168.150.101:8848/nacos/v1/cs/configs?dataId=mall-order-service-dev.yaml&group=DEFAULT_GROUP"

# 监听配置
curl -X POST "http://192.168.150.101:8848/nacos/v1/cs/configs/listener" \
  -d "Listening-Configs=mall-order-service-dev.yaml%02DEFAULT_GROUP%02md5hash%01"
```

### 2.4 命名空间管理
```bash
# 创建命名空间
curl -X POST "http://192.168.150.101:8848/nacos/v1/console/namespaces" \
  -d "customNamespaceId=dev&namespaceName=development"

# 查看命名空间列表
curl -X GET "http://192.168.150.101:8848/nacos/v1/console/namespaces"
```

---

## 3. 参数速查表

### 3.1 启动参数
| 参数 | 说明 | 默认值 |
|------|------|--------|
| MODE | 启动模式 | standalone |
| JVM_XMS | 初始堆内存 | 1g |
| JVM_XMX | 最大堆内存 | 1g |
| NACOS_SERVERS | 集群节点列表 | - |
| MYSQL_SERVICE_HOST | MySQL 地址 | - |
| MYSQL_SERVICE_DB_NAME | 数据库名 | nacos_config |

### 3.2 核心端口
| 端口 | 说明 |
|------|------|
| 8848 | HTTP 主端口（Web 控制台 + API）|
| 9848 | gRPC 服务端端口 |
| 9849 | gRPC 客户端端口 |

---

## 4. 故障排查

### 4.1 健康检查
```bash
# 健康检查 API
curl http://192.168.150.101:8848/nacos/v1/ns/operator/health
# 返回：{"status":"UP","msg":"healthy"}

# 查看集群节点
curl http://192.168.150.101:8848/nacos/v1/ns/operator/servers
```

### 4.2 日志分析
```bash
# Nacos 主日志
tail -f ../logs/nacos.log
# 访问日志
tail -f ../logs/access_log.yyyy-MM-dd.log
# 客户端日志
tail -f ../logs/nacos-client.log
```

### 4.3 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 启动失败 8848 端口占用 | netstat -tulnp | grep 8848 | 改端口或 kill 进程 |
| 数据库连接失败 | 检查 MySQL 和 nacos 库 | 初始化 nacos 数据库脚本 |
| 集群节点未同步 | 检查 NACOS_SERVERS 地址 | 节点间网络互通 |
| 配置不刷新 | 检查 MD5 是否变化 | 重启客户端或强制刷新 |

---

## 5. 参考链接

- [Nacos 官方文档](https://nacos.io/zh-cn/docs/)
- [Nacos OpenAPI](https://nacos.io/zh-cn/docs/open-api.html)