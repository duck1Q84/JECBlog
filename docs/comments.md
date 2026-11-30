# Comment / Reply Thread

> Admin第5段階で独立した管理非表示状態を追加。一般レスポンスのadminHidden、専用占位、新規返信制限については [admin-comments.md](admin-comments.md) を優先する。作者のis_hidden削除の意味は変更しない。

## API

| API | 权限 | 成功响应 |
| --- | --- | --- |
| GET /api/articles/{articleId}/comments | Guest 可读取公开文章 | 200，扁平评论数组 |
| POST /api/articles/{articleId}/comments | 必须登录 | 201，CommentResponse |
| DELETE /api/comments/{commentId} | 必须是评论作者 | 204 |

POST 顶层评论：
```json
{"content":"Nice article"}
```

POST 回复：
```json
{"content":"Thanks","parentCommentId":10}
```

content 去除前后空白后必须为 1–2000 字符；parentCommentId 可空，非空必须为正整数。
评论作者取 JWT subject；额外 userId/id/articleId/hidden 字段不会改变作者、所属文章或隐藏状态。
缺失或跨文章的父评论统一返回 404 COMMENT_NOT_FOUND。
文章不存在或当前用户不能查看时返回 404 ARTICLE_NOT_FOUND。
未登录写入返回 401，删除别人的评论返回 403（文章作者也无权单独删除别人的评论）。
请求参数校验失败返回 400。普通用户无管理权限，不提供修改正文或修改父评论的 API。

读取沿用现有文章规则：Guest 只可查看公开文章；
登录作者可查看自己草稿下的评论，其他用户不能读取该草稿评论。
评论作者即使在文章撤回为草稿后，也可以删除自己以前发表的评论。

列表按 createdAt ASC、id ASC，包含顶层评论和所有回复，空列表返回 []。
非隐藏评论响应：
```json
{
  "id": 11,
  "articleId": 1,
  "content": "Thanks",
  "parentCommentId": 10,
  "author": {"id": 2, "displayName": "Bob", "avatarUrl": null},
  "hidden": false,
  "createdAt": "2026-10-05T00:00:00",
  "updatedAt": "2026-10-05T00:00:00"
}
```

## 软删除与线程

DELETE 仅将 is_hidden 设置为 true，不物理删除评论。
DTO 返回 content="[deleted]"、author=null、hidden=true；保留 id、articleId、
parentCommentId、createdAt，updatedAt 反映首次删除时间。
原内容仅留在数据库，不通过 API 返回。重复删除自己的隐藏评论仍返回 204。
其回复继续存在，可继续回复隐藏父评论，也可回复已有回复。

父评论必须在创建新评论之前已经存在且属于同一文章。
评论 id 由数据库生成，父引用不可通过 API 修改，因此 API 不允许形成自引用或循环。
数据库另有直接自引用检查约束。

整个 Article 的删除沿用现有物理删除策略：
锁定文章、解除该文章内部评论的父引用、清理其评论和点赞，再删除文章，
全部在同一事务中执行。这个清理只用于整篇文章删除，不用于单条评论软删除。
既有学校练习表不受影响。
评论创建和软删除也会取得对应文章锁，以协调文章删除操作。

## 数据库

已由用户在 25jn0135 查询确认 jecblog_comments 不存在。
本次新增 dbo.jecblog_comments：

| 字段 | SQL Server 类型/约束 |
| --- | --- |
| id | bigint identity，主键 |
| article_id | bigint 非空，外键到 jecblog_articles |
| user_id | bigint 非空，外键到 jecblog_users |
| parent_comment_id | bigint 可空，自外键到 jecblog_comments.id |
| content | nvarchar(2000) 非空 |
| is_hidden | bit 非空，由应用初始化为 false |
| created_at / updated_at | datetime2，非空，UTC |

索引：article_id / created_at / id。
检查约束：parent_comment_id 不得等于自身 id。
不新增其他表，不给 users/articles 增加字段，不修改 Like 的表结构。
沿用现有 ddl-auto=update，后端重启后由 Hibernate 建表。
自动测试运行于隔离 H2；学校 SQL Server 实际建表需手动确认。

## REST Client 验证顺序

保留既有 DB_URL / DB_USERNAME / DB_PASSWORD / JWT_SECRET，
在 backend 执行 `.\mvnw.cmd spring-boot:run`。
在 SSMS 确认 dbo.jecblog_comments 创建成功。

打开 [comments.http](comments.http)，填入 Alice、Bob 两个不同的已注册测试账号。
不要提交真实凭据或 Token。
文件使用命名请求自动引用返回的 Token、文章 ID、评论 ID：

1. Login Alice、Login Bob。
2. Alice 创建测试文章并发表评论。
3. Bob 回复 Alice 评论。
4. Guest GET 列表，应按正序看到父评论与回复。
5. Bob 删除 Alice 评论，预期 403。
6. Alice 删除自己的父评论，预期 204。
7. 再 GET，确认父评论 hidden=true、content="[deleted]"、author=null，而 Bob 回复仍存在。
8. 无 Token POST，预期 401；不存在父评论，预期 404；空正文，预期 400。
9. 创建第二篇测试文章，引用第一篇的父评论应返回 404。
10. 文件末尾请求仅清理本次创建的两篇测试文章。

## 测试

backend 下运行 `.\mvnw.cmd test`，或 `.\mvnw.cmd package` 同时执行测试与打包。
CommentIntegrationTests 验证读取、发布、回复、多级线程、软删除占位、
权限隔离、作者伪造、校验、无效/跨文章父评论、草稿可见性、
已删除账号、自引用限制和整篇文章删除。
本次只修改后端与文档，不实现评论前端、Admin、Ranking、通知或评论点赞。
