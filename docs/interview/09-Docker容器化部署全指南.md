# Docker容器化部署全指南——云商城实训项目Docker命令精讲

> 本文档基于云商城实训项目（mall-micro-cloud）的Docker部署实践编写，涵盖Docker基础操作、Dockerfile编写、Docker Compose编排、中间件容器化部署及Linux系统配置等全链路知识，适合Java后端开发人员学习容器化部署技能。

---

## 学习目标

通过本文档的学习，读者将能够：

| 目标领域 | 具体能力 |
|---------|---------|
| **Docker基础操作** | 掌握Docker的安装、配置、镜像拉取、容器运行与生命周期管理 |
| **Dockerfile编写** | 理解Dockerfile核心指令，能够为Java微服务编写Dockerfile |
| **Docker Compose编排** | 掌握多容器编排工具，能够一键启动微服务集群 |
| **中间件容器化部署** | 熟练部署Nacos、Sentinel、MongoDB、Seata、RocketMQ、Redis等企业级中间件 |
| **数据持久化与配置管理** | 理解volume、bind mount、tmpfs等持久化机制，掌握配置文件挂载技巧 |
| **Linux系统调优** | 掌握虚拟内存配置、磁盘扩容等基础设施运维技能 |
| **故障排查与最佳实践** | 掌握容器日志查看、配置拷贝、网络配置等常见运维操作 |

---

## 目录

- [第一章 Docker基础](#第一章-docker基础)
  - [1.1 Docker安装](#11-docker安装)
  - [1.2 配置国内镜像加速器](#12-配置国内镜像加速器)
- [第二章 镜像管理](#第二章-镜像管理)
  - [2.1 查看本地镜像](#21-查看本地镜像)
  - [2.2 删除镜像](#22-删除镜像)
- [第三章 容器管理](#第三章-容器管理)
  - [3.1 运行容器](#31-运行容器)
  - [3.2 进入容器](#32-进入容器)
  - [3.3 docker run常用参数对比表](#33-docker-run常用参数对比表)
  - [3.4 重启策略对比表](#34-重启策略对比表)
- [第四章 Dockerfile指令详解](#第四章-dockerfile指令详解)
  - [4.1 单体服务Dockerfile示例](#41-单体服务dockerfile示例)
  - [4.2 OpenResty/Nginx Dockerfile示例](#42-openrestynginx-dockerfile示例)
  - [4.3 Dockerfile常用指令对比表](#43-dockerfile常用指令对比表)
- [第五章 Docker Compose编排](#第五章-docker-compose编排)
  - [5.1 Docker Compose安装](#51-docker-compose安装)
  - [5.2 Docker Compose启动](#52-docker-compose启动)
  - [5.3 docker-compose.yml常用配置项对比表](#53-docker-composeyml常用配置项对比表)
- [第六章 中间件容器化部署](#第六章-中间件容器化部署)
  - [6.1 Nacos注册中心](#61-nacos注册中心)
  - [6.2 Sentinel仪表盘](#62-sentinel仪表盘)
  - [6.3 MongoDB数据库](#63-mongodb数据库)
  - [6.4 Seata分布式事务](#64-seata分布式事务)
  - [6.5 RocketMQ消息队列](#65-rocketmq消息队列)
  - [6.6 Redis Stack缓存](#66-redis-stack缓存)
  - [6.7 各中间件容器资源分配对比表](#67-各中间件容器资源分配对比表)
- [第七章 数据持久化方式对比](#第七章-数据持久化方式对比)
- [第八章 Linux系统配置](#第八章-linux系统配置)
  - [8.1 虚拟内存（Swap）配置](#81-虚拟内存swap配置)
- [附录 常见问题与解决方案](#附录-常见问题与解决方案)

---

## 第一章 Docker基础

### 1.1 Docker安装

在CentOS系统中，使用yum包管理器安装Docker及其依赖。

```bash
# 安装Docker依赖工具包
[root@192 ~]# yum install -y yum-utils device-mapper-persistent-data lvm2
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `yum install -y` | 自动安装软件包，`-y`表示自动确认所有提示 |
| `yum-utils` | 提供yum-config-manager等YUM扩展工具 |
| `device-mapper-persistent-data` | 设备映射器持久化数据模块，Docker存储驱动依赖 |
| `lvm2` | 逻辑卷管理工具，支持Docker使用逻辑卷存储 |

**使用场景：** 在CentOS 7/8等Red Hat系Linux系统上首次安装Docker时的必备前置步骤。

```bash
# 添加Docker CE官方仓库（阿里云镜像）
[root@192 ~]# yum-config-manager --add-repo http://mirrors.aliyun.com/docker-ce/linux/centos/docker-ce.repo
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `yum-config-manager` | yum-utils提供的仓库管理工具 |
| `--add-repo` | 添加新的YUM仓库配置文件 |
| 仓库URL | 使用阿里云镜像地址，加速国内Docker CE安装包下载 |

**使用场景：** 配置Docker CE的YUM源，使系统能够从指定仓库下载Docker CE。使用阿里云镜像可大幅提升国内服务器下载速度。

**注意事项：**
- 如果使用海外服务器，可直接使用官方仓库：`https://download.docker.com/linux/centos/docker-ce.repo`
- 执行前确保服务器能够访问外网

```bash
# 设置Docker开机自启动
[root@192 ~]# systemctl enable docker
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `systemctl enable` | 设置服务随系统启动自动运行 |
| `docker` | Docker守护进程（dockerd）的服务名 |

**使用场景：** 服务器重启后自动启动Docker服务，确保容器在服务器重启后能够自动恢复运行。

**后续步骤（安装Docker Engine）：**
> 添加仓库后，还需执行 `yum install -y docker-ce docker-ce-cli containerd.io` 安装Docker引擎，然后执行 `systemctl start docker` 启动服务。

---

### 1.2 配置国内镜像加速器

```bash
# 编辑Docker守护进程配置文件
vi /etc/docker/daemon.json
```

在文件中添加以下内容：

```json
{
  "registry-mirrors": ["https://docker.mirrors.sjtug.sjtu.edu.cn/"]
}
```

**配置说明：**

| 配置项 | 说明 |
|--------|------|
| `registry-mirrors` | Docker镜像加速器地址数组，可在其中配置多个镜像源 |
| `https://docker.mirrors.sjtug.sjtu.edu.cn/` | 上海交通大学Linux用户组的Docker镜像加速器 |

**使用场景：** 在拉取Docker Hub镜像时，通过国内镜像加速器获得更快的下载速度，避免因网络问题导致拉取失败。

**注意事项：**
- 修改配置后必须执行 `systemctl daemon-reload && systemctl restart docker` 使配置生效
- 其他常用国内镜像加速器：
  - 阿里云：`https://<your-code>.mirror.aliyuncs.com`（需登录阿里云容器镜像服务获取专属地址）
  - 中科大：`https://docker.mirrors.ustc.edu.cn`
  - 网易：`http://hub-mirror.c.163.com`
- 可配置多个镜像地址，Docker会依次尝试

---

## 第二章 镜像管理

### 2.1 查看本地镜像

```bash
docker images
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `docker images` | 列出本地所有已下载的Docker镜像，显示仓库名、标签、镜像ID、创建时间和大小 |

**等价命令：** `docker image ls`

**输出示例：**

```
REPOSITORY          TAG       IMAGE ID       CREATED        SIZE
mysql               latest    abc123def456   2 weeks ago    556MB
nacos/nacos-server  v2.4.3    def456ghi789   3 weeks ago    1.2GB
```

**使用场景：** 查看本地已下载的镜像列表，确认镜像是否已存在，或查看镜像大小以规划磁盘空间。

---

### 2.2 删除镜像

```bash
docker image rm mysql:latest
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `docker image rm` | 删除指定的本地镜像，可指定镜像名:标签 或 镜像ID |
| `mysql:latest` | 镜像名称为mysql，标签为latest（最新版） |

**等价命令：** `docker rmi mysql:latest`

**使用场景：** 清理不再使用的镜像以释放磁盘空间，或替换为特定版本的镜像。

**注意事项：**
- 删除镜像前必须确保没有正在使用该镜像的容器（包括已停止的容器）
- 可通过 `docker ps -a` 查看所有容器（包括已停止的），使用 `docker rm <container>` 删除容器后再删除镜像
- 强制删除：`docker image rm -f <image>`，但一般不推荐

---

## 第三章 容器管理

### 3.1 运行容器

```bash
docker run -p 3306:3306 --name mysql8 --restart always -e MYSQL_ROOT_PASSWORD=root -d mysql
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `docker run` | 创建并启动一个新容器 |
| `-p 3306:3306` | 端口映射，宿主机端口:容器端口，将宿主机3306端口映射到容器3306端口 |
| `--name mysql8` | 指定容器名称为mysql8，方便后续操作引用 |
| `--restart always` | 容器退出时总是自动重启，包括Docker守护进程启动时 |
| `-e MYSQL_ROOT_PASSWORD=root` | 设置环境变量，这里设置MySQL root用户的密码为root |
| `-d` | 后台运行模式（detach），容器在后台运行不占用终端 |
| `mysql` | 使用的镜像名称，默认拉取latest标签 |

**使用场景：** 部署MySQL数据库服务，将数据库端口暴露给宿主机或其他容器使用。这是云商城项目中最基础的中间件部署方式。

**注意事项：**
- `-p 3306:3306` 表示将宿主机的3306端口映射到容器的3306端口，宿主机端口可修改（如 `-p 3307:3306`）
- 首次执行时，如果本地没有mysql镜像，Docker会自动从Docker Hub拉取
- `--restart always` 确保服务器重启后MySQL自动启动，适合生产环境
- 生产环境建议使用 `-v` 挂载数据卷持久化数据库文件

---

### 3.2 进入容器

```bash
docker exec -it mysql8 /bin/bash
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `docker exec` | 在运行中的容器内执行命令 |
| `-i` | 交互模式（interactive），保持标准输入打开 |
| `-t` | 分配伪终端（tty），提供终端交互体验 |
| `mysql8` | 目标容器名称（或容器ID） |
| `/bin/bash` | 在容器内执行的命令，这里启动Bash Shell |

**使用场景：** 进入容器内部进行调试、查看日志、执行SQL语句、修改配置文件等操作。

**注意事项：**
- `-it` 通常组合使用，提供交互式终端体验
- 如果容器内没有bash，可使用 `docker exec -it mysql8 /bin/sh`
- 退出容器使用 `exit` 命令，不会导致容器停止
- 如果容器未运行，则无法使用 `docker exec`，需要先 `docker start <container>` 启动容器

---

### 3.3 docker run常用参数对比表

| 参数 | 完整写法 | 功能说明 | 使用场景 | 示例 |
|------|---------|---------|---------|------|
| `-p` | `--publish` | 端口映射，格式：宿主机端口:容器端口 | 暴露服务端口给外部访问 | `-p 8080:80` |
| `-v` | `--volume` | 挂载卷或绑定宿主机目录到容器 | 数据持久化、配置文件注入 | `-v /host/path:/container/path` |
| `-e` | `--env` | 设置环境变量 | 传递配置参数给容器应用 | `-e MYSQL_ROOT_PASSWORD=root` |
| `--name` | — | 指定容器名称 | 方便通过名称管理容器 | `--name mysql8` |
| `--restart` | — | 容器重启策略 | 设置容器异常退出时的行为 | `--restart always` |
| `--network` | — | 指定容器连接的网络 | 容器间通信、网络隔离 | `--network mq_net` |
| `--ip` | — | 指定容器IP地址 | 固定容器IP，需配合`--network`使用 | `--ip 192.168.10.100` |
| `--memory` | `-m` | 限制容器最大内存使用 | 防止单个容器耗尽宿主机内存 | `--memory=512m` |
| `--memory-swap` | — | 限制容器内存+交换分区总和 | 配置内存和swap的总上限 | `--memory-swap=1g` |
| `--privileged` | — | 赋予容器特权模式 | 容器需要访问宿主机设备时使用 | `--privileged=true` |
| `-d` | `--detach` | 后台运行容器 | 让容器在后台持续运行 | `-d` |
| `-it` | `-i -t` | 交互式终端 | 调试、进入容器Shell | `-it` |

---

### 3.4 重启策略对比表

| 重启策略 | 含义 | 容器退出时 | Docker重启时 | 使用场景 |
|---------|------|-----------|------------|---------|
| `no` | 不自动重启（默认值） | 不重启 | 不启动 | 一次性任务、调试容器 |
| `always` | 总是自动重启 | 总是重启（无论退出码） | 总是启动 | 核心服务，如MySQL、Nacos、Redis |
| `unless-stopped` | 除非手动停止，否则自动重启 | 退出时重启（退出码非0时重启） | 仅当容器非手动停止时启动 | 微服务应用，手动停止后不自动恢复 |
| `on-failure[:max-retries]` | 仅在异常退出时重启 | 退出码非0时重启，可限制重试次数 | 不启动 | 批处理任务、临时性服务 |

**配置示例：**

```yaml
# docker-compose.yml 中的配置
restart: unless-stopped   # 云商城微服务推荐使用
restart: always           # 数据库等基础中间件使用
```

**注意事项：**
- `always` 和 `unless-stopped` 在容器异常退出时行为相同，区别在于Docker重启后：`always` 会无条件启动容器，`unless-stopped` 仅在容器未被手动停止时才启动
- 生产环境微服务推荐使用 `unless-stopped`，方便运维人员手动停止服务维护

---

## 第四章 Dockerfile指令详解

### 4.1 单体服务Dockerfile示例

以下为云商城项目中的商品服务（mall-product-service）的Dockerfile：

```dockerfile
# 基础镜像：使用OpenJDK 17
FROM openjdk:17

# 复制配置文件到容器指定目录
COPY application.yml /usr/app/application.yml
COPY application-prod.yml /usr/app/application-prod.yml

# 复制JAR包到容器并重命名
COPY ./mall-product-service-1.0.0.jar /usr/app/app.jar

# 容器启动时执行的命令
CMD ["java", "-jar", "app.jar"]
```

**Dockerfile指令详解：**

| 指令 | 含义 | 说明 |
|------|------|------|
| `FROM openjdk:17` | 指定基础镜像 | 所有的Dockerfile都必须以FROM开头，这里使用官方OpenJDK 17镜像作为Java运行环境 |
| `COPY application.yml /usr/app/application.yml` | 复制文件到镜像 | 将宿主机上的配置文件复制到镜像的`/usr/app/`目录下 |
| `COPY ./mall-product-service-1.0.0.jar /usr/app/app.jar` | 复制并重命名JAR包 | 将构建产物JAR包复制到镜像中，并重命名为`app.jar`方便统一管理 |
| `CMD ["java", "-jar", "app.jar"]` | 容器启动命令 | 容器启动时执行`java -jar app.jar`启动Spring Boot应用 |

**使用场景：** 为Spring Boot微服务项目构建Docker镜像，实现"一次构建，到处运行"的容器化部署。

**注意事项：**
- `CMD` 指令可以被 `docker run` 命令后面的参数覆盖
- 如果使用 `ENTRYPOINT` 而不是 `CMD`，则 `docker run` 后面的参数会作为参数传递给 `ENTRYPOINT`
- 生产环境建议使用 `ENTRYPOINT` + `CMD` 组合，将主命令和默认参数分开
- 建议在正式项目中添加 `WORKDIR` 指令设置工作目录，简化后续指令路径
- 建议添加 `EXPOSE` 指令声明容器端口，增强文档化

---

### 4.2 OpenResty/Nginx Dockerfile示例

```dockerfile
# 基础镜像：使用OpenResty官方镜像
FROM openresty/openresty

# 复制自定义Nginx配置
COPY nginx.conf /usr/local/openresty/nginx/conf/nginx.conf

# 容器启动命令：前台运行OpenResty
CMD ["/usr/local/openresty/bin/openresty", "-g", "daemon off;"]
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `FROM openresty/openresty` | 使用OpenResty官方镜像，内置了Nginx和LuaJIT |
| `COPY nginx.conf ...` | 将自定义的Nginx配置文件覆盖镜像中的默认配置 |
| `CMD ["/usr/local/openresty/bin/openresty", "-g", "daemon off;"]` | 前台启动OpenResty，`-g daemon off;`表示后台关闭（即前台运行） |

**使用场景：** 云商城中OpenResty作为API网关或反向代理服务器，处理请求路由、负载均衡等。

**注意事项：**
- Docker容器中运行的进程必须前台运行，否则容器启动后立即退出
- `-g daemon off;` 是Nginx/OpenResty 容器化部署的关键配置
- 可结合 `lua` 脚本实现动态路由、限流等高级功能

---

### 4.3 Dockerfile常用指令对比表

| 指令 | 格式 | 功能描述 | 执行时机 | 与同类型指令的区别 | 使用示例 |
|------|------|---------|---------|-----------------|---------|
| `FROM` | `FROM <image>[:<tag>]` | 指定基础镜像，所有Dockerfile的第一条指令 | 构建时 | 唯一且必须的指令 | `FROM openjdk:17` |
| `RUN` | `RUN <command>` 或 `RUN ["exec","param"]` | 在构建过程中执行命令，常用于安装依赖 | 构建时 | 生成新的镜像层，用于安装软件包 | `RUN apt-get update && apt-get install -y curl` |
| `CMD` | `CMD ["exec","param"]` 或 `CMD command param` | 提供容器启动时的默认命令 | 容器启动时 | 可被`docker run`参数覆盖，一个Dockerfile只有最后一个CMD生效 | `CMD ["java", "-jar", "app.jar"]` |
| `ENTRYPOINT` | `ENTRYPOINT ["exec","param"]` | 配置容器启动时运行的命令，不可被覆盖（除非使用`--entrypoint`） | 容器启动时 | 不会被`docker run`参数覆盖，接收CMD作为默认参数 | `ENTRYPOINT ["java"]` |
| `COPY` | `COPY <src> <dest>` | 复制宿主机文件/目录到镜像中 | 构建时 | 不能自动解压，不能从URL复制 | `COPY app.jar /usr/app/` |
| `ADD` | `ADD <src> <dest>` | 增强版COPY，支持自动解压tar文件和URL下载 | 构建时 | 比COPY多自动解压和URL下载功能，但行为不够透明 | `ADD app.tar.gz /usr/app/` |
| `ENV` | `ENV <key>=<value>` | 设置环境变量，后续指令和容器运行时均可使用 | 构建时 + 运行时 | 设置的环境变量在构建和运行阶段均生效 | `ENV JAVA_HOME=/usr/lib/jvm/java-17` |
| `VOLUME` | `VOLUME ["/path"]` | 创建挂载点，用于持久化存储 | 运行时 | 声明匿名卷，防止容器写入大量数据到容器层 | `VOLUME /data` |
| `WORKDIR` | `WORKDIR /path` | 设置工作目录，后续指令的当前目录 | 构建时 | 类似`cd`命令，但影响后续所有指令 | `WORKDIR /usr/app` |
| `EXPOSE` | `EXPOSE <port>` | 声明容器运行时监听的端口（仅文档作用） | 构建时 | 仅为声明性指令，不实际映射端口，需配合`-p`使用 | `EXPOSE 8080` |
| `LABEL` | `LABEL <key>=<value>` | 为镜像添加元数据（版本、作者等） | 构建时 | 键值对形式，用于组织管理镜像 | `LABEL version="1.0"` |
| `ARG` | `ARG <name>[=<default>]` | 定义构建参数，仅在构建时有效 | 构建时 | 与ENV不同，运行时不可见 | `ARG JAR_FILE=target/*.jar` |
| `USER` | `USER <user>[:<group>]` | 指定运行容器时的用户名或UID | 构建时 + 运行时 | 用于安全降权，避免以root运行容器 | `USER 1000:1000` |
| `HEALTHCHECK` | `HEALTHCHECK [OPTIONS] CMD command` | 检查容器健康状态 | 运行时 | 定期执行检查命令，Docker根据结果更新容器状态 | `HEALTHCHECK --interval=30s CMD curl -f http://localhost/` |
| `ONBUILD` | `ONBUILD <INSTRUCTION>` | 为镜像添加触发器，当该镜像作为基础镜像时触发 | 子镜像构建时 | 用于构建基础镜像，延迟执行指令 | `ONBUILD COPY . /usr/app` |

**CMD与ENTRYPOINT组合使用规则：**

| Dockerfile定义 | docker run附加参数 | 最终执行命令 |
|---------------|------------------|------------|
| `CMD ["java", "-jar", "app.jar"]` | 无参数 | `java -jar app.jar` |
| `CMD ["java", "-jar", "app.jar"]` | `--server.port=8081` | `java -jar app.jar --server.port=8081`（覆盖CMD） |
| `ENTRYPOINT ["java", "-jar"]` | 无参数 | 报错（缺少JAR包参数） |
| `ENTRYPOINT ["java", "-jar"]` | `app.jar` | `java -jar app.jar` |
| `ENTRYPOINT ["java", "-jar"]` + `CMD ["app.jar"]` | 无参数 | `java -jar app.jar` |
| `ENTRYPOINT ["java", "-jar"]` + `CMD ["app.jar"]` | `app-prod.jar` | `java -jar app-prod.jar`（CMD被覆盖，传递给ENTRYPOINT） |

**推荐实践：** 使用 `ENTRYPOINT` 固定命令，`CMD` 提供默认参数，既保证命令固定又允许灵活传参。

---

## 第五章 Docker Compose编排

### 5.1 Docker Compose安装

```bash
# 下载Docker Compose二进制文件
curl -L "https://github.com/docker/compose/releases/download/v2.3.3/docker-compose-$(uname -s)-$(uname -m)" -o /usr/local/bin/docker-compose

# 添加执行权限
chmod +x /usr/local/bin/docker-compose

# 创建软链接到系统PATH目录
ln -s /usr/local/bin/docker-compose /usr/bin/docker-compose
```

**命令参数详解：**

| 命令 | 参数 | 说明 |
|------|------|------|
| `curl -L` | URL | `-L` 跟随重定向，下载GitHub Release页面上的Docker Compose二进制文件 |
| `$(uname -s)` | 内核名称 | 自动获取系统类型，Linux系统返回 `linux` |
| `$(uname -m)` | 机器架构 | 自动获取系统架构，x86_64返回 `x86_64`，ARM返回 `aarch64` |
| `chmod +x` | 文件路径 | 赋予二进制文件可执行权限 |
| `ln -s` | 源文件 目标文件 | 创建软链接，使`docker-compose`命令可在任意路径下执行 |

**使用场景：** 在Linux系统上安装Docker Compose v2（独立二进制版本），用于多容器编排。

**注意事项：**
- 如果是Docker Desktop环境，已内置docker-compose-plugin，无需额外安装
- 确保下载版本与系统架构匹配，ARM架构的服务器（如树莓派、华为鲲鹏）需下载对应版本
- `docker-compose`（带横线）是独立版本，`docker compose`（无横线，空格分隔）是Docker插件版本，语法基本一致

---

### 5.2 Docker Compose启动

```bash
# 构建镜像并启动所有服务（后台运行）
docker-compose up --build -d
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `docker-compose up` | 创建并启动docker-compose.yml中定义的所有容器 |
| `--build` | 启动前重新构建镜像，确保使用最新代码 |
| `-d` | 后台运行模式，不阻塞终端 |

**使用场景：** 在微服务项目根目录下，一键构建并启动所有服务，是开发环境和服务端部署的常用命令。

**其他常用Compose命令：**

| 命令 | 说明 |
|------|------|
| `docker-compose up -d` | 后台启动服务（不重新构建） |
| `docker-compose down` | 停止并删除所有容器、网络 |
| `docker-compose down -v` | 停止并删除容器、网络及数据卷（谨慎使用） |
| `docker-compose ps` | 查看所有容器状态 |
| `docker-compose logs -f` | 实时查看所有容器日志 |
| `docker-compose logs -f <service>` | 实时查看指定服务日志 |
| `docker-compose restart` | 重启所有服务 |
| `docker-compose build` | 构建所有镜像（不启动容器） |
| `docker-compose pull` | 拉取所有镜像 |

**注意事项：**
- 执行 `docker-compose` 命令时，当前目录必须包含 `docker-compose.yml` 文件
- 可通过 `-f` 指定其他名称的Compose文件：`docker-compose -f docker-compose-prod.yml up -d`
- 删除所有容器并构建新镜像的流程：`docker-compose down && docker-compose up --build -d`

---

### 5.3 docker-compose.yml常用配置项对比表

| 配置项 | 说明 | 是否必填 | 值类型 | 示例 |
|--------|------|---------|-------|------|
| `version` | Compose文件格式版本 | 推荐填写 | 字符串 | `"3.8"` |
| `services` | 定义所有服务（容器）的顶层配置 | 是 | 映射 |  |
| `services.<name>.image` | 指定容器使用的镜像 | 与build二选一 | 字符串 | `image: mysql:8.0` |
| `services.<name>.build` | 指定Dockerfile路径构建镜像 | 与image二选一 | 字符串/映射 | `build: ./app` 或 `build: context: ./app dockerfile: Dockerfile.prod` |
| `services.<name>.ports` | 端口映射，格式：`"宿主机:容器"` | 按需 | 列表 | `- "3306:3306"` |
| `services.<name>.environment` | 设置环境变量 | 按需 | 映射/列表 | `MYSQL_ROOT_PASSWORD: root` |
| `services.<name>.volumes` | 挂载数据卷或绑定目录 | 按需 | 列表 | `- ./data:/var/lib/mysql` |
| `services.<name>.restart` | 重启策略 | 按需 | 字符串 | `restart: unless-stopped` |
| `services.<name>.networks` | 连接到指定网络 | 按需 | 列表 | `- my-network` |
| `services.<name>.depends_on` | 服务依赖顺序 | 按需 | 列表 | `- mysql - nacos` |
| `services.<name>.container_name` | 自定义容器名称 | 推荐使用 | 字符串 | `container_name: mysql8` |
| `services.<name>.command` | 覆盖容器默认命令 | 按需 | 字符串/列表 | `command: sh mqnamesrv` |
| `services.<name>.healthcheck` | 健康检查配置 | 按需 | 映射 | `test: ["CMD", "curl", "-f", "http://localhost"]` |
| `services.<name>.mem_limit` | 内存限制 | 按需 | 字符串 | `mem_limit: 512m` |
| `services.<name>.privileged` | 特权模式 | 按需 | 布尔值 | `privileged: true` |
| `volumes` | 定义命名卷 | 按需 | 映射 | `volumes: data: {}` |
| `networks` | 定义自定义网络 | 按需 | 映射 | `networks: my-net: driver: bridge` |

**docker-compose.yml完整示例结构：**

```yaml
version: "3.8"

services:
  mysql:
    image: mysql:8.0
    container_name: mysql8
    restart: always
    ports:
      - "3306:3306"
    environment:
      MYSQL_ROOT_PASSWORD: root
    volumes:
      - mysql_data:/var/lib/mysql
    networks:
      - mall-network

  nacos:
    image: nacos/nacos-server:v2.4.3
    container_name: nacos
    restart: always
    ports:
      - "8848:8848"
      - "9848:9848"
    environment:
      MODE: standalone
    networks:
      - mall-network

volumes:
  mysql_data:

networks:
  mall-network:
    driver: bridge
```

---

## 第六章 中间件容器化部署

### 6.1 Nacos注册中心

Nacos（Dynamic Naming and Configuration Service）是阿里巴巴开源的服务发现和配置管理平台，是云商城微服务架构的核心组件。

```bash
docker run -d \
  -p 8848:8848 \
  -p 9848:9848 \
  -e MODE=standalone \
  --name nacos \
  --restart always \
  nacos/nacos-server:v2.4.3 \
  -Xms512m -Xmx512m -Xmn256m
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `-p 8848:8848` | Nacos主端口，用于客户端通信和Web控制台访问 |
| `-p 9848:9848` | Nacos gRPC端口，v2.x版本新增，用于客户端与服务端之间的gRPC通信 |
| `-e MODE=standalone` | 设置Nacos运行模式为单机模式（非集群模式） |
| `--restart always` | 容器退出时自动重启，保证Nacos高可用 |
| `nacos/nacos-server:v2.4.3` | 指定Nacos版本为v2.4.3，生产环境建议固定版本号 |
| `-Xms512m -Xmx512m -Xmn256m` | JVM参数：初始堆512MB、最大堆512MB、年轻代256MB |

**访问地址：** `http://192.168.100.101:8848/nacos`，默认用户名密码：`nacos/nacos`

**使用场景：** 作为微服务注册中心，所有微服务启动时向Nacos注册自己的服务地址，服务之间通过Nacos进行服务发现和远程调用。

**注意事项：**
- 生产环境至少部署3个节点组成集群，使用 `MODE=cluster`
- gRPC端口9848必须开放，微服务通过gRPC与Nacos通信
- 建议挂载数据目录持久化Nacos配置和注册信息
- JVM参数可根据服务器内存情况调整，云商城推荐堆内存512MB

---

### 6.2 Sentinel仪表盘

Sentinel是阿里巴巴开源的流量控制、熔断降级组件，Sentinel Dashboard提供可视化监控和管理界面。

```bash
docker run \
  --name sentinel \
  -p 8858:8858 \
  --memory=512m \
  -d \
  bladex/sentinel-dashboard \
  -Xms512m -Xmx512m -Xmn256m
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `--name sentinel` | 指定容器名称为sentinel |
| `-p 8858:8858` | 映射Sentinel Dashboard的Web端口，通过此端口访问管理界面 |
| `--memory=512m` | 限制容器最大使用内存为512MB，防止内存溢出 |
| `bladex/sentinel-dashboard` | Sentinel Dashboard镜像，非官方但社区广泛使用 |
| `-Xms512m -Xmx512m -Xmn256m` | JVM参数：初始堆512MB、最大堆512MB、年轻代256MB |

**访问地址：** `http://192.168.100.101:8858`，默认用户名密码：`sentinel/sentinel`

**使用场景：** 监控微服务的流量情况，配置限流、熔断、降级规则，保障系统稳定性。

**注意事项：**
- Sentinel Dashboard默认使用内存存储规则，重启后规则会丢失，生产环境建议配置持久化（如使用Nacos存储规则）
- `--memory=512m` 对JVM堆和容器整体内存做了双重限制，防止资源占用过高
- 微服务接入Sentinel需在配置中添加 `spring.cloud.sentinel.transport.dashboard=192.168.100.101:8858`

---

### 6.3 MongoDB数据库

MongoDB是一个基于分布式文件存储的NoSQL数据库，云商城中用于存储购物车数据等非结构化数据。

```bash
docker run \
  --name mongodb \
  -p 27017:27017 \
  -e MONGO_INITDB_ROOT_USERNAME=root \
  -e MONGO_INITDB_ROOT_PASSWORD=root \
  -d \
  mongo:4.4
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `--name mongodb` | 指定容器名称为mongodb |
| `-p 27017:27017` | MongoDB默认端口，用于客户端连接 |
| `-e MONGO_INITDB_ROOT_USERNAME=root` | 设置MongoDB管理员账号为root |
| `-e MONGO_INITDB_ROOT_PASSWORD=root` | 设置MongoDB管理员密码为root |
| `mongo:4.4` | 使用MongoDB 4.4版本，固定版本号确保环境一致性 |

**使用场景：** 云商城中购物车模块使用MongoDB存储购物车数据，利用其文档型数据库的灵活性和高性能。

**注意事项：**
- 生产环境必须挂载数据卷：`-v /data/mongo/db:/data/db`
- MongoDB 4.4 是较稳定的版本，后续版本可能需要调整认证方式
- 首次启动后可通过 `docker exec -it mongodb mongo -u root -p root` 进入MongoDB Shell
- 默认使用 `admin` 数据库进行认证

---

### 6.4 Seata分布式事务

Seata（Simple Extensible Autonomous Transaction Architecture）是阿里巴巴开源的分布式事务解决方案，云商城中保障跨服务数据一致性。

#### 6.4.1 基础版部署

```bash
docker run -d \
  --name seata \
  -p 7091:7091 \
  -p 8091:8091 \
  --privileged=true \
  -e SEATA_IP=192.168.100.101 \
  seataio/seata-server
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `--name seata` | 指定容器名称为seata |
| `-p 7091:7091` | Seata Console端口，用于Web管理界面 |
| `-p 8091:8091` | Seata服务端口，微服务通过此端口与Seata Server通信 |
| `--privileged=true` | 开启特权模式，使容器拥有访问宿主机资源的权限 |
| `-e SEATA_IP=192.168.100.101` | 指定Seata Server的IP地址，微服务通过此地址连接 |
| `seataio/seata-server` | Seata官方镜像 |

**使用场景：** 云商城订单服务与库存服务之间需要分布式事务保证数据一致性，Seata作为事务协调者（TC）管理全局事务。

#### 6.4.2 生产版部署（带数据挂载）

```bash
docker run -d \
  --name seata \
  --restart=always \
  -p 7091:7091 \
  -p 8091:8091 \
  --memory=1g \
  --memory-swap=4g \
  -v /data/local/seata/conf/application.yml:/seata-server/resources/application.yml \
  -v /data/local/seata/logs:/root/logs/seata \
  -e SEATA_IP=192.168.100.101 \
  -e JAVA_OPTS="-Xms128m -Xmx256m -Xmn64m -XX:MetaspaceSize=64m -XX:MaxMetaspaceSize=128m -XX:MaxDirectMemorySize=256m -XX:+UseG1GC -XX:+HeapDumpOnOutOfMemoryError" \
  seataio/seata-server
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `--restart=always` | 自动重启策略，确保Seata服务高可用 |
| `--memory=1g` | 限制容器最大内存为1GB |
| `--memory-swap=4g` | 设置内存+交换空间上限为4GB，允许容器使用swap |
| `-v /data/local/seata/conf/application.yml:/seata-server/resources/application.yml` | 挂载自定义配置文件，覆盖Seata默认配置，用于配置注册中心、事务组等 |
| `-v /data/local/seata/logs:/root/logs/seata` | 挂载日志目录，将Seata日志持久化到宿主机，方便日志查看和收集 |
| `-e JAVA_OPTS="..."` | 精细化的JVM参数调优，包括堆内存、元空间、GC策略等 |

**JVM参数说明：**

| JVM参数 | 说明 |
|---------|------|
| `-Xms128m` | 初始堆内存128MB |
| `-Xmx256m` | 最大堆内存256MB |
| `-Xmn64m` | 年轻代大小64MB |
| `-XX:MetaspaceSize=64m` | 元空间初始大小64MB |
| `-XX:MaxMetaspaceSize=128m` | 元空间最大大小128MB |
| `-XX:MaxDirectMemorySize=256m` | 最大直接内存256MB（用于NIO） |
| `-XX:+UseG1GC` | 使用G1垃圾回收器，适合大内存和多核环境 |
| `-XX:+HeapDumpOnOutOfMemoryError` | 内存溢出时自动生成Heap Dump文件用于分析 |

#### 6.4.3 从容器中拷贝配置文件

```bash
docker cp seata:/seata-server/resources/application.yml /data/local/seata/conf/
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `docker cp` | 在容器和宿主机之间复制文件/目录 |
| `seata:/seata-server/resources/application.yml` | 源路径：容器名称:容器内路径 |
| `/data/local/seata/conf/`` | 目标路径：宿主机路径 |

**使用场景：** 在正式部署前，先从默认容器中拷贝出配置文件到宿主机，修改配置后再通过挂载方式启动生产版容器。

**注意事项：**
- `docker cp` 容器无需处于运行状态，已停止的容器也可以拷贝文件
- 支持双向拷贝：`docker cp 宿主机路径 容器名:容器路径` 也可以
- 生产版部署时，必须先通过基础版拷贝默认配置，修改后再启动生产版，否则挂载空文件会导致Seata启动失败

---

### 6.5 RocketMQ消息队列

RocketMQ是阿里巴巴开源的分布式消息中间件，云商城中用于异步解耦、削峰填谷、订单状态同步等场景。

#### 6.5.1 创建RocketMQ专属网络

```bash
docker network create --subnet=192.168.10.0/24 mq_net
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `docker network create` | 创建Docker自定义网络 |
| `--subnet=192.168.10.0/24` | 指定子网段为192.168.10.0/24，可用IP范围192.168.10.1~192.168.10.254 |
| `mq_net` | 网络名称，后续容器加入此网络时使用 |

**使用场景：** RocketMQ多个组件（NameServer、Broker、Console）需要互相通信，创建专用网络并分配固定IP，确保组件间稳定通信。

**注意事项：**
- 指定子网时注意不要与宿主机或其他Docker网络冲突
- 创建网络后，容器加入该网络即可通过容器名或IP互相访问

#### 6.5.2 启动NameServer

```bash
docker run \
  --name rmqnamesrv \
  -p 9876:9876 \
  --network mq_net \
  --ip 192.168.10.100 \
  -v /data/local/rmq/srv/logs:/root/logs \
  -v /data/local/rmq/srv/store:/root/store \
  -d \
  apache/rocketmq \
  sh mqnamesrv
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `--name rmqnamesrv` | 指定NameServer容器名称 |
| `-p 9876:9876` | NameServer默认端口，Broker和Producer/Consumer通过此端口发现路由信息 |
| `--network mq_net` | 将容器加入mq_net网络 |
| `--ip 192.168.10.100` | 指定容器IP为192.168.10.100，固定IP方便Broker配置 |
| `-v /data/local/rmq/srv/logs:/root/logs` | 挂载日志目录，持久化NameServer日志 |
| `-v /data/local/rmq/srv/store:/root/store` | 挂载存储目录，持久化NameServer数据 |
| `apache/rocketmq` | 官方RocketMQ镜像 |
| `sh mqnamesrv` | 覆盖CMD命令，启动NameServer |

**使用场景：** NameServer是RocketMQ的路由发现中心，类似注册中心，Broker启动时向NameServer注册路由信息。

#### 6.5.3 进入NameServer容器调试

```bash
docker exec rmqnamesrv /bin/bash -c "pwd; exec /bin/bash"
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `docker exec rmqnamesrv /bin/bash -c "pwd; exec /bin/bash"` | 进入NameServer容器，先执行`pwd`显示当前目录，再通过`exec /bin/bash`替换当前Shell进程 |

**使用场景：** 进入容器内部检查NameServer运行状态、查看配置文件或执行诊断命令。

**注意事项：**
- `exec /bin/bash` 会替换当前Shell进程，确保交互式终端正常工作
- 简单进入容器可直接使用 `docker exec -it rmqnamesrv /bin/bash`

#### 6.5.4 拷贝Broker默认配置文件

```bash
docker cp rmqnamesrv:/home/rocketmq/rocketmq-5.5.0/conf/broker.conf /data/local/rmq/broker01/conf/
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `docker cp` | 从NameServer容器中拷贝Broker配置文件模板 |
| `rmqnamesrv:/home/rocketmq/rocketmq-5.5.0/conf/broker.conf` | 源路径：RocketMQ 5.5.0版本的Broker默认配置 |
| `/data/local/rmq/broker01/conf/` | 目标路径：宿主机Broker配置目录 |

**注意事项：**
- 先拷贝配置文件到宿主机，修改后再挂载到Broker容器
- 关键配置项：`brokerClusterName`、`brokerName`、`brokerIP1`、`namesrvAddr`

#### 6.5.5 启动Broker

```bash
docker run -d \
  --name rmqbroker01 \
  -p 10911:10911 \
  -p 10909:10909 \
  --network mq_net \
  --ip 192.168.10.11 \
  -v /data/local/rmq/broker01/logs:/root/logs \
  -v /data/local/rmq/broker01/store:/root/store \
  -v /data/local/rmq/broker01/conf/broker.conf:/home/rocketmq/rocketmq-5.5.0/conf/broker.conf \
  -e "NAMESRV_ADDR=rmqnamesrv:9876" \
  -e JAVA_OPT="-Xms256m -Xmx512m" \
  apache/rocketmq \
  sh mqbroker -c /home/rocketmq/rocketmq-5.5.0/conf/broker.conf
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `-p 10911:10911` | Broker主端口，用于Producer/Consumer消息收发 |
| `-p 10909:10909` | Broker快速失败端口（Fast Remoting），用于内部通信 |
| `--ip 192.168.10.11` | 固定Broker IP为192.168.10.11 |
| `-v ... broker.conf:/home/rocketmq/.../broker.conf` | 挂载自定义Broker配置文件，覆盖默认配置 |
| `-e NAMESRV_ADDR=rmqnamesrv:9876` | 指定NameServer地址，Broker使用`rmqnamesrv`容器名进行服务发现 |
| `-e JAVA_OPT="-Xms256m -Xmx512m"` | 设置Broker的JVM参数，初始堆256MB，最大堆512MB |
| `sh mqbroker -c .../broker.conf` | 启动Broker并指定配置文件路径 |

**使用场景：** Broker是RocketMQ的核心消息存储和转发组件，负责接收、存储和投递消息。

**注意事项：**
- `NAMESRV_ADDR` 使用容器名 `rmqnamesrv` 而非IP，因为Docker内置DNS支持容器名解析（需在同一网络）
- Broker配置文件中的 `brokerIP1` 需设置为宿主机的公网IP或可访问的IP，否则客户端无法连接
- 如果只有单台机器，需要修改 `broker.conf` 配置 `brokerIP1=192.168.100.101`（宿主机IP）

#### 6.5.6 启动RocketMQ控制台

```bash
docker run -d \
  --name rmqadmin \
  -e "JAVA_OPTS=-Drocketmq.namesrv.addr=192.168.10.100:9876 -Dcom.rocketmqsendMessageWithVIPChannel=false -Duser.timezone='Asia/Shanghai'" \
  -p 9999:8080 \
  --network mq_net \
  --ip 192.168.10.254 \
  styletang/rocketmq-console-ng
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `-e JAVA_OPTS=-Drocketmq.namesrv.addr=192.168.10.100:9876` | 指定NameServer地址，控制台通过此地址获取集群信息 |
| `-Dcom.rocketmqsendMessageWithVIPChannel=false` | 关闭VIP通道，兼容不同网络环境，避免连接失败 |
| `-Duser.timezone='Asia/Shanghai'` | 设置时区为东八区（北京时间） |
| `-p 9999:8080` | 将控制台8080端口映射到宿主机9999端口 |
| `styletang/rocketmq-console-ng` | 社区维护的RocketMQ控制台镜像 |

**访问地址：** `http://192.168.100.101:9999`

**使用场景：** 通过Web界面查看RocketMQ集群状态、Topic和Consumer信息、消息轨迹等，方便运维管理。

**注意事项：**
- 控制台使用IP而非容器名连接NameServer，因为控制台是独立部署，不在同一网络时需要通过IP访问
- 如果控制台无法连接NameServer，检查网络连通性和防火墙设置
- 生产环境建议使用官方RocketMQ Dashboard或自建监控系统

---

### 6.6 Redis Stack缓存

Redis Stack在Redis开源版的基础上集成了RedisJSON、RedisSearch、RedisTimeSeries等模块，并提供RedisInsight可视化工具。

#### 6.6.1 基础版部署

```bash
docker run -d \
  --name redis-stack \
  -p 6379:6379 \
  -p 8001:8001 \
  --restart=always \
  -e REDIS_ARGS="--requirepass 123456" \
  redis/redis-stack
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `--name redis-stack` | 指定容器名称为redis-stack |
| `-p 6379:6379` | Redis服务端口，应用程序通过此端口连接Redis |
| `-p 8001:8001` | RedisInsight Web管理界面端口，提供可视化数据管理 |
| `-e REDIS_ARGS="--requirepass 123456"` | 通过环境变量传递Redis启动参数，设置访问密码为123456 |
| `redis/redis-stack` | Redis Stack官方镜像，集成了Redis和RedisInsight |

**使用场景：** 云商城中Redis用于缓存热点数据、分布式Session、分布式锁、购物车临时数据等。

#### 6.6.2 生产版部署（带持久化配置）

```bash
docker run -d \
  --name redis-stack \
  -p 6379:6379 \
  -p 8001:8001 \
  -v /opt/redis/redis-stack.conf:/redis-stack.conf \
  -v /opt/redis/data:/data \
  -e REDIS_ARGS="--requirepass 123456" \
  redis/redis-stack \
  redis-server /redis-stack.conf
```

**命令参数详解：**

| 参数 | 说明 |
|------|------|
| `-v /opt/redis/redis-stack.conf:/redis-stack.conf` | 挂载自定义Redis配置文件，可配置持久化策略、内存上限等 |
| `-v /opt/redis/data:/data` | 挂载数据目录，将Redis的RDB/AOF持久化文件保存到宿主机 |
| `redis-server /redis-stack.conf` | 覆盖CMD命令，使用自定义配置文件启动Redis服务 |

**使用场景：** 生产环境必须配置数据持久化，防止容器重启导致缓存数据丢失。

**注意事项：**
- 生产环境必须挂载数据卷，否则容器重启后所有缓存数据丢失
- `requirepass` 密码建议使用强密码，避免Redis被攻击
- Redis Stack包含RedisInsight，可通过 `http://192.168.100.101:8001` 访问，首次登录需输入密码
- 如果不需要RedisInsight，可使用 `redis/redis-stack-server` 镜像（仅Redis服务，不含Web界面）

---

### 6.7 各中间件容器资源分配对比表

| 中间件 | 容器名称 | 镜像版本 | 暴露端口 | 内存限制 | 数据持久化 | 重启策略 | 核心功能 |
|--------|---------|---------|---------|---------|-----------|---------|---------|
| **Nacos** | nacos | `nacos/nacos-server:v2.4.3` | 8848, 9848 | 未显式限制（JVM 512MB） | 未挂载（建议生产挂载） | `always` | 服务注册发现与配置管理 |
| **Sentinel** | sentinel | `bladex/sentinel-dashboard` | 8858 | `--memory=512m` | 未挂载（内存存储规则） | 未设置 | 流量控制与熔断降级 |
| **MongoDB** | mongodb | `mongo:4.4` | 27017 | 未限制 | 未挂载（建议生产挂载） | 未设置 | 购物车等非结构化数据存储 |
| **Seata（生产版）** | seata | `seataio/seata-server` | 7091, 8091 | `--memory=1g` (swap 4g) | 挂载配置和日志 | `always` | 分布式事务协调 |
| **RocketMQ NameServer** | rmqnamesrv | `apache/rocketmq` | 9876 | 未限制 | 挂载日志和存储 | 未设置 | 路由发现 |
| **RocketMQ Broker** | rmqbroker01 | `apache/rocketmq` | 10911, 10909 | JVM 256MB~512MB | 挂载日志、存储和配置 | 未设置 | 消息存储与转发 |
| **RocketMQ Console** | rmqadmin | `styletang/rocketmq-console-ng` | 9999→8080 | 未限制 | 未挂载 | 未设置 | 消息队列管理控制台 |
| **Redis Stack** | redis-stack | `redis/redis-stack` | 6379, 8001 | 未限制 | 生产版挂载配置和数据 | `always` | 缓存与数据加速 |

---

## 第七章 数据持久化方式对比

| 持久化方式 | 说明 | 管理方式 | 共享性 | 使用场景 | 示例 |
|-----------|------|---------|-------|---------|------|
| **Volume（数据卷）** | Docker管理的专用存储区域，存储在`/var/lib/docker/volumes/` | Docker管理，使用`docker volume`命令操作 | 多个容器可共享 | 生产环境推荐，数据安全、性能好、可备份 | `-v mydata:/var/lib/mysql` |
| **Bind Mount（绑定挂载）** | 将宿主机任意目录/文件挂载到容器 | 用户管理，依赖宿主机文件系统 | 依赖宿主机目录权限 | 配置文件注入、开发环境热更新、日志查看 | `-v /host/path:/container/path` |
| **tmpfs（临时挂载）** | 挂载到内存中，数据不写入磁盘 | Docker管理，存在内存中 | 仅单容器可见 | 敏感数据（密码、密钥）、不需要持久化的临时数据 | `--tmpfs /tmp` |

**各持久化方式在云商城项目中的应用：**

| 中间件 | 持久化方式 | 挂载内容 | 挂载路径 |
|--------|-----------|---------|---------|
| Seata（生产版） | Bind Mount | 配置文件 | `/data/local/seata/conf/application.yml:/seata-server/resources/application.yml` |
| Seata（生产版） | Bind Mount | 日志文件 | `/data/local/seata/logs:/root/logs/seata` |
| RocketMQ NameServer | Bind Mount | 日志文件 | `/data/local/rmq/srv/logs:/root/logs` |
| RocketMQ NameServer | Bind Mount | 存储数据 | `/data/local/rmq/srv/store:/root/store` |
| RocketMQ Broker | Bind Mount | 配置文件 | `/data/local/rmq/broker01/conf/broker.conf:/home/rocketmq/.../broker.conf` |
| RocketMQ Broker | Bind Mount | 日志文件 | `/data/local/rmq/broker01/logs:/root/logs` |
| RocketMQ Broker | Bind Mount | 存储数据 | `/data/local/rmq/broker01/store:/root/store` |
| Redis Stack（生产版） | Bind Mount | 配置文件 | `/opt/redis/redis-stack.conf:/redis-stack.conf` |
| Redis Stack（生产版） | Bind Mount | 数据文件 | `/opt/redis/data:/data` |

**选择建议：**
- **配置文件挂载**：使用Bind Mount，方便运维人员直接修改配置
- **数据库数据持久化**：推荐使用Volume，由Docker管理数据，备份和迁移更方便
- **日志持久化**：使用Bind Mount，方便使用ELK等日志收集工具采集
- **敏感信息**：使用tmpfs或Docker Secrets，避免写入磁盘

---

## 第八章 Linux系统配置

### 8.1 虚拟内存（Swap）配置

当服务器物理内存不足时，Swap（交换分区）可以充当"虚拟内存"，将部分内存数据暂存到磁盘，防止系统因内存不足而OOM（Out of Memory）。

```bash
# 创建4GB大小的Swap文件
sudo dd if=/dev/zero of=/swapfile bs=1M count=4096

# 将Swap文件配置写入/etc/fstab，实现开机自动挂载
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

**命令参数详解：**

| 命令 | 参数 | 说明 |
|------|------|------|
| `dd` | 块设备复制工具，用于创建指定大小的文件 |
| `if=/dev/zero` | 输入文件为/dev/zero，提供连续的零字节 |
| `of=/swapfile` | 输出文件为/swapfile，位于根目录 |
| `bs=1M` | 块大小为1MB，每次读写1MB数据 |
| `count=4096` | 块数量为4096，总大小 = 1MB × 4096 = 4GB |
| `tee -a` | `-a` 表示追加模式，不覆盖原有内容 |
| `/etc/fstab` | 文件系统挂载表，系统启动时自动挂载其中定义的分区 |

**完整配置Swap的步骤：**

```bash
# 1. 创建Swap文件（4GB）
sudo dd if=/dev/zero of=/swapfile bs=1M count=4096

# 2. 设置Swap文件权限（仅root可读写，安全要求）
sudo chmod 600 /swapfile

# 3. 将文件格式化为Swap格式
sudo mkswap /swapfile

# 4. 启用Swap
sudo swapon /swapfile

# 5. 查看Swap状态
sudo swapon --show
# 或
free -h

# 6. 设置开机自动挂载
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

**使用场景：** 云商城服务器内存不足时，通过配置Swap文件扩展可用内存，防止容器因OOM被系统杀死。

**注意事项：**
- Swap不是内存的替代品，性能远低于物理内存，过度使用Swap会导致系统性能严重下降
- Swap文件大小建议：物理内存的1~2倍，或根据实际使用情况确定
- 云服务器（如阿里云ECS）的某些实例可能默认禁用Swap，需要手动配置
- 可使用 `free -h` 查看内存和Swap使用情况
- 如果服务器有多个磁盘，建议将Swap文件放在性能最好的磁盘上（如SSD）

---

## 附录 常见问题与解决方案

### 问题1：Docker服务无法启动

**现象：** `systemctl start docker` 失败

**可能原因与解决方案：**
| 原因 | 解决方案 |
|------|---------|
| Docker未安装 | 执行 `yum install -y docker-ce docker-ce-cli containerd.io` |
| 配置文件错误 | 检查 `/etc/docker/daemon.json` 的JSON格式是否正确 |
| 内核版本过低 | 确认内核版本 `uname -r`，建议3.10以上 |
| SELinux冲突 | 临时关闭SELinux：`setenforce 0` |

### 问题2：镜像拉取速度慢或失败

**现象：** `docker pull` 长时间无响应或超时

**解决方案：**
1. 配置国内镜像加速器（见第一章1.2节）
2. 配置后重启Docker：`systemctl daemon-reload && systemctl restart docker`
3. 如果使用代理，配置Docker代理：在 `/etc/systemd/system/docker.service.d/` 下配置HTTP_PROXY

### 问题3：容器启动后立即退出

**现象：** `docker ps` 看不到容器，`docker ps -a` 显示容器状态为 Exited

**可能原因与解决方案：**
| 原因 | 解决方案 |
|------|---------|
| 容器内进程没有前台运行 | 确保CMD/ENTRYPOINT命令前台运行，如Nginx需加 `-g daemon off;` |
| 端口被占用 | 更换宿主机端口或停止占用端口的进程 |
| 配置文件错误 | 查看容器日志：`docker logs <container>` |
| 内存不足 | 使用 `--memory` 限制内存或增加宿主机Swap |

### 问题4：docker-compose命令找不到

**现象：** `bash: docker-compose: command not found`

**解决方案：**
1. 确认下载路径和软链接是否正确
2. 检查执行权限：`ls -l /usr/local/bin/docker-compose`
3. 尝试使用 `docker compose`（空格分隔，Docker插件版本）

### 问题5：容器间无法通信

**现象：** 容器A无法访问容器B的服务

**可能原因与解决方案：**
| 原因 | 解决方案 |
|------|---------|
| 不在同一网络 | 创建自定义网络，将所有容器加入同一网络 |
| 防火墙限制 | 检查iptables/firewalld规则 |
| 使用了127.0.0.1 | 容器间通信应使用容器名或IP，而非localhost |
| 端口未暴露 | 确认容器是否正确暴露了服务端口 |

### 问题6：Seata容器启动失败

**现象：** Seata容器日志显示配置加载失败

**解决方案：**
1. 先使用基础版启动Seata，拷贝默认配置：`docker cp seata:/seata-server/resources/application.yml /data/local/seata/conf/`
2. 修改配置后，再使用生产版挂载配置启动
3. 确保宿主机配置目录存在且文件格式正确

### 问题7：RocketMQ客户端无法连接

**现象：** 应用报错 `connect to <broker> failed`

**解决方案：**
1. 检查Broker配置文件中的 `brokerIP1` 是否设置为宿主机可访问的IP
2. 确认NameServer地址配置正确
3. 检查防火墙是否开放了10911和9876端口
4. 使用 `telnet` 测试端口连通性

### 问题8：Redis连接被拒绝

**现象：** `Redis connection refused` 或 `NOAUTH Authentication required`

**解决方案：**
1. 确认Redis容器已启动：`docker ps | grep redis`
2. 确认密码配置正确：连接时使用 `-a 123456` 参数
3. 检查Redis是否绑定到了正确的网络接口：配置文件中 `bind 0.0.0.0`（允许所有IP连接）
4. 生产环境建议设置强密码并限制访问IP

### 问题9：磁盘空间不足

**现象：** 容器启动失败或系统报磁盘空间不足

**解决方案：**
1. 清理无用镜像：`docker image prune -a`
2. 清理停止的容器：`docker container prune`
3. 清理构建缓存：`docker builder prune`
4. 整体清理：`docker system prune -a --volumes`（谨慎使用，会删除所有未使用的资源）
5. 配置Swap扩展虚拟内存（见第八章）

### 问题10：Nacos集群模式部署注意事项

**现象：** 单机模式Nacos重启后配置丢失

**解决方案：**
1. 开发环境使用 `MODE=standalone`
2. 生产环境部署3节点集群，使用 `MODE=cluster`
3. 配置MySQL作为Nacos的持久化存储：在 `application.properties` 中配置 `spring.datasource.platform=mysql`
4. 挂载Nacos数据目录或对接MySQL，防止重启后配置丢失

---

> **文档版本：** v1.0  
> **适用项目：** mall-micro-cloud 云商城实训项目  
> **最后更新：** 2026年7月  
> **编写说明：** 本文档基于云商城实训项目各章节的Docker部署命令整理而成，所有命令均来自项目实战环境，可直接应用于同类微服务项目的容器化部署。