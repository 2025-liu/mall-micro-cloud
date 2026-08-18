# Nacos Skill — 注册配置中心中间件

> **一句话定位**：Nacos 是阿里巴巴开源的动态服务发现、配置管理和服务管理平台，在 mall-micro-cloud 中作为所有微服务注册中心和配置中心，解决服务间发现与配置统一管理问题。
> **项目模块**：所有微服务模块
> **版本**：Nacos 2.x / Spring Cloud Alibaba 2023.x

---

## 1. 核心概念

### 1.1 服务注册与发现
| 角色 | 说明 |
|------|------|
| Service Provider | 服务提供者，启动时注册到 Nacos |
| Service Consumer | 服务消费者，从 Nacos 获取服务列表 |
| Nacos Server | 注册中心，维护服务注册表，健康检查 |

### 1.2 配置中心
| 概念 | 说明 |
|------|------|
| Data ID | 配置唯一标识，格式：${prefix}-${profile}.${file-extension} |
| Group | 配置分组，默认 DEFAULT_GROUP |
| Namespace | 命名空间，实现环境隔离（dev/test/prod）|
| Config | 配置内容，支持 YAML / Properties / JSON / Text |

### 1.3 AP vs CP
| 模式 | 协议 | 一致性 | 可用性 | 适用场景 |
|------|------|--------|--------|---------|
| AP（默认） | Distro | 最终一致 | 高可用 | 注册中心，服务发现 |
| CP | Raft | 强一致 | 低（选举不可用）| 配置中心 |

### 1.4 健康检查机制
- 客户端每 5s 发送心跳
- 服务端超过 15s 未收到心跳标记为不健康
- 超过 30s 未收到心跳标记为下线

---

## 2. 配置模板

### 2.1 服务注册配置
```yaml
spring:
  application:
    name: mall-order-service
  cloud:
    nacos:
      discovery:
        server-addr: 192.168.150.101:8848
        namespace: dev
        group: DEFAULT_GROUP
        cluster-name: DEFAULT
```

### 2.2 配置中心配置
```yaml
spring:
  cloud:
    nacos:
      config:
        server-addr: 192.168.150.101:8848
        namespace: dev
        group: DEFAULT_GROUP
        file-extension: yaml
        refresh-enabled: true
        extension-configs:
          - data-id: mall-common.yaml
            group: DEFAULT_GROUP
            refresh: true
```

### 2.3 配置中心 Data ID 规范
```
# 通用配置
mall-common.yaml

# 按服务 + 环境
mall-order-service-dev.yaml
mall-order-service-prod.yaml

# 按微服务配置
${spring.application.name}.yaml
${spring.application.name}-${spring.profiles.active}.yaml
```

---

## 3. 代码示例

### 3.1 动态配置刷新
```java
@Component
@RefreshScope
@Data
@ConfigurationProperties(prefix = "mall.order")
public class OrderConfig {
    private Integer timeoutSeconds;
    private Integer maxRetryCount;
    private List<String> whiteList;
}
```

### 3.2 服务发现调用
```java
@Service
@RequiredArgsConstructor
public class OrderService {
    private final DiscoveryClient discoveryClient;
    private final RestTemplate restTemplate;

    public Product getProduct(Long id) {
        List<ServiceInstance> instances = discoveryClient.getInstances("mall-product-service");
        ServiceInstance instance = instances.get(0);
        String url = String.format("http://%s:%d/api/product/%d",
                instance.getHost(), instance.getPort(), id);
        return restTemplate.getForObject(url, Product.class);
    }
}
```

### 3.3 配置监听
```java
@Component
@RequiredArgsConstructor
public class NacosConfigListener {
    private final ConfigService configService;

    @PostConstruct
    public void init() throws NacosException {
        configService.addListener("mall-order-service-dev.yaml", "DEFAULT_GROUP",
                new Listener() {
                    @Override
                    public Executor getExecutor() {
                        return Executors.newSingleThreadExecutor();
                    }
                    @Override
                    public void receiveConfigInfo(String configInfo) {
                        System.out.println("配置变更: " + configInfo);
                    }
                });
    }
}
```

---

## 4. 场景实战

### 4.1 灰度发布
```
方案：
1. 创建灰度命名空间 gray
2. 灰度实例注册到 gray 命名空间
3. 灰度消费者通过 Nacos 订阅 gray 命名空间
4. 验证通过后全量发布
```

### 4.2 多环境隔离
```
Namespace 设计：
- dev：开发环境
- test：测试环境
- prod：生产环境
每个环境独立命名空间，配置和服务互相隔离
```

### 4.3 配置热更新
```
场景：动态调整订单超时时间，无需重启服务
1. 在 Nacos 配置中心修改 mall-order-service-dev.yaml
2. @RefreshScope 自动刷新 Bean
3. 业务代码无需重启即可使用新配置
```

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| Nacos 和 Eureka 区别？ | Nacos 支持 AP/CP 切换、配置中心、健康检查、权重 |
| Nacos 和 ZooKeeper 区别？ | ZK 只有 CP，Nacos 支持 AP/CP 切换，更轻量 |
| 服务注册心跳机制？ | 5s 心跳，15s 不健康，30s 下线 |
| 配置中心长轮询原理？ | 客户端发起长轮询，服务端比较 MD5，有变化立即返回 |
| 命名空间作用？ | 环境隔离、多租户，不同命名空间互不可见 |
| 集群部署要求？ | 3 个以上节点，MySQL 存储，Nginx 负载均衡 |
| 配置优先级？ | 项目本地 > 扩展配置 > 共享配置 |
| 服务健康检查？ | 心跳 + HTTP 探测（可选）|

---

## 6. 故障排查

### 6.1 服务注册失败
```bash
curl http://192.168.150.101:8848/nacos/v1/ns/operator/health
curl http://192.168.150.101:8848/nacos/v1/ns/service/list
```

### 6.2 配置不生效
```bash
curl http://192.168.150.101:8848/nacos/v1/cs/configs?dataId=mall-order-service-dev.yaml&group=DEFAULT_GROUP
```

### 6.3 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 注册失败 | 查看 nacos-discovery.log | 检查 Nacos 地址、网络 |
| 配置不刷新 | 检查 @RefreshScope | 确认 refresh-enabled=true |
| 服务下线仍调用 | 健康检查延迟 | 缩短心跳间隔 |
| 集群脑裂 | 检查选举机制 | 至少 3 节点 + Raft 协议 |

---

## 7. 参考链接

- [Nacos 官方文档](https://nacos.io/zh-cn/docs/)
- [Nacos 源码](https://github.com/alibaba/nacos)