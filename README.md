# Assistant 项目启动说明

本项目包含两个子项目：

- `assistant-backend`：Spring Boot 后端，默认端口 `8080`
- `assistant-web`：Vite + React 前端，默认端口 `5173`

## 环境要求

- JDK 17 或更高版本
- Maven
- Node.js
- npm
- Docker Desktop（推荐，用于启动本地 MySQL）
- MySQL 8.x（用于持久化上传文档元数据，默认库名 `assistant`；可用 Docker 启动）
- Redis 7.x（用于短期对话上下文缓存；可用 Docker 启动）

## 初始化 MySQL

推荐使用 Docker 启动本地 MySQL 和 Redis：

```powershell
docker compose up -d mysql redis
```

本地默认连接配置为：

```text
host: localhost
port: 3306
database: assistant
username: root
password: 123456
```

使用 `docker-compose.yml` 启动时会自动创建 `assistant` 数据库。如果使用自己安装的 MySQL，首次启动前需要手动创建数据库：

```sql
CREATE DATABASE IF NOT EXISTS assistant
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
```

后端启动时会自动执行 `assistant-backend/src/main/resources/schema.sql`，创建 `rag_documents` 表。

停止 Docker MySQL：

```powershell
docker compose stop mysql redis
```

Redis 默认监听 `localhost:6379`，用于保存最近 20 条对话上下文，并设置 7 天过期时间。完整会话和消息历史保存在 MySQL。

复杂任务执行采用“粗粒度计划 + 步内多轮 ReAct”内核：

- 整个任务默认最多执行 `6` 轮
- 单个步骤默认最多执行 `3` 轮

可通过以下环境变量调整：

- `ASSISTANT_REACT_MAX_ROUNDS`
- `ASSISTANT_REACT_MAX_ROUNDS_PER_STEP`

## 启动后端

在项目根目录执行：

```powershell
cd assistant-backend
mvn spring-boot:run
```

后端默认使用 `local` profile，并监听：

```text
http://localhost:8080
```

如果不使用本地配置文件，需要自行设置以下环境变量：

```powershell
$env:AI_DASHSCOPE_API_KEY="你的 DashScope API Key"
$env:PINECONE_API_KEY="你的 Pinecone API Key"
$env:SEARCHAPI_API_KEY="你的 SearchApi API Key"
```

## 启动前端

另开一个终端，在项目根目录执行：

```powershell
cd assistant-web
npm install
npm run dev
```

前端访问地址：

```text
http://localhost:5173
```

前端开发服务已在 `assistant-web/vite.config.ts` 中配置 `/api` 代理，默认转发到：

```text
http://localhost:8080
```

## 推荐启动顺序

1. 先启动 `assistant-backend`
2. 确认后端监听 `8080`
3. 再启动 `assistant-web`
4. 浏览器打开 `http://localhost:5173`

## 停止服务

在对应终端中按 `Ctrl+C` 即可停止服务。

如果服务在后台运行，可查询端口占用：

```powershell
Get-NetTCPConnection -LocalPort 8080,5173
```

再按进程 ID 停止：

```powershell
Stop-Process -Id <进程ID>
```
