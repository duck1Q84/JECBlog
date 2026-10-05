# Profile / MyPage

## API

所有接口必须携带有效 Bearer Token，当前用户固定取 JWT subject。
缺失、无效 Token 或已删除账号返回 401。

- GET /api/users/me：返回 UserResponse，包括 id/email/displayName/bio/avatarUrl/role/createdAt/updatedAt，不包含 passwordHash。
- PUT /api/users/me：只接受 displayName/bio/avatarUrl，返回更新后的 UserResponse。
  额外的 id/userId/email/passwordHash/role/createdAt 等字段不会参与修改。
  displayName 必填、去除首尾空白后最多 100 字符；bio 最多 1000；avatarUrl 最多 500。
  avatarUrl 允许为空，非空必须为含主机名、不含用户名密码的绝对 HTTP/HTTPS URL。
  服务端只保存地址，不下载图片。空白头像 URL 转换为 null。
  完整更新中省略 bio/avatarUrl 会清除对应字段，校验失败返回 400。
- GET /api/users/me/articles?page=0&size=10：仅本人文章，包含 DRAFT/PUBLISHED，
  按 createdAt DESC、id DESC，返回 content/page/size/totalElements/totalPages。
  page >= 0，size 为 1–100，偏移量不超过 Integer.MAX_VALUE。
  空页返回 200 和空 content。无 category/tag 过滤。

## 数据库

只扩展现有 dbo.jecblog_users：
- bio：可空 nvarchar(1000)
- avatar_url：可空 nvarchar(500)

不新增实体或表，不修改学校练习表。沿用既有 ddl-auto=update，
启动后 Hibernate 添加两列；历史账号对应字段为空。
注册继续工作，UserResponse 新增两个可空字段；登录 DTO 保持不变。
自动测试使用隔离 H2，不代表已对学校 SQL Server 执行变更。

## REST Client

保留已有环境变量，在 backend 运行：
```powershell
.\mvnw.cmd spring-boot:run
```

打开 [profile-mypage.http](profile-mypage.http)，填写已注册的测试账号：
1. 执行 login，然后 GET 资料，确认身份正确且不含密码哈希。
2. PUT 更新资料，再 GET 确认持久化。
3. 执行带 role/id/email 的 PUT，确认角色、账号和身份不变。
4. 先用已有文章 API 为两个账号各建公开文章与草稿，获取自己的文章时确认只含本人。
5. 换另一个账号登录，重复 GET；即使传 userId 参数也只能获取 Token 对应账号数据。
6. 三个无 Token 请求均应返回 401；非法字段返回 400。
这些 PUT 会修改测试账号资料，测试后可用同一 API 恢复。

## 前端

仓库原先没有 auth store 或登录页，本次增加最小 Pinia auth store、登录页和路由保护，
复用既有 Axios 实例。Token 保存在当前标签页 sessionStorage，退出或收到 401 时清除。
全量资料加载和保存后同步 auth store；不保存密码。

页面：
- /login：使用现有后端登录接口
- /mypage：资料、头像/占位、本人文章分页
- /profile/edit：资料编辑，保存后返回 MyPage，取消不提交
- /articles/:id：MyPage 查看文章入口，正文按纯文本展示
- /articles/:id/edit：MyPage 编辑入口，复用既有文章 API，保留分类/标签关联

未登录访问受保护页面跳转登录页，登录后返回原页面。
头像加载失败显示占位；无文件上传。所有页面显示加载和错误状态。
文章编辑权限在前后端均校验。Markdown 不作为原始 HTML 执行。

启动前端：
```powershell
$env:Path = "Z:\tools\nodejs;" + $env:Path
cd frontend
npm.cmd run dev
```

手动验证：
1. 未登录访问 /mypage，应跳转登录；登录后显示当前账号。
2. 编辑名称、简介和头像 URL，保存后资料同步；取消不改变资料。
3. 空白名称、超长简介、不安全 URL 不应成功保存。
4. 头像留空或失效时显示占位，列表应同时包含自己的草稿与公开文章，排除他人。
5. 查看/编辑文章并返回，确认标题/状态更新且原分类标签仍在。
6. 退出后不能访问 MyPage；使 Token 失效后发请求应跳转登录。
7. 刷新 MyPage，仍能通过当前标签页 Token 重新加载资料。

构建：frontend 下运行 npm.cmd run build。
现有前端未配置测试框架，本次不新增测试框架。
后端 ProfileIntegrationTests 覆盖认证、DTO、允许字段修改、角色/身份越权、
分页、用户隔离、URL/长度校验和已删除账号。
