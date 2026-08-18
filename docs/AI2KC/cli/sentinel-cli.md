# Sentinel CLI 速查手册

> **一句话定位**：Sentinel 是流量控制与熔断降级中间件，本手册覆盖 Sentinel Dashboard 的部署、配置、排障全流程命令。
> **主要命令**：java -jar sentinel-dashboard.jar / curl Sentinel API
> **关联项目模块**：mall-gateway、mall-test-service、mall-seckill-service

---

## 1. 安装部署

### 1.1 环境要求
- JDK 8+
- 端口 8858（控制台，默认） / 8719（客户端 API）

### 1.2 启动 Dashboard
```bash
# 下载
wget https://github.com/alibaba/Sentinel/releases/download/1.8.6/sentinel-dashboard-1.8.6.jar

# 启动
java -Dserver.port=8858 \
  -Dcsp.sentinel.dashboard.server=localhost:8858 \
  -Dproject.name=sentinel-dashboard \
  -jar sentinel-dashboard.jar

# 后台启动
nohup java -Dserver.port=8858 \
  -jar sentinel-dashboard.jar > dashboard.log 2>&1 &
```

### 1.3 Docker 部署
```bash
docker run -d --name sentinel-dashboard \
  -p 8858:8858 \
  -p 8719:8719 \
  -e SERVER_PORT=8858 \
  bladex/sentinel-dashboard:1.8.6
```

---

## 2. 常用命令

### 2.1 启动参数
```bash
# 端口
-Dserver.port=8858

# 控制台地址
-Dcsp.sentinel.dashboard.server=localhost:8858

# 应用名
-Dproject.name=sentinel-dashboard

# 客户端 API 端口（默认 8719）
-Dcsp.sentinel.api.port=8719

# 心跳间隔（毫秒，默认 10000）
-Dcsp.sentinel.heartbeat.interval.ms=10000
```

### 2.2 客户端配置
```yaml
# application.yml
spring:
  cloud:
    sentinel:
      transport:
        dashboard: 192.168.150.101:8858  # 控制台地址
        port: 8719                        # 客户端 API 端口
      eager: true                         # 启动即连接
      web-context-unify: false            # 上下文隔离
```

### 2.3 API 规则管理
```bash
# 查询流控规则
curl -X GET "http://192.168.150.101:8719/getRules?type=flow"

# 查询熔断规则
curl -X GET "http://192.168.150.101:8719/getRules?type=degrade"

# 查询热点规则
curl -X GET "http://192.168.150.101:8719/getRules?type=param-flow"

# 查询系统规则
curl -X GET "http://192.168.150.101:8719/getRules?type=system"
```

---

## 3. 参数速查表

### 3.1 流控规则参数
| 参数 | 说明 | 可选值 |
|------|------|--------|
| resource | 资源名 | 任一资源 |
| limitApp | 来源应用 | default / 具体应用名 |
| grade | 阈值类型 | 0: 线程数, 1: QPS |
| count | 阈值 | 数值 |
| strategy | 流控模式 | 0: 直接, 1: 关联, 2: 链路 |
| controlBehavior | 流控效果 | 0: 快速失败, 1: Warm Up, 2: 匀速排队 |
| clusterMode | 是否集群 | true / false |

### 3.2 熔断规则参数
| 参数 | 说明 | 可选值 |
|------|------|--------|
| grade | 熔断策略 | 0: RT, 1: 异常比例, 2: 异常数 |
| count | 阈值 | 数值 |
| timeWindow | 熔断时长(秒) | 数值 |
| minRequestAmount | 最小请求数 | 5(默认) |
| statIntervalMs | 统计时长(ms) | 1000(默认) |
| slowRatioThreshold | 慢调用比例阈值 | 0.0 ~ 1.0 |

---

## 4. 故障排查

### 4.1 日志查看
```bash
# 限流日志
tail -f ~/logs/csp/sentinel-block.log

# 记录日志
tail -f ~/logs/csp/sentinel-record.log

# 降级日志
tail -f ~/logs/csp/sentinel-degrade.log
```

### 4.2 常见问题
| 问题 | 原因 | 解决 |
|------|------|------|
| 控制台无数据 | 客户端未连接 | 检查 transport.dashboard 配置 |
| 规则不生效 | 规则类型错误 | 检查 grade 参数 |
| 限流误拦截 | 阈值过低 | 调整 count 值 |
| 项目启动报错 | 端口冲突 | 修改 transport.port |

---

## 5. 参考链接

- [Sentinel 官方文档](https://sentinelguard.io/zh-cn/docs/introduction.html)
- [Sentinel 控制台](https://sentinelguard.io/zh-cn/docs/dashboard.html)