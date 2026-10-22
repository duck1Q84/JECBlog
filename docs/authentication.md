# 登录与 JWT 认证

## 范围

实现 `POST /api/auth/login`，复用现有 BCrypt PasswordEncoder 和 `dbo.jecblog_users`。
本文描述认证模块；文章基础 CRUD 见 [文章文档](articles.md)。评论/回复和点赞接口已实现；管理后台及 Refresh Token 尚未实现。

注册和登录 POST、文章列表和详情 GET 允许匿名访问；文章草稿可见性由服务层校验。其他路径默认必须认证。
使用 Spring Security 的 BearerTokenAuthenticationFilter → JwtAuthenticationProvider → JwtDecoder，
将验证后的 JWT 转换为 Authentication，principal 名称是用户 id，角色映射为 `ROLE_USER`。
参考 [Spring Security JWT 文档](https://docs.spring.io/spring-security/reference/6.5/servlet/oauth2/resource-server/jwt.html)。

## 环境与启动（Windows PowerShell）

沿用现有 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`。连接目标为 `10.32.97.1\Web` / `25jn0135`。
新增必填环境变量 `JWT_SECRET`：Base64 编码的随机密钥，解码后至少 32 字节；没有默认值。
程序会拒绝缺失、错误编码或过短的密钥。不要把密钥写入源码、文档或提交到 Git。

在启动后端的同一个 PowerShell 中执行以下代码，仅在尚未设置密钥时生成：

```powershell
if (-not $env:JWT_SECRET) {
    $jwtKeyBytes = New-Object byte[] 32
    $jwtRng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $jwtRng.GetBytes($jwtKeyBytes) } finally { $jwtRng.Dispose() }
    $env:JWT_SECRET = [Convert]::ToBase64String($jwtKeyBytes)
}
$env:JWT_EXPIRATION_SECONDS = '3600'
cd backend
.\mvnw.cmd spring-boot:run
```

环境变量只保留在当前 PowerShell 及其子进程。重启时应从外部安全配置复用同一密钥；
重新生成密钥会让旧 Token 立即失效。测试环境每次生成临时密钥，不需要配置真实 JWT_SECRET。

JWT 使用 HS256，默认有效期 1 小时；`JWT_EXPIRATION_SECONDS` 允许 60–86400 秒。
包含 `sub`（用户 id）、`email`、`role`、`iss=jecblog`、`iat`、`exp`。
JWT 不包含密码或哈希；JWT Payload 可被读取，签名不等于加密。
没有 Refresh Token，过期后重新登录。客户端通过 Authorization Header 传递 Token；
URL 参数、Cookie 和 Session 不用于认证。角色来自签发时的数据库记录，Token 到期前不会每次查询数据库。

## 请求与响应

```http
POST /api/auth/login
Content-Type: application/json

{
  "email": "student@example.com",
  "password": "TestPass123!"
}
```

邮箱会去除首尾空白并转小写。邮箱格式与必填字段由后端验证；密码不裁剪，最多 72 个 UTF-8 字节。

成功返回 **200 OK**（Token 为占位示例）：

```json
{
  "accessToken": "eyJ...<实际返回的JWT>...",
  "tokenType": "Bearer",
  "user": {
    "id": 1,
    "email": "student@example.com",
    "displayName": "Student",
    "role": "USER"
  }
}
```

错误密码或不存在账号均返回 **401 Unauthorized**，不区分原因：

```json
{
  "code": "INVALID_CREDENTIALS",
  "message": "Invalid email or password",
  "fieldErrors": {}
}
```

缺失字段、无效邮箱等请求格式错误返回 400。缺失、过期、篡改或无法验证的 Token 访问受保护路径返回 401：

```json
{
  "code": "UNAUTHORIZED",
  "message": "Authentication required",
  "fieldErrors": {}
}
```

Header 示例：

```http
Authorization: Bearer <accessToken>
```

## PowerShell 手动验证

先使用已经注册的测试账号；下面密码仅是示例账号的测试密码。

```powershell
$loginBody = @{
    email = 'student@example.com'
    password = 'TestPass123!'
} | ConvertTo-Json

$login = Invoke-RestMethod -Method Post `
    -Uri 'http://localhost:8080/api/auth/login' `
    -ContentType 'application/json; charset=utf-8' `
    -Body ([System.Text.Encoding]::UTF8.GetBytes($loginBody))

$headers = @{ Authorization = "Bearer $($login.accessToken)" }
$login.user
```

使用受保护测试接口 `GET /api/test/protected` 验证 JWT。接口没有业务逻辑，也不读写数据库。
携带有效 Token 返回 200：

```json
{ "message": "authenticated" }
```

```powershell
# 登录后，使用上面获得的 $headers，预期返回 authenticated
Invoke-RestMethod -Method Get -Uri 'http://localhost:8080/api/test/protected' -Headers $headers

# 未带 Token，预期 401
try {
    Invoke-WebRequest -UseBasicParsing -Method Get -Uri 'http://localhost:8080/api/test/protected'
} catch {
    [int]$_.Exception.Response.StatusCode
}

# 无效 Token，预期 401
try {
    Invoke-WebRequest -UseBasicParsing -Method Get `
        -Uri 'http://localhost:8080/api/test/protected' `
        -Headers @{ Authorization = 'Bearer invalid' }
} catch {
    [int]$_.Exception.Response.StatusCode
}
```

将密码改错或改用不存在的邮箱，登录应返回相同 401；将 Token 改为 `invalid`，受保护请求也应返回 401。
如需手动验证过期，可临时设置 `JWT_EXPIRATION_SECONDS=60`、重启并重新登录，等待超过 60 秒后再请求。
完成后恢复 3600。不要把 Token 上传到第三方解析网站。

Postman：发送 JSON 登录请求，在后续请求的 Authorization 页选择 Bearer Token，粘贴 accessToken。
使用 GET `/api/test/protected`：有效 Token 返回 200 和 authenticated；无 Token 或无效 Token 返回 401。

## 自动化测试

在 `backend/` 中运行 ` .\mvnw.cmd test`。
测试使用 H2 和运行时随机密钥，覆盖登录成功、错误密码、不存在账号、有效 JWT 解析、权限转换、
缺失 Token、过期、篡改、无签名、错误签发方、缺失必要声明、密钥强度及原有注册回归。
测试源中有独立的受保护测试接口用来验证 GET/POST 均可通过认证，它不会进入生产 JAR。
