# XXL-Job CLI 速查手册

> **一句话定位**：XXL-Job 是分布式任务调度框架，本手册覆盖调度中心部署、执行器配置、任务排障全流程命令。
> **主要命令**：java -jar xxl-job-admin.jar / 调度中心 Web 管理
> **关联项目模块**：mall-scheduler-service

---

## 1. 安装部署

### 1.1 环境要求
- JDK 8+
- MySQL 5.7+
- Maven 3.6+

### 1.2 初始化数据库
```sql
CREATE DATABASE xxl_job DEFAULT CHARACTER SET utf8mb4;
-- 执行 SQL 脚本：xxl-job/doc/db/tables_xxl_job.sql
```

### 1.3 编译与启动
```bash
# 源码编译
git clone https://github.com/xuxueli/xxl-job.git
cd xxl-job
mvn clean package -DskipTests

# 启动调度中心
cd xxl-job-admin/target
java -jar xxl-job-admin-2.4.0.jar

# 设置端口
java -jar xxl-job-admin-2.4.0.jar --server.port=8080
```

### 1.4 Docker 部署
```bash
docker run -d --name xxl-job-admin \
  -p 8080:8080 \
  -e PARAMS="--spring.datasource.url=jdbc:mysql://192.168.150.101:3306/xxl_job?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai" \
  xuxueli/xxl-job-admin:2.4.0
```

### 1.5 Docker Compose
```yaml
version: '3.8'
services:
  xxl-job-admin:
    image: xuxueli/xxl-job-admin:2.4.0
    container_name: mall-xxl-job-admin
    ports:
      - "8080:8080"
    environment:
      PARAMS: "--spring.datasource.url=jdbc:mysql://mysql:3306/xxl_job?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai --spring.datasource.username=root --spring.datasource.password=root123"
    depends_on:
      - mysql
    restart: always
```

---

## 2. 常用命令

### 2.1 执行器配置（application.yml）
```yaml
xxl:
  job:
    admin:
      addresses: http://192.168.150.101:8080/xxl-job-admin
    accessToken: default_token
    executor:
      appname: mall-scheduler-executor
      port: 9999
      logpath: /data/applogs/xxl-job/jobhandler
      logretentiondays: 30
```

### 2.2 调度中心 Web 管理
```
访问地址: http://192.168.150.101:8080/xxl-job-admin
默认账号: admin / 123456

功能菜单:
- 执行器管理: 注册执行器，查看在线状态
- 任务管理: 创建/编辑/触发/停止任务
- 调度日志: 查看调度和执行日志
- 调度报表: 查看调度统计
```

---

## 3. 参数速查表

### 3.1 任务参数
| 参数 | 说明 | 示例 |
|------|------|------|
| 执行器 | 任务由哪个执行器执行 | mall-scheduler-executor |
| JobHandler | 执行器中的 @XxlJob 值 | loadSeckillProduct |
| Cron | 定时表达式 | 0 0 0/1 * * ? |
| 路由策略 | 选择执行器的方式 | 轮询/分片广播 |
| 阻塞处理 | 任务超时未执行完的策略 | 串行/丢弃/并行 |
| 失败重试次数 | 失败后的重试次数 | 3 |
| 超时时间 | 任务执行超时(秒) | 300 |

### 3.2 核心执行器参数
| 参数 | 说明 | 默认值 |
|------|------|--------|
| appname | 执行器名称 | xxl-job-executor |
| port | 执行器端口 | 9999 |
| logpath | 日志路径 | /data/applogs/xxl-job |
| logretentiondays | 日志保留天数 | 30 |
| accessToken | 通讯令牌 | default_token |

---

## 4. 故障排查

### 4.1 日志查看
```bash
# 执行器日志
tail -f /data/applogs/xxl-job/jobhandler/2026-08-12/loadSeckillProduct.log
# 调度中心日志
tail -f logs/xxl-job-admin.log
```

### 4.2 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 执行器离线 | 查看执行器日志 | 检查网络和注册配置 |
| 任务未触发 | 检查 Cron 表达式 | 确认调度中心配置 |
| 任务超时 | 检查任务耗时 | 设置超时时间 |
| 重复执行 | 检查路由策略 | 使用"第一个"策略 |

---

## 5. 参考链接

- [XXL-Job 官方文档](https://www.xuxueli.com/xxl-job/)
- [XXL-Job GitHub](https://github.com/xuxueli/xxl-job)