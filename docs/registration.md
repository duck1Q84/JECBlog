# 用户注册

本文说明 `POST /api/auth/register`。登录与 JWT 认证见 [登录文档](authentication.md)。
Controller 只调用 Service；Entity 不直接返回给客户端。

## 数据库准备

目标：Microsoft SQL Server，Server `10.32.97.1\Web`，Database `25jn0135`。
使用 SQL Server Authentication，凭据通过 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 传入。

学校环境已完成建表并验证注册成功。以下建表步骤仅供首次部署参考，现有环境不要重复执行。
在 SSMS 中选择 `25jn0135`，先执行只读检查：

```sql
SELECT DB_NAME() AS database_name;
SELECT TABLE_SCHEMA, TABLE_NAME
FROM INFORMATION_SCHEMA.TABLES
WHERE TABLE_TYPE = 'BASE TABLE'
ORDER BY TABLE_SCHEMA, TABLE_NAME;
```

确认 `dbo.jecblog_users` 没有与现有学校表重名后，执行 [001_create_jecblog_users.sql](sql/001_create_jecblog_users.sql)。
此脚本只创建项目表；数据库名不匹配或存在同名对象时抛错退出。不包含 ALTER、DROP、DELETE。
如果同名对象已存在，先核实归属与结构，不要删除、覆盖或用 ddl-auto=update 修改它。
账号需要目标 schema 的建表权限；无权限时请联系学校管理员。

当前开发配置为 `ddl-auto=update`，只应映射项目自己的表；学校现有练习表不得映射或修改。已创建的项目表不需要重复建表。
测试只操作独立 H2 内存数据库，不操作学校数据库。

| 列 | SQL Server 类型 | 约束/含义 |
| --- | --- | --- |
| id | BIGINT IDENTITY(1,1) | 主键 |
| email | NVARCHAR(254) | 非空、唯一；去除首尾空白并转小写 |
| password_hash | VARCHAR(60) | 非空，BCrypt 哈希，不保存明文 |
| display_name | NVARCHAR(100) | 非空，支持中文/日文 |
| role | VARCHAR(20) | 非空，默认 USER，本阶段仅允许 USER |
| created_at | DATETIME2(6) | 非空，由应用在创建时写入 UTC |
| updated_at | DATETIME2(6) | 非空，由应用在更新时写入 UTC |

唯一约束名为 `uk_jecblog_users_email`。服务层先检查重复，数据库唯一约束处理并发冲突，均返回 409。

## 启动

在仓库根目录的 Windows PowerShell 中执行：

```powershell
cd backend
$env:DB_URL = 'jdbc:sqlserver://10.32.97.1;instanceName=Web;databaseName=25jn0135;encrypt=true;trustServerCertificate=true'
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

`Started JecBlogApplication` 表示启动成功；若提示缺少表，先执行上面的建表步骤。

## 请求与校验

Content-Type：`application/json`。注册和登录无需 Token。API 使用显式 Bearer Header 和无状态认证，不使用 Cookie/Session 认证，因此不要求 CSRF token。
其他请求仍受 Spring Security 保护。请求不接受角色赋值，服务端固定设置 USER。

- email：必填、有效邮箱格式、最多 254 字符；首尾空白移除、转小写后校验。
- password：必填、8–72 字符，且 UTF-8 编码不得超过 72 字节；不会自动裁剪或截断。
- displayName：必填、去除首尾空白后 1–100 字符。

```http
POST http://localhost:8080/api/auth/register
Content-Type: application/json

{
  "email": "newdb-test@example.com",
  "password": "<YOUR_TEST_ACCOUNT_PASSWORD>",
  "displayName": "New DB Test"
}
```

成功返回 **201 Created**（id 和时间为示例；时间字段使用 UTC）：

```json
{
  "id": 1,
  "email": "student@example.com",
  "displayName": "Student",
  "role": "USER",
  "createdAt": "2026-09-28T06:00:00.123456",
  "updatedAt": "2026-09-28T06:00:00.123456"
}
```

重复邮箱返回 **409 Conflict**：

```json
{
  "code": "EMAIL_ALREADY_EXISTS",
  "message": "Email is already registered",
  "fieldErrors": {}
}
```

校验失败返回 **400 Bad Request**，例如：

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Invalid request fields",
  "fieldErrors": { "email": "must be a well-formed email address" }
}
```

错误响应不包含输入值、密码哈希、SQL 或堆栈；意外异常返回通用 500 响应。
不要开启会记录请求体或校验异常详情的调试日志。配置已限制 Spring MVC 校验异常解析器的 DEBUG 输出；
RegisterRequest 的 toString 也不包含字段值。

## PowerShell 手动测试

另开 PowerShell，使用专门的测试账号：

```powershell
$body = @{
    email = 'student@example.com'
    password = 'TestPass123!'
    displayName = 'Student'
} | ConvertTo-Json

Invoke-RestMethod -Method Post -Uri 'http://localhost:8080/api/auth/register' `
    -ContentType 'application/json; charset=utf-8' `
    -Body ([System.Text.Encoding]::UTF8.GetBytes($body))
```

1. 首次请求成功，响应没有 password/passwordHash。
2. 再次执行相同请求（或将邮箱改为大写），应返回 409；PowerShell 会将非 2xx 响应显示为错误。
3. 将 email 改为 `invalid`、密码改为 `short`，或删除任一字段，应返回 400，不新增记录。
4. 在 SSMS 执行只读查询确认项目表，不查询或修改学校练习表：

```sql
SELECT id, email, display_name, role, created_at, updated_at,
       CASE WHEN password_hash LIKE '$2%' AND LEN(password_hash) = 60
            THEN 'bcrypt format' ELSE 'unexpected format' END AS password_storage
FROM dbo.jecblog_users
WHERE email = N'student@example.com';
```

此查询仅检查格式；自动化测试通过 PasswordEncoder.matches 验证哈希匹配。

## 自动化验证

从 `backend/` 执行 ` .\mvnw.cmd test`。
测试覆盖注册、哈希存储、UTF-8 密码边界、字段校验、唯一约束、重复邮箱、角色保护、安全过滤器及错误脱敏。
SQL Server 2601/2627 并发唯一约束错误的转换采用单元测试；真实 SQL Server 联调仍需在学校数据库环境完成。
