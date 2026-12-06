# 简账

前端和后端在同一工作区内独立构建。项目设计见 [整体架构设计](docs/design/02.整体架构设计.md)、[数据库设计](docs/design/03.数据库设计.md) 和 [API 接口设计](docs/design/04.API接口设计.md)，页面交互参照 [原型](prototype/index.html)。

## 开发环境

| 工程 | 版本基线 |
| --- | --- |
| 后端 | JDK 17、Maven 3.9、Spring Boot 3.5 |
| 前端 | Node.js 22.12 或以上、pnpm 12.21.0、Vue 3、Vite 8 |
| 数据库 | MySQL 8.4，使用严格 SQL 模式 |

直接依赖见 `backend/pom.xml` 和 `frontend/package.json`。前端安装以 `frontend/pnpm-lock.yaml` 为准。

## 本地启动

### MySQL

开始开发数据访问模块时，在本地 MySQL 创建空数据库 `ledger_lite`，字符集设为 `utf8mb4`，排序规则设为 `utf8mb4_0900_bin`。在 MySQL 客户端选中该库，再执行现有建表脚本。

```sql
USE ledger_lite;
SOURCE scripts/sql/schema.sql;
SELECT @@SESSION.sql_mode;
```

以上路径以从项目根目录启动 MySQL 客户端为前提。确认 SQL 模式包含 `STRICT_TRANS_TABLES` 或 `STRICT_ALL_TABLES`。运行账号使用专用数据库用户，建表由拥有 DDL 权限的用户单独执行。JDBC 默认将连接会话设置为 UTC。

### 后端

设置 `LEDGER_JWT_SIGNING_KEY` 为一个由 32 字节随机数据编码得到的 Base64 值，并在同一开发环境的每次启动中复用。注册建立的会话使用该密钥签发和验证，换密钥会使旧 Cookie 失效。可用 `openssl rand -base64 32` 生成，按本地凭据保存。

在项目根目录的 PowerShell 中运行：

```powershell
Set-Location backend
$env:LEDGER_DB_USERNAME = '<数据库运行账号>'
$env:LEDGER_DB_PASSWORD = '<数据库运行账号密码>'
$env:LEDGER_JWT_SIGNING_KEY = '<本地 JWT 签名密钥>'
mvn spring-boot:run
```

数据库地址默认指向 `127.0.0.1:3306/ledger_lite`，可用 `LEDGER_DB_URL` 覆盖。后端默认监听 `127.0.0.1:8080`，可用 `LEDGER_SERVER_ADDRESS` 和 `LEDGER_SERVER_PORT` 覆盖。本地 HTTP 使用默认 Cookie 设置，HTTPS 环境设置 `LEDGER_SECURE_COOKIES=true`。

联通检查只调用 `GET /api/csrf-token`，可在数据库尚未配置时使用。注册功能需要连接已建表的数据库。应用启动时关闭自动建表。

### 前端

在另一个 PowerShell 窗口从项目根目录运行：

```powershell
Set-Location frontend
pnpm install --frozen-lockfile
pnpm dev
```

打开终端打印的地址。已有会话会进入账本列表，否则进入登录页。首次使用可在登录页选择「创建账号」，也可访问 `/register`。登录后可通过 `/ledgers/1` 预览账本内导航，`/setup` 可检查安全凭证初始化。Vite 将同源 `/api` 转发至 `http://127.0.0.1:8080`。如果调整了后端端口，在启动 Vite 前同步设置 `LEDGER_API_TARGET`。

## 构建和扩展

- 在 `backend` 运行 `mvn clean verify`，可执行 JAR 生成于 `backend/target/`。
- 在 `frontend` 运行 `pnpm typecheck` 检查 TypeScript 和 Vue 组件类型。`pnpm build` 先检查类型，再生成 `frontend/dist/` 静态产物。`pnpm preview` 支持本地构建预览和同源 API 转发。
- 后端基础包为 `com.ledgerlite`。随后按设计在 `modules` 下增加业务模块，认证与会话过滤器放在 `security`，清理任务放在 `jobs`。
- 前端路由、会话展示状态和 HTTP 客户端分别位于 `src/router`、`src/stores` 和 `src/api`。后续业务页面按设计归入 `src/views`。登录、退出等认证边界变更成功后，调用 `resetCsrfToken()` 清除旧令牌，下一次写请求会初始化新凭证。
- 注册和登录共用 CSRF 初始化、JWT 签发和 MySQL 会话校验。连续输错 5 次会锁定新登录 15 分钟。退出登录入口位于右上角账号菜单，确认后撤销当前会话，并将同一浏览器的标签页带回登录页。
