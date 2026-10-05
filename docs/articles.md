# Article 基础 CRUD

文章数据存入学校数据库 25jn0135 的 dbo.jecblog_articles。已通过用户提供的查询结果确认该表不存在。
保留当前开发配置 ddl-auto=update；在已配置 DB_URL、DB_USERNAME、DB_PASSWORD、JWT_SECRET 的环境中启动后端，
Hibernate 会创建项目文章表及指向 dbo.jecblog_users 的外键。不新增或修改学校练习表的映射，不包含删表脚本。
本次工具进程未配置数据库凭据，自动化测试使用 H2，未对学校数据库实际执行 DDL。

## 数据与校验

| 字段 | 类型/说明 |
| --- | --- |
| id | BIGINT IDENTITY 主键 |
| title | NVARCHAR(200)，必填，首尾空白去除后不超过 200 字符 |
| content | NVARCHAR(MAX)，必填，Markdown 原文，最多 100000 字符 |
| status | VARCHAR(20)，必填，DRAFT 或 PUBLISHED |
| author_id | BIGINT 外键 → dbo.jecblog_users.id，只取 JWT sub 对应用户 |
| created_at | DATETIME2(6)，UTC 创建时间 |
| updated_at | DATETIME2(6)，UTC 更新时间 |

请求 DTO 只有 title、content、status。即使额外传入 userId、authorId 或 author，也不会影响作者。
更新不会改变作者或创建时间；真正变更内容时更新 updatedAt。Markdown 不转换为 HTML、不裁剪正文。
作者响应只包含 id 和 displayName，不暴露邮箱或密码哈希。
不包含 Category、Tag、Comment、Like、图片上传或管理员越权功能。

## 权限与状态码

| 操作 | Guest | 作者 | 其他用户 |
| --- | --- | --- | --- |
| GET /api/articles | 已发布文章 | 已发布文章 + 自己的草稿 | 已发布文章 + 自己的草稿 |
| GET /api/articles/{id}：PUBLISHED | 200 | 200 | 200 |
| GET /api/articles/{id}：DRAFT | 404 | 200 | 404 |
| POST /api/articles | 401 | 201 | 201，作者为当前用户 |
| PUT /api/articles/{id} | 401 | 200 | 403 |
| DELETE /api/articles/{id} | 401 | 204 | 403 |

不存在的文章返回 404；不合法字段、状态值或非数字 id 返回 400。
无效/过期 JWT 返回 401，即使访问匿名允许的 GET 也不会降级为游客。
草稿不可见时与不存在文章统一返回 ARTICLE_NOT_FOUND，避免透露草稿内容。
写操作的所有权检查位于 ArticleService；Controller 不访问 Repository。
当前列表不分页，按 createdAt 降序、id 降序排列；过滤在数据库查询中执行。
PUT 为完整更新，需要同时提交 title、content、status，可发布草稿，也可将已发布文章改回草稿。

## API 示例

以下 id 和时间仅为示例。写操作需带 Authorization: Bearer <accessToken>。

创建文章：

```http
POST /api/articles
Authorization: Bearer <accessToken>
Content-Type: application/json

{"title":"第一篇文章","content":"# Hello\n\nMarkdown 正文","status":"PUBLISHED"}
```

返回 201 Created，Location: /api/articles/1：

```json
{
  "id": 1,
  "title": "第一篇文章",
  "content": "# Hello\n\nMarkdown 正文",
  "status": "PUBLISHED",
  "author": {"id": 4, "displayName": "Alice"},
  "createdAt": "2026-10-05T02:00:00.123456",
  "updatedAt": "2026-10-05T02:00:00.123456"
}
```

列表：

```http
GET /api/articles
```

返回 200 OK：

```json
[
  {
    "id": 1,
    "title": "第一篇文章",
    "content": "# Hello\n\nMarkdown 正文",
    "status": "PUBLISHED",
    "author": {"id": 4, "displayName": "Alice"},
    "createdAt": "2026-10-05T02:00:00.123456",
    "updatedAt": "2026-10-05T02:00:00.123456"
  }
]
```

登录用户携带 Bearer Header 调用同一个列表接口即可同时看到自己的草稿。空列表返回 []。

详情：

```http
GET /api/articles/1
```

返回 200 OK，结构与上述创建成功响应相同。草稿仅作者携带自己的 Token 时可读取。

更新：

```http
PUT /api/articles/1
Authorization: Bearer <accessToken>
Content-Type: application/json

{"title":"更新后的标题","content":"## 新正文","status":"DRAFT"}
```

返回 200 OK：

```json
{
  "id": 1,
  "title": "更新后的标题",
  "content": "## 新正文",
  "status": "DRAFT",
  "author": {"id": 4, "displayName": "Alice"},
  "createdAt": "2026-10-05T02:00:00.123456",
  "updatedAt": "2026-10-05T02:10:00.123456"
}
```

删除：

```http
DELETE /api/articles/1
Authorization: Bearer <accessToken>
```

返回 204 No Content，无响应体；再次读取返回 404。删除文章不会删除作者。

错误响应示例：

```json
{"code":"FORBIDDEN","message":"Access denied","fieldErrors":{}}
```

```json
{"code":"ARTICLE_NOT_FOUND","message":"Article not found","fieldErrors":{}}
```

## REST Client 验证

1. 在已配置数据库与 JWT 环境变量的 PowerShell 中，从 backend/ 执行 .\mvnw.cmd spring-boot:run。
   UNC 目录无法执行批处理时，可从仓库根目录运行：
   `cmd.exe /d /c 'pushd "\\10.32.97.1\Students\25JN01\25JN0135\projects\JECBlog\backend" && mvnw.cmd spring-boot:run'`。
2. 用 VS Code REST Client 打开 [articles.http](articles.http)，将顶部 password 替换为专门的测试账号密码，
   不使用数据库密码，也不要提交真实凭据。aliceEmail / bobEmail 可改成两个已有测试账号。
3. 从上到下点击每个请求的 Send Request。已有账号注册返回 409 时直接继续登录。
4. aliceLogin、bobLogin 的响应会自动提供 Token，createDraft 的响应自动提供文章 id，无需复制或写死 Token。
   请求变量语法见 [REST Client 官方说明](https://github.com/Huachao/vscode-restclient#request-variables)。
5. 重点确认 Guest 不能写入、Bob 不能查看 Alice 草稿或编辑/删除 Alice 文章，Alice 发布后 Guest 才能读取。
6. 最后 Alice 删除本次创建的文章，确认 204；再次读取应为 404。
   测试只删除示例中新创建的项目文章，不操作学校练习表。Token 过期后重新运行登录请求。

## 自动化测试

从 backend/ 执行 .\mvnw.cmd test。
ArticleIntegrationTests 使用真实注册和登录获取两名用户的 JWT，测试访客访问、草稿隔离、作者绑定、
创建/编辑/发布/撤回/删除、跨用户越权、字段长度和状态校验、错误状态码、Markdown/Unicode 长正文及账号不存在的写入。
学校 SQL Server 的实际建表与接口联调仍需在本机配置环境变量后验证。

## Category + Tag 扩展

文章创建和完整 PUT 更新现在支持 categoryId / tagIds，响应新增 category / tags。旧请求仍可使用；省略关联字段表示无分类和空标签。详见 [分类标签说明](categories-tags.md)。
