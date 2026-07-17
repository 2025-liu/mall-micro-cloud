# Docker 容器化部署指南

> **面向读者**：需要将微服务部署到生产环境的开发者。
>
> **阅读建议**：先看 §1 基础概念，再看 §2 Dockerfile 实战，再学 §3 Docker Compose 编排，最后用 §4 实战案例做整体部署。

---

## 1. 基础概念

### 1.1 Docker 核心组成

```
Docker 架构
├── Dockerfile        → 镜像构建脚本
├── Image（镜像）      → 容器模板
├── Container（容器）   → 运行实例
├── Volume（卷）       → 数据持久化
├── Network（网络）     → 容器间通信
├── Compose（编排）     → 多容器管理
└── Registry（仓库）    → 镜像存储（Docker Hub/Harbor）
```

### 1.2 Dockerfile 核心指令

| 指令 | 说明 | 示例 |
|------|------|------|
| `FROM` | 基础镜像 | `FROM openjdk:8-jdk-alpine` |
| `WORKDIR` | 工作目录 | `WORKDIR /app` |
| `COPY` | 复制文件 | `COPY target/*.jar app.jar` |
| `RUN` | 构建时执行命令 | `RUN apk add --no-cache curl` |
| `EXPOSE` | 声明端口 | `EXPOSE 8080` |
| `CMD` | 容器启动命令 | `CMD ["java", "-jar", "app.jar"]` |
| `ENTRYPOINT` | 容器入口点 | `ENTRYPOINT ["java"]` |
| `ENV` | 环境变量 | `ENV TZ=Asia/Shanghai` |
| `VOLUME` | 挂载卷 | `VOLUME /tmp` |
| `ARG` | 构建参数 | `ARG JAR_FILE=target/*.jar` |

### 1.3 CMD vs ENTRYPOINT 区别

| 维度 | CMD | ENTRYPOINT |
|------|-----|------------|
| **用途** | 默认命令 | 固定入口 |
| **可覆盖** | `docker run` 可覆盖 | `docker run` 追加参数 |
| **组合使用** | CMD 给 ENTRYPOINT 传默认参数 | ENTRYPOINT 定义固定入口 |

```dockerfile
# 组合使用
ENTRYPOINT ["java"]
CMD ["-jar", "app.jar"]
# docker run <image> → java -jar app.jar
# docker run <image> -Xmx512m -jar app.jar → java -Xmx512m -jar app.jar
```

---

## 2. Dockerfile 实战

### 2.1 基础版 Dockerfile

```dockerfile
FROM openjdk:8-jdk-alpine
WORKDIR /app
COPY target/mall-user-service-1.0-SNAPSHOT.jar app.jar
EXPOSE 9002
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### 2.2 多阶段构建版（推荐）

**目的**：减小镜像体积、分离构建与运行环境

```dockerfile
# 阶段1：构建阶段
FROM maven:3.6.3-openjdk-8 AS builder
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn clean package -DskipTests

# 阶段2：运行阶段
FROM openjdk:8-jre-alpine
WORKDIR /app
COPY --from=builder /build/target/*.jar app.jar
EXPOSE 9002
ENTRYPOINT ["java", "-jar", "app.jar"]
```

**优势**：
- 最终镜像只包含 JRE + JAR，体积小
- 构建环境不进入生产镜像

### 2.3 生产级 Dockerfile

```dockerfile
FROM openjdk:8-jre-alpine

# 设置时区
RUN apk add --no-cache tzdata && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone && \
    apk del tzdata

# 创建非 root 用户
RUN addgroup -g 1000 appgroup && \
    adduser -u 1000 -G appgroup -D appuser

WORKDIR /app

# 复制 JAR
COPY target/mall-user-service-1.0-SNAPSHOT.jar app.jar

# 修改文件权限
RUN chown -R appuser:appgroup /app

# 切换到非 root 用户
USER appuser

# 健康检查
HEALTHCHECK --interval=30s --timeout=5s --retries=3 \
    CMD wget --no-verbose --tries=1 --spider http://localhost:9002/actuator/health || exit 1

EXPOSE 9002

# JVM 参数优化
ENTRYPOINT ["java", \
    "-Xms256m", \
    "-Xmx512m", \
    "-XX:+UseG1GC", \
    "-XX:MaxGCPauseMillis=200", \
    "-Djava.security.egd=file:/dev/./urandom", \
    "-jar", "app.jar"]
```

---

## 3. Docker Compose 编排

### 3.1 微服务 Compose 编排

```yaml
version: '3.8'

services:
  # Nacos 注册中心 + 配置中心
  nacos:
    image: nacos/nacos-server:2.2.0
    container_name: nacos
    environment:
      - MODE=standalone
      - PREFER_HOST_MODE=hostname
      - SPRING_DATASOURCE_PLATFORM=mysql
      - MYSQL_SERVICE_HOST=mysql
      - MYSQL_SERVICE_PORT=3306
      - MYSQL_SERVICE_DB_NAME=nacos
      - MYSQL_SERVICE_USER=root
      - MYSQL_SERVICE_PASSWORD=root123
    ports:
      - "8848:8848"
      - "9848:9848"
    networks:
      - mall-network
    depends_on:
      - mysql

  # MySQL 数据库
  mysql:
    image: mysql:8.0
    container_name: mysql
    environment:
      - MYSQL_ROOT_PASSWORD=root123
      - MYSQL_DATABASE=nacos
    ports:
      - "3306:3306"
    volumes:
      - mysql-data:/var/lib/mysql
      - ./sql:/docker-entrypoint-initdb.d  # 初始化 SQL 脚本
    networks:
      - mall-network

  # Redis 缓存
  redis:
    image: redis:7-alpine
    container_name: redis
    ports:
      - "6379:6379"
    volumes:
      - redis-data:/data
    networks:
      - mall-network
    command: redis-server --appendonly yes

  # Gateway 网关
  gateway:
    build:
      context: ./mall-gateway
      dockerfile: Dockerfile
    container_name: gateway
    ports:
      - "8080:8080"
    environment:
      - SPRING_PROFILES_ACTIVE=dev
      - NACOS_SERVER_ADDR=nacos:8848
    networks:
      - mall-network
    depends_on:
      - nacos

  # 用户服务
  user-service:
    build:
      context: ./mall-services/mall-user-service
      dockerfile: Dockerfile
    container_name: user-service
    ports:
      - "9002:9002"
    environment:
      - SPRING_PROFILES_ACTIVE=dev
      - NACOS_SERVER_ADDR=nacos:8848
      - DB_HOST=mysql
      - DB_PORT=3306
    networks:
      - mall-network
    depends_on:
      - nacos
      - mysql

  # 商品服务
  product-service:
    build:
      context: ./mall-services/mall-product-service
      dockerfile: Dockerfile
    container_name: product-service
    ports:
      - "9003:9003"
    environment:
      - SPRING_PROFILES_ACTIVE=dev
      - NACOS_SERVER_ADDR=nacos:8848
      - DB_HOST=mysql
      - DB_PORT=3306
    networks:
      - mall-network
    depends_on:
      - nacos
      - mysql

  # 订单服务
  order-service:
    build:
      context: ./mall-services/mall-order-service
      dockerfile: Dockerfile
    container_name: order-service
    ports:
      - "9004:9004"
    environment:
      - SPRING_PROFILES_ACTIVE=dev
      - NACOS_SERVER_ADDR=nacos:8848
      - DB_HOST=mysql
      - DB_PORT=3306
    networks:
      - mall-network
    depends_on:
      - nacos
      - mysql

networks:
  mall-network:
    driver: bridge

volumes:
  mysql-data:
  redis-data:
```

### 3.2 Compose 常用命令

```bash
# 启动所有服务
docker-compose up -d

# 启动指定服务
docker-compose up -d user-service

# 查看服务状态
docker-compose ps

# 查看日志
docker-compose logs -f user-service

# 重新构建并启动
docker-compose up -d --build

# 停止所有服务
docker-compose down

# 停止并删除卷
docker-compose down -v
```

---

## 4. 实战案例：mall-micro-cloud 完整部署

### 4.1 项目结构

```
mall-micro-cloud/
├── docker-compose.yml          # 编排文件（根目录）
├── mall-gateway/
│   └── Dockerfile
├── mall-services/
│   ├── mall-user-service/
│   │   └── Dockerfile
│   ├── mall-product-service/
│   │   └── Dockerfile
│   ├── mall-cart-service/
│   │   └── Dockerfile
│   └── mall-order-service/
│       └── Dockerfile
└── sql/
    └── init.sql                # 数据库初始化脚本
```

### 4.2 各服务 Dockerfile

**Gateway**:
```dockerfile
FROM openjdk:8-jre-alpine
RUN apk add --no-cache tzdata curl && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone
WORKDIR /app
COPY target/mall-gateway-1.0-SNAPSHOT.jar app.jar
HEALTHCHECK --interval=30s --timeout=5s --retries=3 \
    CMD curl -f http://localhost:8080/actuator/health || exit 1
EXPOSE 8080
ENTRYPOINT ["java", "-Xms256m", "-Xmx512m", "-jar", "app.jar"]
```

**User Service**（同理适用于 Product/Cart/Order）:
```dockerfile
FROM openjdk:8-jre-alpine
RUN apk add --no-cache tzdata curl && \
    cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && \
    echo "Asia/Shanghai" > /etc/timezone
WORKDIR /app
COPY target/mall-user-service-1.0-SNAPSHOT.jar app.jar
HEALTHCHECK --interval=30s --timeout=5s --retries=3 \
    CMD curl -f http://localhost:9002/actuator/health || exit 1
EXPOSE 9002
ENTRYPOINT ["java", "-Xms256m", "-Xmx512m", "-jar", "app.jar"]
```

### 4.3 数据库初始化

```sql
-- sql/init.sql
CREATE DATABASE IF NOT EXISTS mall_user DEFAULT CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS mall_product DEFAULT CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS mall_cart DEFAULT CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS mall_order DEFAULT CHARACTER SET utf8mb4;

USE mall_user;
SOURCE /docker-entrypoint-initdb.d/shop_user.sql;

USE mall_product;
SOURCE /docker-entrypoint-initdb.d/shop_goods.sql;
```

### 4.4 构建与部署

```bash
# 1. 编译所有模块
cd mall-micro-cloud
mvn clean package -DskipTests

# 2. 构建 Docker 镜像
docker-compose build

# 3. 启动所有服务
docker-compose up -d

# 4. 查看启动状态
docker-compose ps

# 5. 查看日志
docker-compose logs -f gateway

# 6. 验证服务
curl http://localhost:8080/api/user/userInfo/1
```

---

## 5. 多环境配置

### 5.1 多环境 Compose 文件

```
docker-compose.yml            # 基础配置
docker-compose.override.yml   # 开发环境（默认加载）
docker-compose.prod.yml       # 生产环境
```

**开发环境**（docker-compose.override.yml）:
```yaml
version: '3.8'
services:
  user-service:
    environment:
      - SPRING_PROFILES_ACTIVE=dev
    ports:
      - "9002:9002"
```

**生产环境**（docker-compose.prod.yml）:
```yaml
version: '3.8'
services:
  user-service:
    environment:
      - SPRING_PROFILES_ACTIVE=prod
    deploy:
      replicas: 3
      resources:
        limits:
          cpus: '0.5'
          memory: 512M
    ports:
      - "9002"  # 不暴露端口
```

**使用方式**:
```bash
# 开发环境
docker-compose up -d

# 生产环境
docker-compose -f docker-compose.yml -f docker-compose.prod.yml up -d
```

---

## 6. 日志收集（ELK Stack）

### 6.1 ELK Compose 编排

```yaml
version: '3.8'

services:
  elasticsearch:
    image: elasticsearch:7.17.0
    container_name: elasticsearch
    environment:
      - discovery.type=single-node
      - ES_JAVA_OPTS=-Xms512m -Xmx512m
    ports:
      - "9200:9200"
    volumes:
      - es-data:/usr/share/elasticsearch/data
    networks:
      - elk-network

  logstash:
    image: logstash:7.17.0
    container_name: logstash
    volumes:
      - ./logstash/logstash.conf:/usr/share/logstash/pipeline/logstash.conf
    ports:
      - "5000:5000"
      - "9600:9600"
    networks:
      - elk-network
    depends_on:
      - elasticsearch

  kibana:
    image: kibana:7.17.0
    container_name: kibana
    environment:
      - ELASTICSEARCH_HOSTS=http://elasticsearch:9200
    ports:
      - "5601:5601"
    networks:
      - elk-network
    depends_on:
      - elasticsearch

networks:
  elk-network:
    driver: bridge

volumes:
  es-data:
```

### 6.2 Logstash 配置

```
# logstash.conf
input {
  tcp {
    port => 5000
    codec => json_lines
  }
}

filter {
  # 解析日志
  grok {
    match => { "message" => "%{TIMESTAMP_ISO8601:timestamp} %{LOGLEVEL:level} %{DATA:logger} - %{GREEDYDATA:msg}" }
  }
}

output {
  elasticsearch {
    hosts => ["elasticsearch:9200"]
    index => "mall-micro-cloud-%{+YYYY.MM.dd}"
  }
}
```

### 6.3 应用日志配置

```xml
<!-- logback-spring.xml -->
<appender name="LOGSTASH" class="net.logstash.logback.appender.LogstashTcpSocketAppender">
    <destination>logstash:5000</destination>
    <encoder class="net.logstash.logback.encoder.LogstashEncoder"/>
</appender>
```

---

## 7. 监控部署（Prometheus + Grafana）

### 7.1 Prometheus Compose

```yaml
version: '3.8'

services:
  prometheus:
    image: prom/prometheus:latest
    container_name: prometheus
    volumes:
      - ./prometheus/prometheus.yml:/etc/prometheus/prometheus.yml
      - prometheus-data:/prometheus
    ports:
      - "9090:9090"
    networks:
      - monitor-network

  grafana:
    image: grafana/grafana:latest
    container_name: grafana
    ports:
      - "3000:3000"
    volumes:
      - grafana-data:/var/lib/grafana
    networks:
      - monitor-network

networks:
  monitor-network:
    driver: bridge

volumes:
  prometheus-data:
  grafana-data:
```

### 7.2 Prometheus 配置

```yaml
# prometheus.yml
global:
  scrape_interval: 15s

scrape_configs:
  - job_name: 'mall-micro-cloud'
    metrics_path: '/actuator/prometheus'
    static_configs:
      - targets:
        - 'gateway:8080'
        - 'user-service:9002'
        - 'product-service:9003'
        - 'order-service:9004'
```

---

## 8. 常见问题与解决方案

### 问题1：容器启动后立即退出

**原因**：应用启动失败或 JVM 参数配置错误

**排查**：
```bash
# 查看日志
docker-compose logs gateway

# 查看退出码
docker ps -a
```

### 问题2：Nacos 注册失败

**原因**：容器内无法访问 Nacos

**解决**：
```yaml
# 确保 Nacos 地址配置正确
environment:
  - NACOS_SERVER_ADDR=nacos:8848  # 容器内用服务名
```

### 问题3：数据库连接失败

**原因**：MySQL 容器未完全启动

**解决**：
```yaml
# 添加 healthcheck 和启动顺序
mysql:
  healthcheck:
    test: ["CMD", "mysqladmin", "ping", "-h", "localhost"]
    timeout: 20s
    retries: 10

user-service:
  depends_on:
    mysql:
      condition: service_healthy  # MySQL healthy 后才启动
```

### 问题4：容器间网络不通

**排查**：
```bash
# 查看网络
docker network ls

# Ping 测试
docker exec -it gateway ping user-service
```

### 问题5：JVM 内存溢出

**优化**：
```yaml
environment:
  - JAVA_OPTS=-Xms256m -Xmx512m -XX:+UseG1GC
```

---

> **延伸阅读**：
> - `第六章-微服务框架-重点汇集.md` — 快速速查手册
> - `第六章-深度剖析-架构原理与编程思维链.md` — 原理深入解析
> - `微服务组件对比解析.md` — 技术选型对比