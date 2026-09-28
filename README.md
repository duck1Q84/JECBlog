# JECBlog

卒業制作プロジェクト：多用户技术博客系统。

当前已实现后端用户注册接口；登录、JWT、文章、评论、点赞和管理功能尚未实现。注册接口说明及手动测试见 [注册文档](docs/registration.md)。

## 技术栈与目录

- `frontend/`：Vue 3、Vite 8、Vue Router 4、Pinia 3、Axios；使用 Composition API。
- `backend/`：Java 17、Spring Boot 3.5.16、Maven Wrapper 3.3.4（Maven 3.9.11）。
  包含 Web、JPA、Security、Validation、Microsoft SQL Server JDBC Driver、Lombok。
- `docs/`：后续项目文档。

后端按 Controller → Service → Repository 分层，API 使用 DTO 和 `/api` 前缀。
注册接口为 `POST /api/auth/register`，使用 BCrypt 保存密码哈希，邮箱由数据库唯一约束保护。

## 环境要求

- JDK 17+，正确设置 `JAVA_HOME`。本次验证使用 Java 21。
- Node.js 20.19+（20.x）或 22.12+，本次验证使用 Node.js 24 和 npm 11。
- 数据库：Microsoft SQL Server；Server：`10.32.97.1\Web`；Database：`25jn0135`；认证方式：SQL Server Authentication。使用学校分配的账号，不创建新数据库。
- 不需要全局 Maven；Wrapper 首次执行需要联网下载 Maven 和依赖。

## 后端启动（Windows PowerShell）

使用学校已有数据库 `25jn0135`，不要执行 CREATE DATABASE。不得修改或删除学校现有练习表及其数据；JECBlog 只能创建本项目自己的表。
使用已确认的命名实例 `Web`，不假定其端口为 1433。若需要显式指定端口，必须使用学校确认的实际端口。

从仓库根目录执行：

```powershell
cd backend
$env:DB_URL = 'jdbc:sqlserver://10.32.97.1;instanceName=Web;databaseName=25jn0135;encrypt=true;trustServerCertificate=true'
$env:DB_USERNAME = Read-Host 'SQL Server 用户名'
$dbCredential = Get-Credential -UserName $env:DB_USERNAME -Message '输入 SQL Server 密码'
$env:DB_PASSWORD = $dbCredential.GetNetworkCredential().Password
.\mvnw.cmd spring-boot:run
```

`DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 均为必填环境变量，不写入仓库。
Spring Boot 不自动读取 `.env` 文件。HTTP 端口默认 `8080`，可通过 `SERVER_PORT` 修改，
与 SQL Server 端口无关。JDBC 驱动和 Hibernate 方言根据连接自动识别；驱动版本由 Spring Boot 管理。

示例按学校开发环境要求启用加密并信任服务器证书；`trustServerCertificate=true` 不校验证书，
详见 [Microsoft JDBC 加密说明](https://learn.microsoft.com/en-us/sql/connect/jdbc/connecting-with-ssl-encryption)。

### 表名与开发环境 DDL

默认保留 `spring.jpa.hibernate.ddl-auto=validate`，不自动修改数据库结构。
首次启动注册功能前，在 SSMS 选择 `25jn0135` 并检查表名，再执行 [建表脚本](docs/sql/001_create_jecblog_users.sql)，只创建 `dbo.jecblog_users`。脚本遇到同名对象会停止，不修改现有对象；具体步骤见 [注册文档](docs/registration.md)。
后续所有实体表、关联表必须使用 `jecblog_` 前缀（如 `jecblog_users`、`jecblog_article_tags`），
通过 `@Table`、`@JoinTable` 显式声明，并在建表前检查实际 schema 下是否已有同名表。
前缀本身不能证明无冲突；如果已有同名的非本项目表，先调整映射，禁止覆盖或删除。

仅在核对实体映射、表名及权限后，开发环境可用以下命令启用增量更新：

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.jpa.hibernate.ddl-auto=update'
```

`update` 会修改映射对应的表，并非只读；不要将学校已有表映射为本项目实体。
学校数据库禁止使用 `create`、`create-drop` 或删除现有表的 SQL。

### 验证 SQL Server 连接

1. 在 SSMS 等客户端将 Server 设为 `10.32.97.1\Web`，选择 SQL Server Authentication，连接数据库 `25jn0135`。
2. 执行以下只读查询，确认数据库及现有表名（结果受账号的元数据可见权限限制）：

```sql
SELECT DB_NAME() AS database_name;
SELECT TABLE_SCHEMA, TABLE_NAME
FROM INFORMATION_SCHEMA.TABLES
WHERE TABLE_TYPE = 'BASE TABLE'
ORDER BY TABLE_SCHEMA, TABLE_NAME;
```

3. 设置上述环境变量后启动后端，确认 Hikari 连接池成功建立连接、JPA EntityManagerFactory 初始化成功，
   并出现 `Started JecBlogApplication`，且没有登录失败、网络连接或数据库访问错误。
   若连接失败，请核对实例名 `Web`、账号和数据库权限；若需端口连接，请向学校确认实际端口，不要自行猜测。

Spring Security 仅匿名开放 `POST /api/auth/register`，其他请求拒绝访问（401/403）；未启用登录页或 HTTP Basic。注册不会建立登录状态。
本次 H2 测试不验证真实 SQL Server 连通性或账号权限。

## 前端启动（另开 PowerShell）

从仓库根目录执行：

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

访问终端显示的地址（通常为 `http://localhost:5173`），应看到 JECBlog 骨架首页。
首页不依赖后端请求。开发服务器将 `/api` 代理到 `http://localhost:8080`；如修改后端端口，
需同步修改 `vite.config.js`。Axios 实例位于 `src/api/client.js`。
Pinia 已注册，尚未创建业务 store。

Vite 设置 `resolve.preserveSymlinks: true`，避免 Windows 网络映射盘 Z: 被解析为 UNC 路径后构建失败。

## 测试和构建

后端（从 `backend/` 执行）：

```powershell
.\mvnw.cmd test
```

测试使用 `src/test/resources/application-test.yml` 中的 H2 内存数据库，
不需要 SQL Server 或数据库环境变量。H2 仅属于 test 依赖，不用于正常运行。
上下文测试验证基础依赖和自动配置能启动，不代表已验证 SQL Server 连接。

前端（从 `frontend/` 执行）：

```powershell
npm.cmd run build
```

生成 `frontend/dist/`。可执行 `npm.cmd run preview` 并打开终端地址检查构建后的首页。

`node_modules/`、`dist/`、`target/`、环境文件和日志均由 `.gitignore` 排除。
不要提交密码、JWT Secret 或 API Key。
