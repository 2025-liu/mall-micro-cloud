# MongoDB CLI 速查手册

> **一句话定位**：MongoDB 是面向文档的 NoSQL 数据库，本手册覆盖 mall-micro-cloud 中 MongoDB 的安装、配置、管理全流程命令。
> **主要命令**：mongosh / mongod / mongos / mongodump / mongorestore / mongoexport / mongoimport
> **关联项目模块**：mall-cart-service

---

## 1. 安装部署

### 1.1 Linux 安装
```bash
# Ubuntu 22.04
wget -qO - https://www.mongodb.org/static/pgp/server-7.0.asc | sudo apt-key add -
echo "deb [ arch=amd64,arm64 ] https://repo.mongodb.org/apt/ubuntu jammy/mongodb-org/7.0 multiverse" | sudo tee /etc/apt/sources.list.d/mongodb-org-7.0.list
sudo apt-get update
sudo apt-get install -y mongodb-org

# 启动
sudo systemctl start mongod
sudo systemctl enable mongod
sudo systemctl status mongod
```

### 1.2 Docker 部署
```bash
docker run -d --name mongodb \
  -p 27017:27017 \
  -v mongo-data:/data/db \
  -e MONGO_INITDB_ROOT_USERNAME=admin \
  -e MONGO_INITDB_ROOT_PASSWORD=admin123 \
  mongo:7.0
```

### 1.3 Docker Compose
```yaml
version: '3.8'
services:
  mongodb:
    image: mongo:7.0
    container_name: mall-mongodb
    ports:
      - "27017:27017"
    volumes:
      - mongo-data:/data/db
    environment:
      MONGO_INITDB_ROOT_USERNAME: admin
      MONGO_INITDB_ROOT_PASSWORD: admin123
    restart: always
volumes:
  mongo-data:
```

---

## 2. 常用命令

### 2.1 连接与认证
```bash
# 连接 MongoDB
mongosh
mongosh "mongodb://192.168.150.101:27017"
mongosh "mongodb://admin:admin123@192.168.150.101:27017/admin"

# 认证
use admin
db.auth("admin", "admin123")
```

### 2.2 数据库操作
```javascript
// 查看所有数据库
show dbs
// 切换/创建数据库
use mall_cart
// 查看当前数据库
db
// 删除数据库
db.dropDatabase()
// 查看集合
show collections
```

### 2.3 CRUD 操作
```javascript
// 插入
db.carts.insertOne({userId: 1001, items: [], createTime: new Date()})
db.carts.insertMany([{...}, {...}])

// 查询
db.carts.find({userId: 1001})
db.carts.find({userId: 1001}).pretty()
db.carts.findOne({userId: 1001})
db.carts.find({"items.skuId": 1001})
db.carts.find({createTime: {$gte: ISODate("2026-01-01")}})

// 更新
db.carts.updateOne(
  {userId: 1001},
  {$push: {items: {skuId: 1001, quantity: 2}}}
)
db.carts.updateMany(
  {userId: 1001},
  {$set: {updateTime: new Date()}}
)
db.carts.replaceOne({userId: 1001}, {items: [], ...})

// 删除
db.carts.deleteOne({userId: 1001})
db.carts.deleteMany({})
```

### 2.4 索引操作
```javascript
// 创建索引
db.carts.createIndex({userId: 1})
db.carts.createIndex({userId: 1, updateTime: -1})
db.carts.createIndex({"items.skuId": 1})
db.carts.createIndex({createTime: 1}, {expireAfterSeconds: 2592000})

// 查看索引
db.carts.getIndexes()
db.carts.getIndexes({name: "userId_1"})

// 删除索引
db.carts.dropIndex("userId_1")
db.carts.dropIndexes()
```

### 2.5 聚合操作
```javascript
// 基础聚合
db.carts.aggregate([
  {$match: {userId: 1001}},
  {$unwind: "$items"},
  {$group: {_id: null, total: {$sum: {$multiply: ["$items.price", "$items.quantity"]}}}}
])

// 分组统计
db.carts.aggregate([
  {$group: {_id: "$userId", count: {$sum: 1}}},
  {$sort: {count: -1}}
])
```

### 2.6 备份与恢复
```bash
# 备份
mongodump --host 192.168.150.101 --port 27017 \
  -u admin -p admin123 --authenticationDatabase admin \
  -d mall_cart -o /backup/mongodb/mall_cart/

# 恢复
mongorestore --host 192.168.150.101 --port 27017 \
  -u admin -p admin123 --authenticationDatabase admin \
  -d mall_cart /backup/mongodb/mall_cart/mall_cart/

# 导出 JSON
mongoexport --host 192.168.150.101 --port 27017 \
  -u admin -p admin123 --authenticationDatabase admin \
  -d mall_cart -c carts -o /backup/carts.json

# 导入 JSON
mongoimport --host 192.168.150.101 --port 27017 \
  -u admin -p admin123 --authenticationDatabase admin \
  -d mall_cart -c carts --file /backup/carts.json
```

---

## 3. 参数速查表

| 参数 | 说明 | 默认值 |
|------|------|--------|
| mongod --port | 端口 | 27017 |
| mongod --dbpath | 数据目录 | /data/db |
| mongod --logpath | 日志路径 | /var/log/mongodb/mongod.log |
| mongod --replSet | 副本集名称 | - |
| mongod --shardsvr | 分片节点 | - |
| mongod --configsvr | 配置节点 | - |
| mongod --bind_ip | 绑定地址 | 127.0.0.1 |
| mongod --auth | 启用认证 | - |

---

## 4. 故障排查

### 4.1 状态检查
```javascript
// 服务器状态
db.serverStatus()
// 数据库统计
db.stats()
// 集合统计
db.carts.stats()
// 当前操作
db.currentOp()
// 杀死操作
db.killOp(opid)
```

### 4.2 副本集状态
```javascript
rs.status()
rs.conf()
rs.isMaster()
```

### 4.3 慢查询
```javascript
// 开启慢查询日志
db.setProfilingLevel(1, 100)
// 查看慢查询
db.system.profile.find().sort({millis: -1}).limit(10).pretty()
// 关闭慢查询
db.setProfilingLevel(0)
```

### 4.4 日志查看
```bash
tail -f /var/log/mongodb/mongod.log
# 关注：Slow query、connection accepted、replSet
```

---

## 5. 运维脚本

### 5.1 健康检查
```bash
#!/bin/bash
mongosh --quiet --eval "db.adminCommand('ping')" | grep "ok"
if [ $? -eq 0 ]; then echo "MongoDB is healthy"; fi
```

### 5.2 自动备份
```bash
#!/bin/bash
TIMESTAMP=$(date +%Y%m%d_%H%M%S)
mongodump -d mall_cart -o /backup/mongodb/mall_cart_$TIMESTAMP
find /backup/mongodb -name "mall_cart_*" -mtime +7 -exec rm -rf {} \;
```

---

## 6. 参考链接

- [MongoDB 官方文档](https://www.mongodb.com/docs/)
- [MongoDB Shell (mongosh)](https://www.mongodb.com/docs/mongodb-shell/)