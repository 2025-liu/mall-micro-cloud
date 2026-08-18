# Seata Skill — 分布式事务中间件

> **一句话定位**：Seata 是阿里巴巴开源的分布式事务解决方案，在 mall-micro-cloud 中承担订单创建时跨服务（订单 + 库存 + 支付）的事务一致性保障。
> **项目模块**：mall-order-service（订单服务）、mall-product-service（库存扣减）、mall-pay-service（支付记录）
> **版本**：Seata 2.x / Spring Cloud Alibaba 2023.x

---

## 1. 核心概念

### 1.1 分布式事务问题
下单扣库存场景：订单服务创建订单 → 调用库存服务扣减库存 → 调用支付服务创建支付记录。
- 订单创建成功，库存扣减失败 → 超卖
- 订单创建失败，库存扣减成功 → 少卖
- 需要分布式事务保证三者的原子性

### 1.2 Seata 架构
| 角色 | 说明 |
|------|------|
| TC (Transaction Coordinator) | 事务协调者，独立服务，维护全局事务状态 |
| TM (Transaction Manager) | 事务管理器，嵌入应用，定义全局事务边界 |
| RM (Resource Manager) | 资源管理器，管理分支事务，报告分支状态 |

### 1.3 事务模式对比
| 模式 | 代码侵入 | 性能 | 一致性 | 适用场景 |
|------|---------|------|--------|---------|
| AT | 无侵入 | 中等 | 最终一致 | 适合大多数业务，推荐 |
| TCC | 需实现 Try/Confirm/Cancel | 高 | 最终一致 | 核心交易、秒杀 |
| XA | 无侵入 | 低 | 强一致 | 银行、金融 |
| Saga | 需实现正向/逆向补偿 | 高 | 最终一致 | 长事务 |

---

## 2. 配置模板

### 2.1 application.yml
```yaml
seata:
  enabled: true
  application-id: ${spring.application.name}
  tx-service-group: mall_tx_group
  service:
    vgroup-mapping:
      mall_tx_group: default
    grouplist:
      default: 192.168.150.101:8091
  config:
    type: nacos
    nacos:
      server-addr: 192.168.150.101:8848
      group: SEATA_GROUP
  registry:
    type: nacos
    nacos:
      server-addr: 192.168.150.101:8848
      group: SEATA_GROUP
```

### 2.2 数据源代理配置
```java
@Configuration
public class SeataConfig {
    @Bean
    @ConfigurationProperties(prefix = "spring.datasource")
    public DataSource dataSource() {
        return new DruidDataSource();
    }

    @Bean
    public DataSourceProxy dataSourceProxy(DataSource dataSource) {
        return new DataSourceProxy(dataSource);
    }

    @Bean
    public SqlSessionFactory sqlSessionFactory(DataSourceProxy dataSourceProxy) throws Exception {
        SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSourceProxy);
        return factory.getObject();
    }
}
```

---

## 3. 代码示例

### 3.1 AT 模式（无侵入）
```java
@Service
@Slf4j
public class OrderServiceImpl implements IOrderService {

    @GlobalTransactional(name = "create-order", timeoutMills = 30000)
    @Override
    public OrderDTO createOrder(OrderCreateDTO createDTO) {
        // 1. 创建订单（本地事务）
        OrderInfo order = createOrderInfo(createDTO);
        // 2. 扣减库存（远程调用，RM A）
        deductStock(order);
        // 3. 创建支付记录（远程调用，RM B）
        createPayRecord(order);
        return convertToDTO(order);
    }
}
```

### 3.2 TCC 模式（Try-Confirm-Cancel）
```java
@LocalTCC
@Service
public class SeckillStockService {

    @TwoPhaseBusinessAction(
        name = "seckillStock",
        commitMethod = "confirm",
        rollbackMethod = "cancel"
    )
    public boolean try(BusinessActionContext ctx,
                       @BusinessActionContextParameter(paramName = "skuId") Long skuId,
                       @BusinessActionContextParameter(paramName = "quantity") Integer quantity) {
        // 冻结库存
        return stockMapper.freezeStock(skuId, quantity) > 0;
    }

    public boolean confirm(BusinessActionContext ctx) {
        // 确认扣减：清除冻结库存
        Long skuId = Long.valueOf(ctx.getActionContext("skuId").toString());
        Integer quantity = Integer.valueOf(ctx.getActionContext("quantity").toString());
        return stockMapper.confirmDeduct(skuId, quantity) > 0;
    }

    public boolean cancel(BusinessActionContext ctx) {
        // 回滚：释放冻结库存
        Long skuId = Long.valueOf(ctx.getActionContext("skuId").toString());
        Integer quantity = Integer.valueOf(ctx.getActionContext("quantity").toString());
        return stockMapper.unfreezeStock(skuId, quantity) > 0;
    }
}
```

---

## 4. 场景实战

### 4.1 下单扣库存分布式事务
```
流程：
1. TM @GlobalTransactional 开启全局事务
2. 订单服务创建订单（本地事务 RM A）
3. 远程调用库存服务扣减库存（RM B）
4. 远程调用支付服务创建记录（RM C）
5. 全部成功 → TC 通知全局提交
6. 任一步失败 → TC 通知全局回滚（undo_log 恢复）
```

### 4.2 AT 模式回滚原理
| 阶段 | 操作 |
|------|------|
| 前置镜像 | 执行 SQL 前先查询原始数据，保存到 undo_log |
| 后置镜像 | 执行 SQL 后查询新数据，保存到 undo_log |
| 提交 | 删除 undo_log（异步，可配置）|
| 回滚 | 根据前后镜像生成反向 SQL，恢复数据 |

### 4.3 常见注意事项
- 表必须包含主键（undo_log 回滚依赖）
- 不支持 DDL 语句（ALTER TABLE 等）
- 全局锁死锁需合理设置超时时间
- undo_log 表需定期清理

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| Seata AT 模式原理？ | 两阶段：前置镜像 + 后置镜像 → 提交删 log / 回滚用反向 SQL |
| AT 和 TCC 区别？ | AT 无侵入自动回滚；TCC 需手动实现 Try/Confirm/Cancel |
| 全局锁是什么？ | AT 模式下，TC 对涉及的资源加全局锁，避免脏写 |
| 脏写问题？ | 全局锁 + 行锁双重保障 |
| 什么是悬挂？ | TCC 中 Cancel 先于 Try 执行，需防悬挂机制 |
| 空回滚？ | Try 未执行但 Cancel 已触发，需允许空回滚 |
| 幂等控制？ | TCC 的 Confirm/Cancel 需支持幂等（重复调用无害）|
| 事务超时？ | @GlobalTransactional timeoutMills 配置 |
| 性能优化？ | 减少事务粒度、异步化非关键分支、合理超时时间 |

---

## 6. 故障排查

### 6.1 日志查看
```bash
# Seata Server 日志
tail -f ~/logs/seata/seata-server.log
# 客户端日志（关注 GlobalTransaction、BranchTransaction）
tail -f logs/seata/seata-{appName}.log
```

### 6.2 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 全局事务 fail | 查看 seata-server.log 异常 | 检查 TC 连接、网络 |
| undo_log 表膨胀 | undo_log 表大小 | 缩短保留期、定时清理 |
| 全局锁死锁 | 查看 seata-server.log deadlock | 缩短事务时间、小事务拆分 |
| 回滚失败 | 查看前后镜像是否正确 | 检查表主键、字段兼容性 |

---

## 7. 参考链接

- [Seata 官方文档](https://seata.apache.org/docs/)
- [Seata 源码](https://github.com/seata/seata)
- [Spring Cloud Alibaba Seata](https://spring-cloud-alibaba-group.github.io/github-pages/hoxton/en-us/index.html)