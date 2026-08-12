# 第三章 单体系统-云商城总体架构设计 面试题库

> **题库说明**
> - **项目背景**：江西农业大学云商城单体系统 `mall-micro-cloud`，基于 `mall-common` 公共模块 + MySQL 数据库设计。
> - **题量**：选择题 35 道（★ 7 道 / ★★ 16 道 / ★★★ 12 道）+ 简答题 8 道，共 43 题。
> - **难度分布**：★（基础概念）20% ｜ ★★（理解应用）45% ｜ ★★★（原理进阶）35%。
> - **覆盖范围**：分层架构、Entity-DTO-VO 领域模型、Docker 命令与 Dockerfile、SQL 增删改查、LIKE/LIMIT、聚合函数、GROUP BY+HAVING、ORDER BY、B+ 树索引、聚集索引 vs 二级索引、EXPLAIN 执行计划、索引长度计算、最左前缀法则、覆盖索引、索引失效、索引设计原则、内连接/左外连接/右外连接、子查询，以及 mall-common 统一响应/全局异常/自动填充等真实源码知识点。
> - **使用建议**：先做选择题自测，再按简答题 STAR 话术脱稿复述；【源码印证】行号均可到仓库对应文件核实。
> - **核心数据表**：`shop_user.sql`（user_info 用户表 / shipping_address 收货地址表 / login_log 登录日志表）、`shop_goods.sql`（sku_info 商品表 / spu_info 商品SPU表）。

---

# 一、选择题（共 35 题）

### 选择题 3.1（难度：★）— 知识点：分层架构（Controller 职责）

**场景**：云商城用户模块，前端发起 `GET /user/userInfo/1` 查询用户详情。在规范的 Controller-Service-Mapper 分层架构中，以下哪项属于 Controller 层的职责？

A. 编写 SQL 完成 `user_info` 表的数据查询
B. 接收请求、调用 Service 层方法并封装统一响应 Result
C. 开启事务保证多表操作的原子性
D. 直接操作 Redis 缓存用户信息

> **【答案】** B
> **【解析】** Controller 只负责"接参数、调 Service、包响应"，SQL 归 Mapper（A 错），事务控制归 Service（C 错），Redis 缓存一般由 Service 层调用（D 错）。分层单向依赖保证职责单一。
> **【思维链】** 看到"Controller 层职责"关键词 → 联想分层架构"Controller 接收请求/参数校验/路由/响应封装" → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/mall-common/src/main/java/itcast/cloud/mall/common/vo/Result.java:24`（Controller 返回值统一由 Result.success 包装）。
> **【举一反三】** 追问：Controller 里能直接注入 Mapper 吗？——不建议，会破坏分层与复用性。

---

### 选择题 3.2（难度：★）— 知识点：Docker 镜像与容器

**场景**：运维同学在 Linux 服务器上部署云商城 MySQL，先执行 `docker pull mysql:8.0`，再执行 `docker run -d mysql:8.0`。关于"镜像（image）"与"容器（container）"的关系，下列说法正确的是？

A. 镜像是运行中的实例，容器是静态文件
B. 镜像是一个只读模板，容器是镜像创建的运行实例，可以启动、停止、删除
C. `docker pull` 是启动容器，`docker run` 是下载镜像
D. 一个镜像只能创建一个容器

> **【答案】** B
> **【解析】** 镜像（image）是只读的构建模板，容器（container）是镜像运行时的实例，可 start/stop/rm。`pull` 是下载镜像、`run` 是创建并启动容器（A、C 错）；同一镜像可创建多个容器（D 错）。
> **【思维链】** 看到"镜像 vs 容器"关键词 → 联想"类 vs 对象"类比 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/docker/09-Docker容器化部署全指南.md:217`（docker run 创建并启动新容器）。
> **【举一反三】** 追问：删除容器用 `docker rm`，删除镜像用 `docker rmi`，顺序上要先删容器再删镜像。

---

### 选择题 3.3（难度：★）— 知识点：DDL 建表与改表

**场景**：运营需要给 `shipping_address`（收货地址表）新增一列 `is_default` 记录"是否默认地址"，同时发现 `name` 字段长度（varchar(16)）不够放长用户名。以下哪个 SQL 正确完成了"新增列"操作？

A. `ALTER TABLE shipping_address ADD COLUMN is_default INT DEFAULT 0 COMMENT '是否默认';`
B. `UPDATE shipping_address SET is_default = 0;`
C. `INSERT INTO shipping_address (is_default) VALUES (0);`
D. `CREATE TABLE shipping_address (is_default INT);`

> **【答案】** A
> **【解析】** 修改表结构属于 DDL，用 `ALTER TABLE ... ADD COLUMN`；B 是 DML 更新数据、C 是插入记录、D 是建新表，均不对。改字段类型用 `MODIFY`，改列名+类型用 `CHANGE`。
> **【思维链】** 看到"新增一列"关键词 → 联想 DDL 的 ALTER TABLE ADD COLUMN → 推导 A 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:42`（shipping_address 表中已有 `default_status int` 默认地址标记，DDL 语法与其一致）。
> **【举一反三】** 追问：`ALTER TABLE ... MODIFY` 与 `CHANGE` 区别？——MODIFY 只能改类型约束，CHANGE 还能改列名。

---

### 选择题 3.4（难度：★）— 知识点：DML 增删改查

**场景**：用户"张三"（username='zs'）在云商城注册后忘记密码，管理员帮他在后台重置密码为 '123456'。以下哪条 SQL 能正确更新 `user_info` 表中该用户的密码？

A. `UPDATE user_info SET password = '123456';`
B. `UPDATE user_info SET password = '123456' WHERE username = 'zs';`
C. `INSERT INTO user_info (password) VALUES ('123456');`
D. `DELETE FROM user_info WHERE username = 'zs';`

> **【答案】** B
> **【解析】** 修改已有记录用 UPDATE，且必须带 WHERE 限定范围，否则全表更新（A 危险）；C 是插入新记录，D 是删除，都不符合"重置密码"语义。这也是 mall-common 引入非法 SQL 拦截器的原因。
> **【思维链】** 看到"更新某用户密码"关键词 → 联想 UPDATE...SET...WHERE → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/mall-common/src/main/java/itcast/cloud/mall/common/config/MyBatisPlusConfig.java:56`（IllegalSQLInnerInterceptor 拦截不带 WHERE 的全表 UPDATE/DELETE）。
> **【举一反三】** 追问：生产环境误执行不带 WHERE 的 UPDATE 怎么办？——靠非法 SQL 拦截器兜底，靠 binlog 恢复数据。

---

### 选择题 3.5（难度：★）— 知识点：LIKE 模糊查询

**场景**：运营想从 `shipping_address` 表中筛选出所有手机号以 "180" 开头的收货人（真实数据：悟空 18033441849、老八 18033551888）。以下哪个 LIKE 写法最合适？

A. `WHERE phone_number LIKE '180%'`
B. `WHERE phone_number LIKE '%180'`
C. `WHERE phone_number LIKE '%180%'`
D. `WHERE phone_number = '180'`

> **【答案】** A
> **【解析】** `%` 匹配任意多个字符，`_` 匹配单个字符。以"180"开头 → `'180%'`（A 对）；B 匹配"以180结尾"，C 匹配"包含180"（范围过大），D 是精确等值。头部不写 `%` 还有利于走索引。
> **【思维链】** 看到"以…开头"关键词 → 联想 `%` 放右侧 → 推导 A 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:46`（shipping_address 真实数据 phone_number='18033441849'）。
> **【举一反三】** 追问：`LIKE '180_'` 匹配什么？——180 后跟任意 1 个字符共 4 位。

---

### 选择题 3.6（难度：★）— 知识点：LIMIT 分页

**场景**：云商城商品列表接口要求每页 10 条商品（sku_info），前端请求第 3 页数据。以下哪个分页 SQL 是正确的？

A. `SELECT * FROM sku_info LIMIT 3, 10;`
B. `SELECT * FROM sku_info LIMIT 20, 10;`
C. `SELECT * FROM sku_info LIMIT 10, 3;`
D. `SELECT * FROM sku_info LIMIT 30;`

> **【答案】** B
> **【解析】** `LIMIT offset, size` 中 offset 是跳过的行数。第 n 页 offset = (n-1)×size = (3-1)×10 = 20（B 对）。A 的 3 是页码不是 offset，C 是每页 3 条跳 10 行，D 只取前 30 行未分页。
> **【思维链】** 看到"第3页、每页10条"关键词 → 联想公式 offset=(page-1)×size=20 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/mall-common/src/main/java/itcast/cloud/mall/common/config/MyBatisPlusConfig.java:54`（项目用 PaginationInnerInterceptor 自动生成分页 SQL，底层即 LIMIT 实现）。
> **【举一反三】** 追问：深分页（LIMIT 100000,10）慢怎么办？——用游标/上次主键位置优化。

---

### 选择题 3.7（难度：★）— 知识点：聚合函数基本概念

**场景**：运营想知道 `sku_info` 表中"在售商品（status=0）的总库存量"，以及"所有商品的平均价格"。分别应使用哪两个聚合函数？

A. `MAX(num)` 和 `MIN(price)`
B. `COUNT(num)` 和 `GROUP_CONCAT(price)`
C. `SUM(num)` 和 `AVG(price)`
D. `DISTINCT(num)` 和 `AVG(price)`

> **【答案】** C
> **【解析】** 求和用 SUM，求平均值用 AVG，均为聚合函数，常与 WHERE 条件配合使用。MAX/MIN 是最大/最小，COUNT 是计数，GROUP_CONCAT 是拼接字符串，DISTINCT 是去重关键字不是聚合函数。
> **【思维链】** 看到"总库存、平均价格"关键词 → 联想 SUM 求和、AVG 平均 → 推导 C 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_goods.sql:250`（sku_info 表中 num 库存字段、price 价格字段、status 状态字段）。
> **【举一反三】** 追问：`COUNT(*)` 与 `COUNT(列)` 区别？——前者统计行数含 NULL，后者忽略 NULL。

---

### 选择题 3.8（难度：★★）— 知识点：Entity / DTO / VO 领域模型区别

**场景**：云商城用户模块，后端 `UserInfo` Entity（对应 `user_info` 表）包含 `password` 字段，`UserInfoDTO` 不包含 `password` 且重写了 `getStatus()` 把数字状态（0/1/2）转成中文"正常/禁用/锁定"。下列说法错误的是？

A. Entity（PO）直接对应数据库行，可能含敏感字段，绝不能直接返回前端
B. DTO 用于跨服务、跨前后端传递数据，可过滤敏感字段
C. VO 面向前端展示，可附加状态描述如 `statusDesc`
D. 因为 Entity 和前端字段一致，直接返回 Entity 是最佳实践

> **【答案】** D
> **【解析】** 直接返回 Entity 会把 `password` 等敏感字段暴露给前端，且耦合了表结构，违反单一职责（D 错）。正确的链路是 Entity→DTO→VO，Controller 层返回 VO。
> **【思维链】** 看到"password 字段、直接返回 Entity"关键词 → 联想领域模型三大对象职责 → 推导 D 为错误说法。
> **【源码印证】** `mall-micro-cloud/mall-services/mall-user-service/src/main/java/itcast/cloud/mall/services/user/domain/entity/UserInfo.java:33`（Entity 含 password）；`mall-micro-cloud/mall-api/src/main/java/itcast/cloud/mall/api/user/dto/UserInfoDTO.java:30`（DTO 无 password 且 getStatus 返回中文）。
> **【举一反三】** 追问：DTO 和 VO 可以合并吗？——小项目可合并，大项目建议分离避免前端变动波及内部接口。

---

### 选择题 3.9（难度：★★）— 知识点：架构原则（单向依赖/面向接口/开闭）

**场景**：代码评审时发现有人把一段商品库存扣减逻辑写在了 `SkuInfoController` 里，并且 Controller 直接注入并调用了 `SkuMapper`。该设计违反了哪些架构原则？

A. 只违反了命名规范
B. 违反了"Controller 只调 Service、Service 只调 Mapper"的单向逐层调用原则和单一职责原则
C. 没有违反任何原则
D. 只违反了开闭原则

> **【答案】** B
> **【解析】** 业务逻辑（库存扣减）应放 Service 层并由 Service 调用 Mapper，Controller 越层直连 Mapper 破坏了单向逐层调用与单一职责，也使业务逻辑无法被复用和事务管理。
> **【思维链】** 看到"Controller 直接调 Mapper"关键词 → 联想单向逐层调用原则 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/mall-common/src/main/java/itcast/cloud/mall/common/constant/ResultCodeEnum.java:32`（库存扣减是 Service 层业务，对应 STOCK_SHORTAGE=5001 业务异常）。
> **【举一反三】** 追问：开闭原则在项目中的体现？——扩展新接口不修改已有代码，如拦截器新增放行路径只需在 WebConfig 加 exclude。

---

### 选择题 3.10（难度：★★）— 知识点：Docker run 常用参数

**场景**：部署 MySQL 的完整命令：
`docker run -d --name mysql8 -p 3306:3306 -v /data/mysql:/var/lib/mysql -e MYSQL_ROOT_PASSWORD=root --restart always mysql:8.0`
以下说法正确的是？

A. `-d` 表示前端运行并打印日志
B. `-v /data/mysql:/var/lib/mysql` 实现数据目录挂载，容器删除后数据不丢失
C. `-p 3306:3306` 是"容器端口:宿主机端口"，顺序写反了
D. `--restart always` 只对本次启动生效，服务器重启后失效

> **【答案】** B
> **【解析】** `-v` 将宿主机目录挂载到容器目录，数据持久化（B 对）；`-d` 是后台运行（A 错）；`-p` 格式是"宿主机端口:容器端口"（C 错）；`--restart always` 保证容器和 Docker 守护进程重启后自动拉起，适合生产（D 错）。
> **【思维链】** 看到"-v 挂载、-p 端口、--restart"关键词 → 联想 docker run 参数表 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/docker/09-Docker容器化部署全指南.md:210`（云商城 MySQL 实际部署命令）；`:265`（-p 参数：宿主机端口:容器端口）。
> **【举一反三】** 追问：`-e MYSQL_ROOT_PASSWORD=root` 作用？——设置容器内环境变量，MySQL 初始化时读取为 root 密码。

---

### 选择题 3.11（难度：★★）— 知识点：Dockerfile 指令

**场景**：云商城商品服务的 Dockerfile 片段：
```dockerfile
FROM openjdk:17
COPY ./mall-product-service-1.0.0.jar /usr/app/app.jar
CMD ["java", "-jar", "app.jar"]
```
以下关于 Dockerfile 指令的说法正确的是？

A. `EXPOSE 8080` 表示构建时自动将宿主机端口映射到容器
B. `CMD` 指定的命令可以被 `docker run` 后面的参数覆盖
C. `FROM` 可以省略，不指定基础镜像
D. `WORKDIR` 用于声明容器对外暴露的端口

> **【答案】** B
> **【解析】** CMD 可被 `docker run` 后参数覆盖（B 对）；EXPOSE 只是声明端口便于文档化，真正映射要靠 `-p`（A 错）；所有 Dockerfile 必须以 FROM 开头（C 错）；WORKDIR 是设置工作目录，声明端口是 EXPOSE（D 错）。
> **【思维链】** 看到"CMD 可被覆盖、EXPOSE 只是声明"关键词 → 联想 Dockerfile 指令语义 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/docker/09-Docker容器化部署全指南.md:311`（FROM openjdk:17）、`:321`（CMD java -jar app.jar）、`:336`（CMD 可被 run 参数覆盖）。
> **【举一反三】** 追问：ENTRYPOINT 与 CMD 区别？——ENTRYPOINT 是主命令，CMD 默认参数；生产建议 ENTRYPOINT+CMD 组合。

---

### 选择题 3.12（难度：★★）— 知识点：逻辑操作符 AND/OR/NOT 优先级与 BETWEEN/IN

**场景**：运营要从 `shipping_address` 中筛出"**广东省内的、且电话以 180 开头**的地址，**以及所有默认地址（default_status=1）**"。由于 AND 优先级高于 OR，以下哪个 WHERE 写法结果最准确？

A. `WHERE province='广东省' AND phone_number LIKE '180%' OR default_status=1`
B. `WHERE (province='广东省' AND phone_number LIKE '180%') OR default_status=1`
C. `WHERE province='广东省' OR phone_number LIKE '180%' AND default_status=1`
D. `WHERE province='广东省' AND (phone_number LIKE '180%' OR default_status=1)`

> **【答案】** B
> **【解析】** AND 优先级高于 OR，A 不加括号会被解析成 `(广东省 AND 180开头) OR 默认`，恰好与需求一致——但语义依赖优先级，可读性差且易错；显式加括号（B）最准确、意图最清晰。C 被解析为 `广东省 OR (180开头 AND 默认)`，D 语义是"广东省内的、且（180 开头或默认）"，都不符合。
> **【思维链】** 看到"广东省内的180开头，以及所有默认"关键词 → 联想 AND 高于 OR、括号分组 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:42`（shipping_address 含 province、phone_number、default_status 字段）。
> **【举一反三】** 追问：BETWEEN AND 等价写法？——`price BETWEEN 4000 AND 6000` 等价于 `price>=4000 AND price<=6000`。

---

### 选择题 3.13（难度：★★）— 知识点：GROUP BY + HAVING

**场景**：运营统计 `sku_info` 中各品牌（brand_name）的 SKU 数量，只需保留"SKU 数量 ≥ 5"的品牌（真实数据：小米 9 个、华为 6 个、Apple 5 个、TCL 3 个）。以下哪个 SQL 正确？

A. `SELECT brand_name, COUNT(*) FROM sku_info WHERE deleted=0 GROUP BY brand_name WHERE COUNT(*) >= 5;`
B. `SELECT brand_name, COUNT(*) FROM sku_info WHERE deleted=0 GROUP BY brand_name HAVING COUNT(*) >= 5;`
C. `SELECT brand_name, COUNT(*) FROM sku_info HAVING COUNT(*) >= 5 GROUP BY brand_name;`
D. `SELECT brand_name FROM sku_info GROUP BY brand_name WHERE COUNT(*) >= 5;`

> **【答案】** B
> **【解析】** 对"分组后的聚合结果"过滤必须用 HAVING；WHERE 只能过滤分组前的原始行，且不能出现聚合函数（A、D 错）。HAVING 必须写在 GROUP BY 之后（C 错）。
> **【思维链】** 看到"分组后过滤、COUNT(*) >= 5"关键词 → 联想"WHERE 前过滤 / HAVING 后过滤" → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_goods.sql:235`（sku_info 表按 brand_name 分组统计的字段来源）。
> **【举一反三】** 追问：HAVING 和 WHERE 能同时用吗？——能，WHERE 先过滤行减少分组开销，HAVING 再过滤分组。

---

### 选择题 3.14（难度：★★）— 知识点：聚合函数 + GROUP BY + ORDER BY

**场景**：运营想统计 `sku_info` 中每个分类（category_name）的在售商品数量，并按数量从多到少展示。以下 SQL 顺序正确的是？

A. `SELECT category_name, COUNT(*) FROM sku_info GROUP BY category_name ORDER BY COUNT(*) DESC;`
B. `SELECT category_name, COUNT(*) FROM sku_info ORDER BY COUNT(*) DESC GROUP BY category_name;`
C. `SELECT category_name, COUNT(*) FROM sku_info GROUP BY category_name HAVING COUNT(*) DESC;`
D. `SELECT category_name, COUNT(*) FROM sku_info WHERE COUNT(*) GROUP BY category_name;`

> **【答案】** A
> **【解析】** SQL 子句顺序：SELECT → FROM → WHERE → GROUP BY → HAVING → ORDER BY → LIMIT。排序必须放在分组之后（A 对，B 顺序错）；HAVING 是条件过滤不是排序（C 错）；WHERE 不能用聚合函数（D 错）。
> **【思维链】** 看到"分组统计+降序"关键词 → 联想子句执行顺序 GROUP BY 在 ORDER BY 前 → 推导 A 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_goods.sql:261`（sku_info 表含 category_name 字段，真实分类有"手机、平板电视"）。
> **【举一反三】** 追问：`ORDER BY COUNT(*) DESC` 中 ASC/DESC 默认是？——默认 ASC 升序，DESC 为降序。

---

### 选择题 3.15（难度：★★）— 知识点：索引长度计算

**场景**：为 `user_info` 表的 `username` 列（`varchar(16)`，字符集 `utf8mb4`，允许 NULL）建立索引后，MySQL 计算该索引的 key_len（索引长度）为多少字节？

A. 16
B. 64
C. 67
D. 82

> **【答案】** C
> **【解析】** 计算规则：字符字段长度=字符数×字符集字节（utf8mb4=4）→ 16×4=64；变长字段 VARCHAR 额外 +2；可空字段 +1。合计 64+2+1=67。
> **【思维链】** 看到"varchar(16) utf8mb4 允许NULL"关键词 → 联想"4+2+1 规则" → 16×4+2+1=67 → 推导 C 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:76`（user_info 表 `username` varchar(16) CHARACTER SET utf8mb4 NULL）。
> **【举一反三】** 追问：如果改成 NOT NULL 是多少？——64+2=66；int 定长是 4（NULL 则 5），datetime 是 8（NULL 则 9）。

---

### 选择题 3.16（难度：★★）— 知识点：最左前缀法则

**场景**：`user_info` 表建了复合索引 `idx_user_info_uen(username, email, nick_name)`。以下哪个查询**无法**有效利用该索引（或只能用到部分列）？

A. `WHERE username = 'zs' AND email = 'zs@123.com'`
B. `WHERE username = 'zs' AND email = 'zs@123.com' AND nick_name = '张三'`
C. `WHERE email = 'zs@123.com' AND nick_name = '张三'`
D. `WHERE username = 'zs'`

> **【答案】** C
> **【解析】** 复合索引遵循最左前缀法则：必须从最左列 username 开始连续匹配才有效。C 跳过了 username 直接用 email 开头 → 索引无法使用（全表扫描）；A、D 都从 username 开始可走索引，B 三个列全命中为最佳。
> **【思维链】** 看到"复合索引、从哪列开始"关键词 → 联想最左前缀法则"缺最左列即失效" → 推导 C 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:82`（idx_user_info_uen 复合索引定义 `(username, email, nick_name)`）。
> **【举一反三】** 追问：`WHERE nick_name='张三' AND username='zs'` 能走索引吗？——能，优化器会调整顺序，只要字段在且最左列存在即可。

---

### 选择题 3.17（难度：★★）— 知识点：索引失效场景（头部模糊 / 运算 / 隐式转换）

**场景**：`username` 列建有唯一索引，以下四个查询中，**哪个会导致该索引失效**从而退化为全表扫描？

A. `SELECT * FROM user_info WHERE username = 'zs';`
B. `SELECT * FROM user_info WHERE username LIKE 'zs%';`
C. `SELECT * FROM user_info WHERE username LIKE '%zs%';`
D. `SELECT * FROM user_info WHERE username LIKE 'zs_';`

> **【答案】** C
> **【解析】** 头部模糊（`%` 在开头）时，B+ 树无法确定扫描起点 → 索引失效（C 对）。等值（A）、右模糊 `zs%`（B）、`zs_`（D）都能利用索引，因为 B+ 树支持前缀匹配。
> **【思维链】** 看到"哪个导致索引失效"关键词 → 联想"头部模糊 %t"典型失效场景 → 推导 C 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:81`（idx_user_info_username 唯一索引定义）。
> **【举一反三】** 追问：还有哪些常见失效场景？——索引列做运算 `YEAR(create_time)=2025`、字符串字段不加引号 `username=123`（隐式类型转换）。

---

### 选择题 3.18（难度：★★）— 知识点：内连接 INNER JOIN

**场景**：`sku_info`（sku 表）中部分商品的 `spu_id`（如 5、6、12）在 `spu_info` 表中不存在对应记录。执行：
`SELECT s.sku_name, sp.spu_name FROM sku_info s INNER JOIN spu_info sp ON s.spu_id = sp.id;`
关于查询结果的说法正确的是？

A. 返回 sku_info 全部记录，无匹配的 spu_name 填 NULL
B. 只返回两边都能匹配上的记录，spu_id=5/6/12 的 SKU 不会出现在结果中
C. 返回 spu_info 全部记录，无匹配的 sku_name 填 NULL
D. 返回两个表的笛卡尔积

> **【答案】** B
> **【解析】** INNER JOIN 只返回"两表都匹配"的行，spu_id 不存在的 SKU 会被过滤掉。要保留左表全部行应改用 LEFT JOIN（A 是左连接语义），要保留右表用 RIGHT JOIN（C），不加 ON 条件才是笛卡尔积（D）。
> **【思维链】** 看到"INNER JOIN、spu_id 不匹配"关键词 → 联想"内连接只保留匹配行" → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_goods.sql:287`（spu_info 表，真实只插入了 spu 1~4，而 sku_info 中 spu_id 最大到 12）。
> **【举一反三】** 追问：笛卡尔积怎么产生？——JOIN 不带 ON 条件或 ON 恒真，行数为两表行数乘积。

---

### 选择题 3.19（难度：★★）— 知识点：左外连接 LEFT JOIN

**场景**：执行
`SELECT u.username, sa.name, sa.phone_number FROM user_info u LEFT JOIN shipping_address sa ON u.id = sa.user_id;`
用户 productAdmin（id='4'）在 `shipping_address` 中没有收货地址记录。关于该查询结果，下列说法正确的是？

A. productAdmin 这一行不会出现在结果中
B. productAdmin 会出现在结果中，但 sa.name、sa.phone_number 为 NULL
C. 结果行数等于 shipping_address 的行数
D. 左外连接会过滤掉左表中没有匹配的记录

> **【答案】** B
> **【解析】** LEFT JOIN 保留左表全部记录，右表无匹配时相关列填充 NULL。productAdmin 无地址仍会出现在结果中，地址字段为 NULL（B 对，A、D 错）；结果行数 = 左表行数 + 右表重复匹配行数，不是单纯右表行数（C 错）。
> **【思维链】** 看到"LEFT JOIN、没有地址的用户"关键词 → 联想"左表全保留、右表 NULL 填充" → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:75`（user_info 表 id 为 varchar(32)）；`:42`（shipping_address 表 user_id 关联字段，真实数据中 user_id='1' 有两行地址）。
> **【举一反三】** 追问：`LEFT JOIN` 连接条件放在 ON 和 WHERE 的区别？——ON 决定匹配，WHERE 在连接后过滤，放 WHERE 会丢失 NULL 行。

---

### 选择题 3.20（难度：★★）— 知识点：EXPLAIN 执行计划 type 列

**场景**：用 EXPLAIN 分析查询时，type 列反映访问类型。按性能从好到差排列，以下顺序正确的是？

A. ALL → index → range → ref → const → system
B. system → const → eq_ref → ref → range → index → ALL
C. const → system → ref → range → index → ALL
D. range → ref → const → system → index → ALL

> **【答案】** B
> **【解析】** type 访问类型从最优到最差：system（表只有一行）→ const（主键/唯一索引等值）→ eq_ref（唯一索引连接每键一行）→ ref（非唯一索引等值）→ range（索引范围）→ index（全索引扫描）→ ALL（全表扫描）。目标是避免 ALL。
> **【思维链】** 看到"type 列排序"关键词 → 联想项目 EXPLAIN 文档的访问类型表 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/sql/EXPLAIN执行计划详解.sql:27`（type 从好到差排序注释）；`:39`（主键查询 type=const）。
> **【举一反三】** 追问：`WHERE id=1` 主键等值查询 type 是什么？——const，一次定位性能最优。

---

### 选择题 3.21（难度：★★）— 知识点：多行子查询 IN

**场景**：运营想查出"在 `shipping_address` 表中有过收货地址的所有用户"（即 `id` 出现在地址表的 user_id 中）。以下哪个 SQL 正确？

A. `SELECT * FROM user_info WHERE id IN (SELECT user_id FROM shipping_address);`
B. `SELECT * FROM user_info WHERE id = (SELECT user_id FROM shipping_address);`
C. `SELECT * FROM user_info WHERE id > (SELECT user_id FROM shipping_address);`
D. `SELECT * FROM user_info, shipping_address;`

> **【答案】** A
> **【解析】** 子查询返回多行时，等值判断必须用 IN（A 对）；`=` 只能接单行子查询（B 错）；`>` 单行子查询常用比较运算符可配 ANY/ALL（C 错）；D 是两表全连接即笛卡尔积。
> **【思维链】** 看到"出现过地址的所有用户、子查询返回多行"关键词 → 联想多行子查询用 IN → 推导 A 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:42`（shipping_address.user_id 为关联字段，真实有 6 个用户有地址）。
> **【举一反三】** 追问：IN 子查询结果集过大性能差怎么办？——改 JOIN 关联查询替代 IN。

---

### 选择题 3.22（难度：★★）— 知识点：统一响应 Result 与响应码枚举

**场景**：用户下单购买库存为 0 的商品，Service 层抛出 `new BusinessException(ResultCodeEnum.STOCK_SHORTAGE)`。前端最终收到的响应中 code 和 msg 是什么？

A. code=400，msg="请求参数校验失败"
B. code=5001，msg="商品库存不足"
C. code=500，msg="服务器内部异常"
D. code=401，msg="未登录，请先登录"

> **【答案】** B
> **【解析】** `BusinessException` 携带 ResultCodeEnum 的 code/msg，`GlobalExceptionHandler` 中专门的 handler 捕获后返回 `Result.fail(e.getCode(), e.getMessage())`。STOCK_SHORTAGE 定义在 5000~5999 业务码段，code=5001。
> **【思维链】** 看到"库存不足抛业务异常"关键词 → 联想 ResultCodeEnum.STOCK_SHORTAGE=5001 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/mall-common/src/main/java/itcast/cloud/mall/common/constant/ResultCodeEnum.java:32`（STOCK_SHORTAGE(5001)）；`mall-common/.../exception/BusinessException.java:10`；`mall-common/.../advice/GlobalExceptionHandler.java:22`。
> **【举一反三】** 追问：4000~4999 码段代表什么？——用户/登录/Token/权限相关，如 TOKEN_EXPIRED=4001"登录令牌已过期"。

---

### 选择题 3.23（难度：★★）— 知识点：MyBatis-Plus 字段自动填充

**场景**：云商城使用 MyBatis-Plus，`UserInfo` 实体的 `createTime`、`deleted` 字段标记了 `@TableField(fill = FieldFill.INSERT)`。新用户注册执行插入时，以下说法正确的是？

A. 插入和更新时 createTime、updateTime 都会被自动填充
B. `insertFill` 会填充 createTime、updateTime，并把 deleted 默认填充为 0、status 默认填充为 0
C. `updateFill` 会同时更新 createTime 和 updateTime
D. 自动填充功能由分页拦截器实现

> **【答案】** B
> **【解析】** `insertFill` 填充 createTime/updateTime/deleted(0)/status(0)/defaultStatus(1)/payType(0)（B 对）；A 说法太绝对，updateTime 在插入和更新都填，但 createTime 只在插入填；`updateFill` 只更新 updateTime（C 错）；自动填充由 MetaObjectHandler 实现，分页拦截器是 PaginationInnerInterceptor（D 错）。
> **【思维链】** 看到"insertFill 填充哪些字段"关键词 → 联想 AutoFieldFillHandler 的 insertFill 方法体 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/mall-common/src/main/java/itcast/cloud/mall/common/config/MyBatisPlusConfig.java:28`（insertFill 方法）、`:34`（deleted 填充 0）、`:44`（updateFill 只填 updateTime）。
> **【举一反三】** 追问：为什么要用自动填充而不是代码里手动 set？——统一规范，避免漏填；敏感审计字段由框架兜底。

---

### 选择题 3.24（难度：★★★）— 知识点：聚集索引 vs 二级索引（回表）

**场景**：InnoDB 表中 `id` 是主键（聚集索引），另在 `username` 上建了二级索引。执行 `SELECT * FROM user_info WHERE username='zs'` 时，其查询流程是？

A. 直接在二级索引叶子节点取到整行数据返回
B. 通过二级索引找到主键 id，再用主键回聚集索引查整行数据（回表）
C. 先全表扫描再用 username 过滤
D. 二级索引与聚集索引同时扫描后取并集

> **【答案】** B
> **【解析】** 二级索引叶子节点只存"索引列 + 主键值"，不存完整行数据，因此需要拿着主键回到聚集索引的叶子节点再查一次整行，即"回表"。聚集索引叶子节点直接存整行数据且唯一，一个表只能有一个。
> **【思维链】** 看到"二级索引取整行、回表"关键词 → 联想"二级索引叶子存主键 → 回表查行" → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:81`（idx_user_info_username 二级唯一索引）；`docs/sql/EXPLAIN执行计划详解.sql:44`（主键查询 type=const 免回表）。
> **【举一反三】** 追问：如何避免回表？——覆盖索引，让查询列全部包含在索引中。

---

### 选择题 3.25（难度：★★★）— 知识点：B+ 树索引结构原理

**场景**：面试官问"InnoDB 为什么用 B+ 树而不是 B 树做索引？"，以下回答正确的是？

A. B+ 树非叶子节点只存键值，单节点容纳更多键，树更矮，IO 次数更少
B. B+ 树叶子节点用双向链表连接，支持高效的范围查询与排序扫描
C. B+ 树所有数据都在叶子节点，查询任何一行高度一致、性能稳定
D. 以上都对

> **【答案】** D
> **【解析】** B+ 树相对 B 树的三点优势：① 非叶子只存键 → 扇出大、树矮、IO 少；② 叶子链表相连 → 范围查询（如 `price BETWEEN 4000 AND 6000`）顺序扫描即可；③ 数据全部在叶子 → 单行查询性能稳定。故 A/B/C 均正确。
> **【思维链】** 看到"B+树 vs B树"关键词 → 联想"矮胖、叶子链表、全在叶子"三大特性 → 推导 D 正确。
> **【源码印证】** `mall-micro-cloud/docs/sql/EXPLAIN执行计划详解.sql:27`（type 中 range 索引范围扫描的高效性即源于叶子链表）。
> **【举一反三】** 追问：为什么范围查询 B 树不行？——B 树数据分散在各层，范围查询需多次中序遍历回溯。

---

### 选择题 3.26（难度：★★★）— 知识点：EXPLAIN Extra 列（覆盖索引 vs 回表）

**场景**：执行 `EXPLAIN SELECT username, email FROM user_info WHERE username='zs';` 时，Extra 列出现 `Using index`；而执行 `EXPLAIN SELECT * FROM user_info WHERE username='zs';` 时没有该标识。`Using index` 的含义是？

A. 发生了全表扫描
B. 使用了覆盖索引，查询的列全部在索引中，无需回表
C. 索引已失效，SQL 无法执行
D. 表示该查询执行了索引合并

> **【答案】** B
> **【解析】** `Using index` 表示"索引覆盖"：需要查询的列（username、email）都在 `idx_user_info_uen` 索引中，直接从索引叶子取数，免回表。而 `SELECT *` 需要额外列（如 password、note），必须回表取整行，故无该标识。
> **【思维链】** 看到"Using index"关键词 → 联想覆盖索引"查询列全在索引中免回表" → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/sql/EXPLAIN执行计划详解.sql:8`（Extra 列含义）；`docs/db-sql/shop_user.sql:82`（idx_user_info_uen(username,email,nick_name) 覆盖 username+email）。
> **【举一反三】** 追问：Extra 出现 `Using where` 代表什么？——在索引或回表后还要做条件过滤，通常伴随回表。

---

### 选择题 3.27（难度：★★★）— 知识点：复合索引 key_len 精确计算

**场景**：`user_info` 表复合索引 `idx_user_info_uet(username, email, create_time)`，其中 username 为 `varchar(16) utf8mb4` 可空、email 为 `varchar(32) utf8mb4` 可空、create_time 为 `datetime` 可空。当查询同时命中三列时，该索引的 key_len 为多少字节？

A. 64 + 128 + 8 = 200
B. 67 + 131 + 9 = 207
C. 66 + 130 + 8 = 204
D. 70 + 134 + 10 = 214

> **【答案】** B
> **【解析】** 逐列计算：username=16×4+2+1=67；email=32×4+2+1=131；create_time（datetime 定长 8 字节，可空 +1）=9。合计 67+131+9=207。
> **【思维链】** 看到"复合索引 key_len"关键词 → 逐列应用"长度×4 + 变长2 + NULL1" → 67+131+9=207 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:85`（idx_user_info_uet 复合索引定义）；`:76`（username varchar(16)）。
> **【举一反三】** 追问：只命中 username 和 email 两列时 key_len 是多少？——67+131=198，可用于判断优化器实际用了索引的几列。

---

### 选择题 3.28（难度：★★★）— 知识点：覆盖索引

**场景**：商品列表接口高频执行 `SELECT id, sku_name, price FROM sku_info WHERE id > ? LIMIT 10;` 之类的查询。若要最大程度避免回表，最合理的做法是？

A. 全表扫描，不用索引
B. 让查询列尽可能被索引覆盖（如建包含 id、sku_name、price 的复合索引），使 Extra 显示 Using index
C. 把 sku_name 字段长度改短
D. 对 price 加唯一索引

> **【答案】** B
> **【解析】** 覆盖索引 = 查询所需列全部包含在索引中，直接从索引读，免回表。对高频列建针对性复合索引是最直接的优化手段（B 对）；A 是倒退；C 与覆盖无关；D 唯一索引对 price 不适用且业务不允许重复。
> **【思维链】** 看到"避免回表"关键词 → 联想覆盖索引 Using index → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/sql/EXPLAIN执行计划详解.sql:8`（Extra 列 Using index=覆盖索引说明）；`docs/db-sql/shop_goods.sql:235`（sku_info 含 id/sku_name/price）。
> **【举一反三】** 追问：覆盖索引的代价？——索引占用更多空间、写放大，应只对高频查询列建。

---

### 选择题 3.29（难度：★★★）— 知识点：索引失效进阶（or 连接 / 范围右侧失效）

**场景**：复合索引 `idx_user_info_uen(username, email, nick_name)`。以下哪个查询的**索引使用情况**描述正确？

A. `WHERE username='zs' OR status=1`：status 无索引，or 连接导致整体退化为全表扫描
B. `WHERE username='zs' AND email>'a@163.com' AND nick_name='张三'`：三列都能用上索引
C. `WHERE username='zs' AND email='zs@123.com'`：只有 username 用上索引
D. `WHERE email='zs@123.com'`：能完整使用该复合索引

> **【答案】** A
> **【解析】** or 连接中若存在无索引列，无法合并索引扫描，退化为全表扫描（A 对）。范围查询右侧列失效：B 中 email 是范围条件，其右侧的 nick_name 无法再用索引（B、C 错）；D 缺最左列 username，索引整体失效。
> **【思维链】** 看到"or 连接、范围右侧列失效"关键词 → 联想两大索引失效场景 → 推导 A 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:82`（idx_user_info_uen 复合索引）、`:84`（idx_user_info_deleted 单列索引，无 status 索引）。
> **【举一反三】** 追问：`WHERE username='zs' OR username='abc'` 会失效吗？——同为索引列时优化器可做 index merge，但建议用 IN 替代。

---

### 选择题 3.30（难度：★★★）— 知识点：索引设计原则

**场景**：评审 `user_info` 表索引设计时，发现存在 `idx_user_info_uen(username, email, nick_name)` 与 `idx_user_info_uen1(username, email, nick_name)` 两个完全重复的索引，且 `deleted` 列也单独建了索引。以下哪个做法**不合理**？

A. 删除完全重复的 idx_user_info_uen1，保留一个复合索引
B. 对 where/order by/group by 高频字段建索引，选择区分度高的列
C. 给表中所有列都单独建立索引，保证任何查询都能命中
D. 字符串列考虑前缀索引，控制单表索引数量

> **【答案】** C
> **【解析】** 索引不是越多越好：会占用存储、拖慢写入，且优化器可能选错。正确原则是"数据量大且查询频繁的表、按查询条件选列、选区分度高的列、联合索引替代冗余单列、控制数量、尽量 NOT NULL"（A、B、D 均合理）；给所有列建索引是典型的过度索引（C 不合理）。
> **【思维链】** 看到"重复索引、给所有列建索引"关键词 → 联想索引设计原则"宁缺毋滥、控制数量" → 推导 C 为不合理做法。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:82` 与 `:86`（idx_user_info_uen 与 idx_user_info_uen1 两个完全重复的复合索引，真实存在的冗余）。
> **【举一反三】** 追问：为什么要控制单表索引数量？——每个索引都是一棵 B+ 树，写入时要维护多棵树，过多索引放大写开销。

---

### 选择题 3.31（难度：★★★）— 知识点：右外连接 RIGHT JOIN

**场景**：执行
`SELECT sa.name, u.username FROM shipping_address sa RIGHT JOIN user_info u ON sa.user_id = u.id;`
关于该 RIGHT JOIN 与 LEFT JOIN 的区别，下列说法正确的是？

A. 结果与 `user_info LEFT JOIN shipping_address` 的查询目标等价，都是返回所有用户、无地址者字段为 NULL
B. RIGHT JOIN 只返回右表中有匹配地址的用户
C. 结果行数等于 shipping_address 的行数
D. 与 INNER JOIN 结果完全相同

> **【答案】** A
> **【解析】** RIGHT JOIN 以右表（user_info）为主，保留右表全部记录，左表无匹配填 NULL，与 `user_info LEFT JOIN shipping_address` 语义等价（A 对）。INNER JOIN 会丢弃无地址用户（D 错）；结果行数 = 右表行数 + 左表重复匹配行（C 错）；B 描述的是内连接行为。
> **【思维链】** 看到"RIGHT JOIN 保留哪边"关键词 → 联想"以右表为准、左表 NULL 填充" → 推导 A 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:42`（shipping_address 地址表）；`:75`（user_info 用户表，id='4' 的 productAdmin 无地址）。
> **【举一反三】** 追问：实际项目中右连接用得多吗？——少，可通过调整表书写顺序用 LEFT JOIN 表达，可读性更好。

---

### 选择题 3.32（难度：★★★）— 知识点：子查询 ANY / ALL

**场景**：Redmi 10X（spu_id=2）的 SKU 价格为 {999, 999, 1299, 1299}。执行
`SELECT * FROM sku_info WHERE price > ANY (SELECT price FROM sku_info WHERE spu_id = 2);`
该查询返回的是"价格大于多少"的商品？

A. 大于 1299（最大值）
B. 大于 999（最小值）
C. 大于等于 999 的所有商品
D. 大于平均值 1149 的商品

> **【答案】** B
> **【解析】** `> ANY` 表示"大于子查询结果中的任意一个" = 大于最小值，即 `> 999`（B 对）；`> ALL` 才是大于最大值 1299（A 对应 ALL 语义）。C 多了等值语义，D 是 AVG 子查询不是 ANY/ALL。
> **【思维链】** 看到"> ANY 与 > ALL"关键词 → 联想"ANY=任一(最小值)、ALL=所有(最大值)" → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_goods.sql:239`（sku_info 表 spu_id 字段）；真实数据 spu_id=2 的价格 999/1299。
> **【举一反三】** 追问：`= ANY` 等价于什么？——等价于 IN；`<> ALL` 等价于 NOT IN。

---

### 选择题 3.33（难度：★★★）— 知识点：GROUP_CONCAT 与 DISTINCT

**场景**：运营需要在一行里列出"每个品牌下的所有 SKU 名称，用顿号连接"，同时想知道 `sku_info` 表里一共有几个不同的品牌。应分别使用？

A. `GROUP_CONCAT(sku_name)` + `COUNT(DISTINCT brand_id)`
B. `SUM(sku_name)` + `COUNT(brand_id)`
C. `CONCAT(sku_name)` + `MAX(brand_id)`
D. `GROUP_CONCAT(sku_name)` + `DISTINCT(brand_id)`

> **【答案】** A
> **【解析】** 分组内多行拼接成字符串用 `GROUP_CONCAT`（可配 SEPARATOR），统计不重复品牌用 `COUNT(DISTINCT brand_id)`。SUM 只对数值，CONCAT 只能拼接单行两列，DISTINCT 是关键字不能单独当函数用。
> **【思维链】** 看到"拼接+去重计数"关键词 → 联想 GROUP_CONCAT 与 COUNT(DISTINCT) → 推导 A 正确。
> **【源码印证】** `mall-micro-cloud/docs/db-sql/shop_goods.sql:236`（sku_info 表 brand_id 字段，真实有 4 个品牌：小米/Apple/华为/TCL）。
> **【举一反三】** 追问：`GROUP_CONCAT` 默认拼接符是什么？——逗号，可用 `SEPARATOR '、'` 自定义。

---

### 选择题 3.34（难度：★★★）— 知识点：全局异常处理匹配优先级

**场景**：请求参数校验失败时 Spring 抛出 `MethodArgumentNotValidException`，而 Service 层主动抛 `BusinessException` 时，`GlobalExceptionHandler` 中同时存在：
```java
@ExceptionHandler(BusinessException.class)
@ExceptionHandler(MethodArgumentNotValidException.class)
@ExceptionHandler(Exception.class)
```
Spring 如何决定由哪个 handler 处理？

A. 总是交给 @ExceptionHandler(Exception.class) 兜底处理
B. 按异常继承链选择最精确匹配的处理器，BusinessException 归 businessException、参数校验归 validException，未知异常才走兜底
C. 三个 handler 同时执行，取最后一个结果
D. 随机选择其中一个处理器

> **【答案】** B
> **【解析】** Spring 根据异常类型的继承关系选择"最具体"的匹配处理器：BusinessException 命中 businessException，MethodArgumentNotValidException 命中 validException，只有未被特殊处理的其他异常才落到 Exception 兜底。这也是为什么业务异常不会 500 而是携带业务码。
> **【思维链】** 看到"多个 @ExceptionHandler 怎么选"关键词 → 联想"最精确匹配优先、兜底最后" → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/mall-common/src/main/java/itcast/cloud/mall/common/advice/GlobalExceptionHandler.java:22`（businessException）、`:31`（validException）、`:43`（Exception 兜底）。
> **【举一反三】** 追问：没有兜底 Exception 会怎样？——异常会直接冒泡，前端拿到非 Result 结构的错误响应，破坏统一响应规范。

---

### 选择题 3.35（难度：★★★）— 知识点：MyBatis-Plus 非法 SQL 拦截器

**场景**：测试同学误执行了不带 WHERE 的 `UPDATE user_info SET status = 1;`（想把所有用户禁用），但被 mall-common 配置的非法 SQL 拦截器拦截，未造成数据灾难。该拦截器的正确说法是？

A. 它是分页拦截器 PaginationInnerInterceptor，用于自动分页
B. 它是 IllegalSQLInnerInterceptor，可拦截全表更新/删除、超长 SQL 等危险语句
C. 它只对 SELECT 生效
D. 它是自动填充字段的 MetaObjectHandler

> **【答案】** B
> **【解析】** `IllegalSQLInnerInterceptor` 用于拦截全表 UPDATE/DELETE、检测非法 SQL（如多语句执行），从源头防止"忘记 WHERE"等事故（B 对）。分页是 PaginationInnerInterceptor（A 错），自动填充是 AutoFieldFillHandler（D 错）。
> **【思维链】** 看到"拦截全表更新"关键词 → 联想 IllegalSQLInnerInterceptor 防全表更新/删除 → 推导 B 正确。
> **【源码印证】** `mall-micro-cloud/mall-common/src/main/java/itcast/cloud/mall/common/config/MyBatisPlusConfig.java:56`（interceptor.addInnerInterceptor(new IllegalSQLInnerInterceptor())）。
> **【举一反三】** 追问：拦截器执行顺序？——MybatisPlusInterceptor 按添加顺序执行，分页拦截器一般放前面。

---

# 二、简答题（共 8 题）

### 简答题 3.36（难度：★★★）— 知识点：Entity / DTO / VO 领域模型划分

**【STAR 场景】**
- **Situation**：云商城用户模块，后端从 `user_info` 表查出用户数据，前端用户列表页需要显示"用户名、昵称、状态中文描述（正常/禁用/锁定）"。
- **Task**：既要保证 `password` 等敏感字段绝不泄露到前端，又要让接口返回对前端友好的数据形态。
- **Action**：按"Entity → DTO → VO"三层模型设计——`UserInfo` Entity 用 MyBatis-Plus 注解 `@TableName("user_info")` 映射数据库行，保留 `password` 字段仅供内部使用；`UserInfoDTO` 去掉 `password`，重写 `getStatus()` 把数字状态转成中文；返回给前端的 VO 再附加 `statusDesc` 等展示字段。
- **Result**：前端拿到的是干净、可读的数据，密码零泄露；改表结构只动 Entity，改展示只动 VO，互不影响。

**【参考答案】**
领域模型我分成三层：Entity（PO）是持久化对象，一个类对应一张表的一行，字段与数据库列一一对应，可以包含 password 这类敏感字段，但它只存在于服务端内部，绝不会出现在 Controller 的返回值里；DTO 是数据传输对象，用于 Service 之间、服务之间和前后端之间传递，会去掉敏感字段，比如我们的 UserInfoDTO 就没有 password，还把数字 status 转成了"正常/禁用"这样的中文；VO 是视图对象，专门面向前端展示，可以在 DTO 基础上追加 statusDesc 这类展示字段。在云商城项目里，`UserInfo` 实体直接映射 `user_info` 表，`UserInfoDTO` 重写 getStatus 返回中文描述，前端页面字段变了我们只改 VO，数据库加了列我们只改 Entity，三层各改各的，互不污染。这也是分层架构里"单一职责"和"面向接口编程"的落地。

**【思维链】**
1. 为什么分三层？——Entity 绑死表结构且有敏感字段，直接暴露会把密码泄露给前端，且表结构一变前端就崩。
2. 核心区别？——Entity 对库、DTO 对内、VO 对前端；越往外层越"安全"、越"展示化"。
3. 踩过什么坑？——以前图省事直接把 Entity 序列化返回，接口里带出 password 字段，被安全扫描发现后紧急整改。

**【源码印证】** `mall-micro-cloud/mall-services/mall-user-service/src/main/java/itcast/cloud/mall/services/user/domain/entity/UserInfo.java:33`（Entity 含 password）；`mall-micro-cloud/mall-api/src/main/java/itcast/cloud/mall/api/user/dto/UserInfoDTO.java:30`（DTO 去 password、getStatus 返回中文）。
**【延伸考点】** 追问：Entity 和 DTO 字段能完全一样吗？——可以，但为了职责边界建议仍然分层；追问：如何避免手工写转换代码？——用 MapStruct/BeanUtils 自动转换。

---

### 简答题 3.37（难度：★★★）— 知识点：InnoDB 为什么选择 B+ 树索引

**【STAR 场景】**
- **Situation**：云商城 `sku_info` 表几万行商品数据，按价格区间查询、按创建时间排序是高频操作，全表扫描慢到秒级。
- **Task**：为商品检索选一种高效且支持范围查询的索引数据结构。
- **Action**：选用 InnoDB 的 B+ 树索引，并为 `price`、`create_time` 等高频条件列建索引；线上配合 EXPLAIN 验证 type 从 ALL 提升到 range。
- **Result**：范围查询从全表扫描优化为索引范围扫描，商品筛选接口耗时从 800ms 降到 20ms 以内。

**【参考答案】**
InnoDB 选 B+ 树而不选 B 树或哈希，主要是三点：第一，B+ 树的非叶子节点只存索引键不存数据，一个节点能容纳的键更多，整棵树更矮，而 InnoDB 一次磁盘 IO 固定读一个页（默认 16KB），树矮就意味着一次查询的磁盘 IO 次数少，性能更稳定；第二，B+ 树的所有数据都集中在叶子节点，并且叶子节点用双向链表串联起来，做范围查询（比如价格在 4000 到 6000 之间）和排序时，只要定位到起点就能顺着链表顺序扫过去，不用像 B 树那样反复回溯中序遍历；第三，数据全在叶子，意味着无论查哪一行走的层数都一样，查询耗时稳定，不会像 B 树那样有的行在高层、有的在底层导致性能抖动。哈希索引虽然等值查询 O(1)，但不支持范围查询和排序，所以 InnoDB 主索引默认用 B+ 树。

**【思维链】**
1. 为什么选 B+ 树？——矮胖树减少磁盘 IO；叶子链表天然支持范围查询；全在叶子保证查询稳定。
2. 核心原理？——非叶子只存键（扇出大）+ 叶子存数据并双向链表相连。
3. 踩过什么坑？——一开始纠结要不要上哈希索引，测了范围查询直接退化，回归 B+ 树。

**【源码印证】** `mall-micro-cloud/docs/sql/EXPLAIN执行计划详解.sql:27`（range 索引范围扫描语义，B+ 树叶子链表支撑）；`docs/db-sql/shop_goods.sql:236`（sku_info 的 price 字段）。
**【延伸考点】** 追问：索引高度一般几层？——千万级数据也就 3~4 层；追问：哈希索引什么时候用？——Memory 引擎或缓存型等值查询场景。

---

### 简答题 3.38（难度：★★★）— 知识点：复合索引与最左前缀法则（含冗余索引坑）

**【STAR 场景】**
- **Situation**：`user_info` 表查询多按"用户名+邮箱+昵称"组合条件，但数据库里存在 `idx_user_info_uen` 与 `idx_user_info_uen1` 两个字段一模一样的复合索引。
- **Task**：设计合理的复合索引，并确保查询能走索引。
- **Action**：保留一个 `(username, email, nick_name)` 复合索引，删除完全重复的那个；执行计划验证查询 `WHERE username=? AND email=?` 能命中索引且 key_len 符合预期。
- **Result**：索引从 6 个瘦身到 5 个，写入性能不再被冗余 B+ 树拖累，查询均走最左前缀。

**【参考答案】**
复合索引遵循最左前缀法则：索引 `(username, email, nick_name)` 相当于同时支持 `username`、`(username,email)`、`(username,email,nick_name)` 三种最左前缀查询，但查询如果跳过最左列、直接从 email 或 nick_name 开始，索引就完全失效。设计时我把最常作为等值条件的列放最前面，范围条件列放后面，因为"范围查询右侧的列会失效"——比如 `WHERE username='zs' AND email>'a@163.com' AND nick_name='张三'` 中，email 用了范围，nick_name 就用不到索引了。另外我特别检查了重复索引：`idx_user_info_uen` 和 `idx_user_info_uen1` 三列完全一样，属于纯冗余，每棵索引都是一棵 B+ 树，写入时要多维护一棵树，果断删掉。最后用 `EXPLAIN` 看 key_len：只命中 username 时是 67，三列全命中是 207，能精确反推优化器实际用了索引的几列，验证最左前缀是否生效。

**【思维链】**
1. 为什么强调最左前缀？——复合索引只能从左往右连续匹配，最左列缺失整体失效。
2. 核心原理？——B+ 树先按第一列排序、再按第二列排序，跳列就失去了有序性。
3. 踩过什么坑？——发现两个完全一样的复合索引，原来是无脑复制历史脚本造成的，删冗余后写入明显变快。

**【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:82` 与 `:86`（idx_user_info_uen 与 idx_user_info_uen1 完全重复的复合索引）；`:76`（username varchar(16)）。
**【延伸考点】** 追问：范围查询右侧列失效怎么破？——调整列顺序让范围列在最后，或用两个索引分别服务；追问：OR 条件怎么办？——拆成 UNION 或改成 IN。

---

### 简答题 3.39（难度：★★★）— 知识点：慢 SQL 排查与 EXPLAIN 执行计划

**【STAR 场景】**
- **Situation**：云商城后台商品列表接口偶发超时，慢查询日志显示一条 `SELECT * FROM sku_info WHERE sku_name LIKE '%小米%'` 执行了 3 秒。
- **Task**：定位慢的原因并优化。
- **Action**：用 `EXPLAIN` 分析——发现 type 是 ALL（全表扫描）、rows 是整表行数；原因是头部模糊 `%` 导致索引失效。优化为：先把 sku_name 去掉头部通配符（`LIKE '小米%'` 可走索引），或为 `sku_name` 建前缀索引，业务上再配合 Redis 缓存热词搜索结果。
- **Result**：EXPLAIN 中 type 从 ALL 变成 range/ref，rows 从几万降到几十，接口耗时降到百毫秒内。

**【参考答案】**
排查慢 SQL 我一般四步走。第一步看慢查询日志，捞出执行时间超阈值的那条 SQL；第二步用 `EXPLAIN` 分析执行计划，重点看三列：type 是访问类型，从好到差依次是 system、const、eq_ref、ref、range、index、ALL，出现 ALL 基本就是全表扫描要重点优化；rows 是预估扫描行数，行数越大越危险；Extra 列如果出现 `Using filesort`（外部排序）或 `Using temporary` 也要警惕。第三步对照索引看失效原因，比如这条 SQL 是 `LIKE '%小米%'`，`%` 在头部 B+ 树无法确定起点，索引必然失效，退化成全表扫描。第四步针对性优化：改写为 `LIKE '小米%'` 走索引范围扫描；如果必须支持中间模糊匹配，就考虑前缀索引、倒排索引或者上 ES。云商城商品表就真实发生过这种头部模糊导致的慢查询，改完 SQL 后执行计划 type 从 ALL 变 range，性能提升了一个数量级。

**【思维链】**
1. 为什么用 EXPLAIN？——它能直接给出 type/rows/Extra 等执行成本指标，是慢 SQL 定位的第一工具。
2. 核心原理？——type=ALL 意味着没用索引，rows 大意味着扫描多，Extra 暴露排序/临时表开销。
3. 踩过什么坑？——只看 SQL 不看执行计划，凭感觉加索引，结果索引没被选中，白加。

**【源码印证】** `mall-micro-cloud/docs/sql/EXPLAIN执行计划详解.sql:27`（type 访问类型排序）；`:8`（Extra 列说明）；`docs/db-sql/shop_goods.sql:242`（sku_name varchar(128) 大字段，头部模糊易失效）。
**【延伸考点】** 追问：`Using filesort` 怎么优化？——让 ORDER BY 列走索引天然有序；追问：索引没被选中的原因？——区分度低或统计信息过期，可 ANALYZE TABLE 刷新。

---

### 简答题 3.40（难度：★★★）— 知识点：覆盖索引避免回表

**【STAR 场景】**
- **Situation**：用户管理列表页高频执行 `SELECT username, email, create_time FROM user_info WHERE username = ?`，虽然走了二级索引，但每次都要回表查整行。
- **Task**：让查询不需要回聚集索引取完整行。
- **Action**：构建覆盖这两个字段的复合索引，使查询列全部落在索引叶子节点上，用 EXPLAIN 验证 Extra 出现 `Using index`。
- **Result**：查询只扫描索引页，省掉回表的随机 IO，列表接口整体吞吐提升明显。

**【参考答案】**
覆盖索引指的是"查询需要的列全部包含在某个索引里"，这样二级索引的叶子节点就能直接提供结果，不需要拿主键再回聚集索引查整行数据。判断标准就是 EXPLAIN 的 Extra 列出现 `Using index`。以 user_info 的复合索引 `(username, email, create_time)` 为例，查询 `SELECT username, email, create_time FROM user_info WHERE username='zs'` 时，这三列都在索引里，直接扫索引就够，Extra 显示 `Using index`；而 `SELECT *` 需要 password、note 等不在索引里的列，就必须回表。实现上我优先让高频、查询列少、且常在 WHERE 里出现的场景吃覆盖索引，比如列表页固定返回的几列，就按"查询列 + 等值条件列"设计复合索引。代价是索引占空间、写入时维护成本更高，所以只对访问频率最高的查询做，不盲目堆。

**【思维链】**
1. 为什么能省时间？——二级索引叶子存"索引列+主键"，查询列都在叶子就直接返回，省一次聚集索引随机 IO。
2. 核心原理？——Extra 的 `Using index` 就是覆盖索引的标志。
3. 踩过什么坑？——一开始 `SELECT *` 想覆盖，发现列太多索引臃肿，后来收敛成固定列查询才能用上。

**【源码印证】** `mall-micro-cloud/docs/sql/EXPLAIN执行计划详解.sql:8`（Extra 列 Using index 说明）；`mall-micro-cloud/docs/db-sql/shop_user.sql:85`（idx_user_info_uet(username,email,create_time)）。
**【延伸考点】** 追问：覆盖索引能覆盖所有查询吗？——不能，列越多索引越大，要权衡；追问：回表一定坏吗？——小表上回表开销可接受，数据量大才明显。

---

### 简答题 3.41（难度：★★★）— 知识点：内连接 vs 左外连接 vs 右外连接的应用场景

**【STAR 场景】**
- **Situation**：云商城需要两个报表：①"哪些用户有收货地址"（只要匹配上的）；②"所有用户及其收货地址，没地址的用户也要列出"。
- **Task**：用正确的 JOIN 类型分别实现两个需求。
- **Action**：需求①用 `INNER JOIN`（user_info JOIN shipping_address）；需求②用 `LEFT JOIN`（user_info LEFT JOIN shipping_address，无地址用户地址列补 NULL）。
- **Result**：两个查询返回的行数完全符合预期——内连接只回 6 个有地址的用户，左连接返回全部用户，productAdmin 等无地址用户的地址字段为 NULL。

**【参考答案】**
三者的核心区别在"保留哪边"：内连接（INNER JOIN）只返回两表都匹配的行，适合"只要关联成功的数据"，比如查"有收货地址的用户"，内连接后没有地址的用户直接被过滤；左外连接（LEFT JOIN）以左表为准，左表全部保留，右表匹配不上的列用 NULL 填充，适合"主数据全要、从数据可有可无"，比如"所有用户以及他们的地址"，即使 productAdmin 没有地址这一行也必须出现；右外连接（RIGHT JOIN）以右表为准，语义和 LEFT JOIN 对称，项目中用得少，通常把表换个书写顺序改写成 LEFT JOIN 提升可读性。云商城用户表（user_info）和地址表（shipping_address）就是典型例子：内连接只返回 6 个有地址的用户，左连接返回全部 13 个用户，没地址的用户地址字段为 NULL。另外注意连接条件放 ON，过滤条件放 WHERE，否则把过滤条件写进 WHERE 会先连接后过滤，把本应保留的 NULL 行又筛没了。

**【思维链】**
1. 为什么选 LEFT JOIN？——需求明确"主表全要"，左表为主记录，副表数据可缺。
2. 核心原理？——LEFT 保左表、RIGHT 保右表、INNER 只留交集；无匹配补 NULL。
3. 踩过什么坑？——把连接过滤条件误放 WHERE，导致无地址用户被过滤掉，报表行数不对。

**【源码印证】** `mall-micro-cloud/docs/db-sql/shop_user.sql:75`（user_info 用户表）；`:42`（shipping_address 地址表，真实 user_id='1' 有 2 条地址、id='4' 无地址）。
**【延伸考点】** 追问：JOIN 之后还想过滤主表条件怎么办？——条件放 WHERE，主表行会保留但副表字段为 NULL；追问：多表 JOIN 性能怎么查？——看 EXPLAIN 的 type 是否出现 eq_ref/ref。

---

### 简答题 3.42（难度：★★★）— 知识点：Docker 容器化部署云商城

**【STAR 场景】**
- **Situation**：云商城产品服务要部署到生产服务器，环境差异导致"本地能跑、线上起不来"。
- **Task**：通过 Docker 镜像实现"一次构建，到处运行"，并保证数据持久化与进程守护。
- **Action**：编写 Dockerfile（FROM openjdk:17 + COPY 配置与 JAR + CMD 启动）；构建镜像后用 `docker run -d -p 8080:8080 -v /data/logs:/app/logs -e SPRING_PROFILES_ACTIVE=prod --restart always` 启动；用 `docker ps`、`docker logs -f`、`docker exec` 排查问题。
- **Result**：服务容器化部署成功，重启服务器后容器自动拉起，日志持久化到宿主机。

**【参考答案】**
容器化部署我分三步。第一步写 Dockerfile：所有 Dockerfile 必须 `FROM` 一个基础镜像，云商城商品服务用 `FROM openjdk:17`；然后 `COPY` 把 application.yml 配置和构建好的 JAR 包复制进镜像并重命名为 app.jar；`CMD ["java","-jar","app.jar"]` 定义启动命令，CMD 可以被 docker run 后面的参数覆盖，生产环境建议 ENTRYPOINT+CMD 组合把主命令和默认参数分开；再加 WORKDIR 设置工作目录、EXPOSE 声明端口增强文档性。第二步构建与运行：`docker build -t mall-product .` 构建镜像，`docker run -d --name mall-product -p 8080:8080 -v /data/logs:/app/logs -e SPRING_PROFILES_ACTIVE=prod --restart always mall-product` 启动，其中 `-p` 是"宿主机端口:容器端口"端口映射，`-v` 目录挂载让日志落盘不丢，`-e` 注入环境变量切换 prod 配置，`--restart always` 保证服务器重启后容器自动拉起，很适合生产。第三步日常运维：`docker ps` 看运行状态、`docker logs -f` 看日志、`docker exec -it 容器 /bin/bash` 进容器排查，端口占用就检查宿主机的 `-p` 映射是否冲突。

**【思维链】**
1. 为什么用 Docker？——镜像把运行环境（JDK、依赖、配置）一起打包，消除环境差异。
2. 核心原理？——分层镜像 + 只读层共享；容器是镜像运行实例，删容器不影响镜像和挂载数据。
3. 踩过什么坑？——忘记 `-v` 挂载，容器删掉日志全丢；`-p` 端口被占导致启动失败。

**【源码印证】** `mall-micro-cloud/docs/docker/09-Docker容器化部署全指南.md:210`（MySQL 容器部署命令）、`:311`（FROM openjdk:17）、`:321`（CMD 启动命令）、`:336`（CMD 可被覆盖、建议 ENTRYPOINT+CMD）。
**【延伸考点】** 追问：镜像构建慢怎么优化？——多阶段构建、基础镜像分层缓存；追问：多个微服务怎么编排？——Docker Compose 用 YAML 声明服务与依赖。

---

### 简答题 3.43（难度：★★★）— 知识点：统一响应 + 全局异常处理体系

**【STAR 场景】**
- **Situation**：云商城接口返回格式不统一——有的返回对象、有的返回 String、出错时有的返回 500 有的直接堆栈抛给前端。
- **Task**：建立一套"所有接口统一返回 Result + 异常统一拦截"的规范。
- **Action**：mall-common 提供 `Result<T>(code/msg/data)` 统一响应体；`GlobalResponseAdvice` 实现 ResponseBodyAdvice 自动把 Controller 返回值包装成 Result（String 特殊处理成 JSON 字符串）；`GlobalExceptionHandler` 集中处理 BusinessException、参数校验、404、权限异常和未知异常；业务侧抛 `BusinessException` 携带 ResultCodeEnum 业务码。
- **Result**：前端只认 code/msg/data 一种结构，异常场景响应码语义化（400/401/403/404/500/4001/5001），联调效率大幅提升。

**【参考答案】**
我理解这套体系的核心是"响应统一 + 异常收敛"。响应统一靠 `Result<T>`，三个字段 code/msg/data，配 `success()`/`fail()` 工厂方法；但要做到零侵入，用 `GlobalResponseAdvice` 实现 ResponseBodyAdvice，在 `beforeBodyWrite` 里把 Controller 返回值自动包成 Result，其中 String 类型要特殊处理——直接包装会被当成 JSON 解析出错，所以先 `JSON.toJSONString(Result.success(body))` 转成 JSON 字符串；同时跳过 OpenAPI/Swagger 路径，避免污染接口文档。异常收敛靠 `GlobalExceptionHandler`：业务异常 `BusinessException` 携带自定义 code 由专门 handler 返回 `Result.fail(e.getCode(), e.getMessage())`；参数校验 `MethodArgumentNotValidException` 返回 400 和具体字段错误；404、权限异常、未知异常都有对应兜底，保证任何路径抛出的异常最终都变成规范的 Result 而不是堆栈。响应码设计成三段：1~999 是 HTTP 标准码（200 成功/400 参数/401 未登录/403 无权限/404 不存在/500 服务器异常），4000~4999 是用户登录 Token 权限码（如 4001 token 过期），5000~5999 是业务数据码（如 5001 库存不足）。这样前端只要根据 code 段就能做统一拦截跳转。

**【思维链】**
1. 为什么做统一响应？——前后端联调只认一种结构，异常语义化，减少"为什么格式不一样"的沟通成本。
2. 核心原理？——ResponseBodyAdvice 自动包装 + @RestControllerAdvice 集中异常处理 + 响应码分段。
3. 踩过什么坑？——Controller 返回 String 直接包装会报 JSON 解析错误，必须单独处理；Swagger 路径被包装后文档渲染异常，要排除。

**【源码印证】** `mall-micro-cloud/mall-common/src/main/java/itcast/cloud/mall/common/vo/Result.java:15`（build 方法）、`:27`（success(T data)）；`mall-common/.../advice/GlobalResponseAdvice.java:27`（String 特殊处理）、`:35`（跳过 OpenAPI 路径）；`mall-common/.../advice/GlobalExceptionHandler.java:22`（业务异常）、`:31`（参数校验）、`:43`（兜底）；`mall-common/.../constant/ResultCodeEnum.java:16`（200 码段）、`:32`（5001 库存不足）。
**【延伸考点】** 追问：返回 Boolean 怎么处理？——beforeBodyWrite 里 `body instanceof Boolean` 直接返回 `Result.success()`（不带 data）；追问：前后端约定 code 段怎么落地？——前端封装 axios 拦截器，按 401 跳登录、5001 弹提示。

---

# 三、题库统计

| 题型 | 题量 | 难度分布 |
| --- | --- | --- |
| 选择题 | 35 题（3.1 ~ 3.35） | ★ 7 题（20%）｜★★ 16 题（45%）｜★★★ 12 题（35%） |
| 简答题 | 8 题（3.36 ~ 3.43） | ★★★ 8 题 |
| **合计** | **43 题** | — |

> **知识点覆盖核对**：分层架构（3.1/3.9）｜Entity-DTO-VO（3.8/3.36）｜Docker 命令（3.2/3.10/3.42）｜Dockerfile 指令（3.11）｜SQL 增删改查（3.3/3.4）｜LIKE（3.5）｜LIMIT 分页（3.6）｜聚合函数（3.7/3.14）｜GROUP BY+HAVING（3.13）｜ORDER BY（3.14）｜逻辑操作符与 BETWEEN（3.12）｜B+ 树索引（3.25/3.37）｜聚集索引 vs 二级索引（3.24）｜EXPLAIN 执行计划（3.20/3.26/3.39）｜索引长度计算（3.15/3.27）｜最左前缀法则（3.16/3.38）｜覆盖索引（3.26/3.28/3.40）｜索引失效（3.17/3.29）｜索引设计原则（3.30）｜内连接/左外连接/右外连接（3.18/3.19/3.31/3.41）｜子查询（3.21/3.32）｜统一响应与异常处理（3.22/3.34/3.43）｜自动填充与非法 SQL 拦截（3.23/3.35）。
