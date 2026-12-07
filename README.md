# JECBlog

卒業制作プロジェクト：多用户技术博客系统。用户界面统一使用日语。

## 已实现功能

| 功能 | 说明文档 |
| --- | --- |
| 注册、登录、JWT（USER / ADMIN） | [注册](docs/registration.md)、[登录与 JWT](docs/authentication.md) |
| 文章 CRUD、草稿/公开、Markdown 编辑与预览、封面 URL | [文章接口](docs/articles.md)、[文章编辑页](docs/article-editor.md) |
| 分类、标签（选择、搜索、登录用户创建） | [Category + Tag](docs/categories-tags.md)、[标签创建](docs/tag-creation.md) |
| TOP：关键词 / 分类 / 多标签筛选、新着・人気顺 | [TOP 页面](docs/top-page.md)、[搜索](docs/search.md) |
| 人気记事ランキング（週間・月間・全期間 上位10件） | [Ranking](docs/ranking.md) |
| Profile / MyPage | [Profile / MyPage](docs/profile-mypage.md) |
| 图片上传（头像、文章封面；存数据库） | [画像アップロード](docs/images.md) |
| 忘记密码：邮件链接重置（30 分钟、一次有效） | [パスワード再設定](docs/password-reset.md) |
| 点赞、评论与回复 | [点赞](docs/likes.md)、[评论](docs/comments.md)、[互动 UI](docs/article-interactions.md) |
| 管理后台：Dashboard、用户、文章、评论、分类/标签管理 | [基础](docs/admin-foundation.md)、[Dashboard](docs/admin-dashboard.md)、[用户](docs/admin-users.md)、[文章](docs/admin-articles.md)、[评论](docs/admin-comments.md)、[分类/标签](docs/admin-classifications.md) |

各阶段的进度与验证记录见 [PROJECT_STATUS.md](docs/PROJECT_STATUS.md)（最新追记优先，旧记录仅作历史）。
答辩资料（日语）：[卒業制作概要](docs/defense/overview.md)、[デモ手順書](docs/defense/demo-script.md)、[ER図](docs/design/jecblog-er.png)；[初期セットアップ手順書](docs/setup-guide.md)；真实环境总合确认清单：[manual-walkthrough.md](docs/manual-walkthrough.md)。
未实现：管理操作审计日志、Refresh Token、注册时的邮箱验证。

## 技术栈与目录

- `frontend/`：Vue 3（Composition API）、Vite 8、Vue Router 4、Pinia 3、Axios；Markdown 使用 markdown-it、highlight.js、DOMPurify。
- `backend/`：Java 17+、Spring Boot 3.5.16、Maven Wrapper；Web、JPA、Security、Validation、JWT、SQL Server JDBC Driver、Lombok。
- `docs/`：功能说明、REST Client 请求集（`*.http`）、人工审核用 SQL（`docs/sql/`）、设计图（`docs/design/`）。

后端按 Controller → Service → Repository 分层，API 使用 DTO 和 `/api` 前缀；管理 API 为 `/api/admin/**`，后端校验 ADMIN 角色。

## 环境要求

- JDK 17+，正确设置 `JAVA_HOME`（验证使用 Java 21）。
- Node.js 20.19+（20.x）或 22.12+（验证使用 Node.js 24）。学校环境的 Node 位于 `Z:\tools\nodejs`，使用 `npm.cmd`。
- 数据库：Microsoft SQL Server，Server `10.32.97.1\SOTSU`，Database `25jn01_G08`，Schema `dbo`，SQL Server Authentication。
- 不需要全局 Maven；Wrapper 首次执行需要联网下载 Maven 和依赖。

## 后端启动（Windows PowerShell）

使用学校分配的数据库 `25jn01_G08`，不要执行 CREATE DATABASE。不得修改或删除学校现有练习表及其数据；JECBlog 只使用 `dbo.jecblog_*` 表。
使用命名实例 `SOTSU`，不假定端口为 1433。

```powershell
cd backend
$env:DB_URL = 'jdbc:sqlserver://10.32.97.1;instanceName=SOTSU;databaseName=25jn01_G08;encrypt=true;trustServerCertificate=true'
$env:DB_USERNAME = Read-Host 'SQL Server 用户名'
$dbCredential = Get-Credential -UserName $env:DB_USERNAME -Message '输入 SQL Server 密码'
$env:DB_PASSWORD = $dbCredential.GetNetworkCredential().Password
# JWT_SECRET is a Base64-encoded random key. Reuse the existing secret when set.
if (-not $env:JWT_SECRET) {
    $jwtKeyBytes = New-Object byte[] 32
    $jwtRng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $jwtRng.GetBytes($jwtKeyBytes) } finally { $jwtRng.Dispose() }
    $env:JWT_SECRET = [Convert]::ToBase64String($jwtKeyBytes)
}
.\mvnw.cmd spring-boot:run
```

`DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`JWT_SECRET` 均为必填环境变量，不写入仓库。JWT_SECRET 必须为至少 32 个随机字节的 Base64 编码，缺失或过短会启动失败。JWT 默认有效期 3600 秒，可用 `JWT_EXPIRATION_SECONDS` 设置为 60–86400 秒。重启时复用相同密钥；替换密钥会使旧 Token 失效。
### 邮件（密码重置，可选）

不设置 `MAIL_HOST` 时不发送邮件，重置链接输出到后端日志（`MAIL_HOST is not set; ... Development link ...`），本地演示可直接复制使用。
要实际发信时设置以下环境变量（密码同样不写入仓库）：

| 变量 | 说明 |
| --- | --- |
| `MAIL_HOST` / `MAIL_PORT` | SMTP 服务器与端口（默认 587，STARTTLS） |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | SMTP 账号与密码（Gmail 需使用“应用专用密码”） |
| `MAIL_FROM` | 发件人地址，省略时使用 `MAIL_USERNAME` |
| `FRONTEND_BASE_URL` | 邮件中链接的前端地址，默认 `http://localhost:5173` |
| `MAIL_SMTP_AUTH` / `MAIL_STARTTLS` | 默认 `true`；不需要认证或 TLS 的服务器设为 `false` |

Spring Boot 不自动读取 `.env` 文件。HTTP 端口默认 `8080`，可通过 `SERVER_PORT` 修改。
示例按学校开发环境要求启用加密并信任服务器证书；`trustServerCertificate=true` 不校验证书，
详见 [Microsoft JDBC 加密说明](https://learn.microsoft.com/en-us/sql/connect/jdbc/connecting-with-ssl-encryption)。

### 表结构与迁移

配置为 `spring.jpa.hibernate.ddl-auto=validate`：Hibernate 只校验映射，不创建或修改表。

- 新数据库的初始化步骤见 [SQLSERVER_INITIALIZATION.md](docs/SQLSERVER_INITIALIZATION.md)。
- 表结构变更以 `docs/sql/` 下的编号脚本提供，由人工审核后在 SSMS 中手动执行，不自动执行。当前学校数据库已应用到 014；`015_add_images.sql`（图片上传）、`016_add_password_reset_tokens.sql`（密码重置）需在启动新版后端前手动执行。
- 新版后端依赖对应的列，启动前先确认所需迁移已执行；已有数据库不要重跑全部初始化脚本。
- 学校数据库禁止使用 `create`、`create-drop`、`update` 或删除现有表的 SQL；`create-drop` 仅用于隔离的 H2 测试。
- 所有表、关联表使用 `jecblog_` 前缀，并通过 `@Table`、`@JoinTable` 显式声明。

### 验证 SQL Server 连接

1. 在 SSMS 中将 Server 设为 `10.32.97.1\SOTSU`，选择 SQL Server Authentication，连接数据库 `25jn01_G08`。
2. 执行只读查询确认数据库和表：

```sql
SELECT DB_NAME() AS database_name;
SELECT TABLE_SCHEMA, TABLE_NAME
FROM INFORMATION_SCHEMA.TABLES
WHERE TABLE_TYPE = 'BASE TABLE' AND TABLE_NAME LIKE 'jecblog[_]%'
ORDER BY TABLE_SCHEMA, TABLE_NAME;
```

3. 设置环境变量后启动后端，确认出现 `Started JecBlogApplication`，且没有登录失败、网络或 schema validation 错误。

## 前端启动（另开 PowerShell）

```powershell
$env:PATH = "Z:\tools\nodejs;$env:PATH"   # 学校环境
cd frontend
npm.cmd ci            # 首次或依赖变化时
npm.cmd run dev
```

访问终端显示的地址（通常为 `http://localhost:5173`）。开发服务器将 `/api` 代理到 `http://localhost:8080`；如修改后端端口，需同步修改 `vite.config.js`。
Vite 设置 `resolve.preserveSymlinks: true`，避免 Windows 网络映射盘 Z: 被解析为 UNC 路径后构建失败。
正式部署需要静态服务器把 Vue History 路由回退到 `index.html`，并将 `/api` 反向代理到后端；Vite 开发代理不是生产配置。

## 测试和构建

后端（`backend/`）：

```powershell
.\mvnw.cmd test
```

测试使用 `src/test/resources/application-test.yml` 中的 H2 内存数据库，不需要 SQL Server 或数据库环境变量，因此不代表已验证真实 SQL Server。

前端（`frontend/`）：

```powershell
npm.cmd run build                       # 生成 frontend/dist/
node --test                             # 单元测试
node tests/ranking.browser.mjs          # 浏览器测试（需先 build）
```

`frontend/tests/*.browser.mjs` 使用本地模拟 API 和无头 Edge，不连接后端或数据库；截图输出到 `backend/target/` 下。

`node_modules/`、`dist/`、`target/`、环境文件和日志均由 `.gitignore` 排除。不要提交密码、JWT Secret、真实 Token 或 API Key。
