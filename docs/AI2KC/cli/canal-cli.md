# Canal CLI 速查手册

> **一句话定位**：Canal 是 MySQL binlog 订阅中间件，本手册覆盖 Canal Server 的部署、配置、排障全流程命令。
> **主要命令**：canal-server / canal-adapter
> **关联项目模块**：mall-es-service、mall-order-service

---

## 1. 安装部署

### 1.1 环境要求
- JDK 8+
- MySQL 5.7+（开启 binlog，ROW 格式）
- 端口 11111（Canal Server） / 11110（Admin）

### 1.2 MySQL 配置
```sql
-- 检查 binlog 配置
SHOW VARIABLES LIKE 'log_bin';
SHOW VARIABLES LIKE 'binlog_format';
SHOW VARIABLES LIKE 'binlog_row_image';

-- 创建 canal 用户
CREATE USER 'canal'@'%' IDENTIFIED BY 'canal123';
GRANT SELECT, REPLICATION SLAVE, REPLICATION CLIENT ON *.* TO 'canal'@'%';
FLUSH PRIVILEGES;
```

### 1.3 下载与启动
```bash
# 下载
wget https://github.com/alibaba/canal/releases/download/canal-1.1.7/canal.deployer-1.1.7.tar.gz
tar -xzf canal.deployer-1.1.7.tar.gz -C canal-server
cd canal-server

# 修改配置（conf/example/instance.properties）
# canal.instance.master.address=192.168.150.101:3306
# canal.instance.dbUsername=canal
# canal.instance.dbPassword=canal123

# 启动
sh bin/startup.sh

# 查看日志
tail -f logs/canal/canal.log
tail -f logs/example/example.log
```

### 1.4 Docker 部署
```bash
docker run -d --name canal-server \
  -p 11111:11111 \
  -e canal.instance.master.address=192.168.150.101:3306 \
  -e canal.instance.dbUsername=canal \
  -e canal.instance.dbPassword=canal123 \
  -e canal.instance.connectionCharset=UTF-8 \
  -e canal.instance.filter.regex=mall\\..* \
  canal/canal-server:v1.1.7
```

---

## 2. 参数速查表

### 2.1 核心配置
| 参数 | 说明 | 默认值 |
|------|------|--------|
| canal.instance.master.address | MySQL 地址 | 127.0.0.1:3306 |
| canal.instance.dbUsername | MySQL 用户 | canal |
| canal.instance.dbPassword | MySQL 密码 | canal |
| canal.instance.filter.regex | 监听的表 | .*\\..* |
| canal.instance.connectionCharset | 编码 | UTF-8 |
| canal.instance.tsdb.enable | 开启时序库 | true |
| canal.destinations | Instance 名称 | example |

---

## 3. 故障排查

### 3.1 日志查看
```bash
tail -f logs/canal/canal.log
tail -f logs/example/example.log
```

### 3.2 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 连接 MySQL 失败 | 检查 MySQL 配置 | 确认 binlog 开启，ROW 格式 |
| 收不到数据 | 检查 filter.regex | 确认表名匹配 |
| 数据延迟 | 检查消费速度 | 增加消费线程 |

---

## 4. 参考链接

- [Canal GitHub](https://github.com/alibaba/canal)
- [Canal Wiki](https://github.com/alibaba/canal/wiki)