# Like（いいね）

## API

| API | 身份 | 成功响应 |
| --- | --- | --- |
| POST /api/articles/{articleId}/likes | 必须登录 | 204，无响应体 |
| DELETE /api/articles/{articleId}/likes | 必须登录 | 204，无响应体 |
| GET /api/articles/{articleId}/likes/count | 可匿名 | 200，{"count": 2} |

POST / DELETE 都不需要请求体。用户身份只来自 JWT subject；
请求中的 userId、id 或其他身份字段不决定操作对象。
重复点赞、重复取消均保持幂等，返回 204。重复点赞不刷新 created_at。
取消点赞只删除当前用户与该文章的关联。

不存在的文章返回 404 ARTICLE_NOT_FOUND；非法路径 ID 返回 400。
未登录或无效 Token 写入返回 401；已删除账号的旧 Token 也不能写入。
沿用文章可见性：公开文章可被所有人读取计数、登录用户点赞；
本人可访问自己的草稿计数及点赞，其他用户与 Guest 对草稿返回 404。
因此公开文章转为草稿后，已有点赞保留，但草稿计数不会向其他用户公开。
重新发布后恢复公开计数。

## 数据库

新增 dbo.jecblog_likes，创建前已由用户查询确认同名表不存在。

| 字段 | 类型 | 约束 |
| --- | --- | --- |
| user_id | bigint | 非空，外键到 dbo.jecblog_users(id) |
| article_id | bigint | 非空，外键到 dbo.jecblog_articles(id) |
| created_at | datetime2（Hibernate 映射） | 非空，UTC 创建时间 |

(user_id, article_id) 为复合主键，数据库保证每人每篇最多一条记录。
额外建立 article_id 索引以支持计数及文章删除时的关联清理。
使用显式 JPA 映射、参数化 JPQL，无 MySQL 专用语法。
没有单独 id 或更新日期，不新增 users/articles 字段。

同一文章的 POST、DELETE 点赞和文章删除，均在事务中先取得文章的悲观写锁。
这样即使点赞行尚不存在，并发重复请求也会按顺序检查与写入。
数据库复合主键同时提供最终唯一性约束。
删除文章时先删除该文章的点赞，再删除文章，整个操作在同一事务中；
不会级联删除用户或其他文章。

沿用开发配置 ddl-auto=update；重启后端后由 Hibernate 创建项目表。
本次自动测试使用 H2，不会访问学校 SQL Server；学校实际建表需手动确认。

## 手动验证顺序

1. 在 backend 保留既有数据库和 JWT 环境变量，运行：
   `.\mvnw.cmd spring-boot:run`。
2. 在 SSMS 的 25jn0135 中确认 dbo.jecblog_likes 创建成功。
3. 用 VS Code REST Client 打开 [likes.http](likes.http)，填写 Alice 和 Bob 两个不同的已注册测试账号。
   不要将真实凭据或 Token 提交到仓库。
4. 依次登录 Alice、Bob，并执行示例文章创建请求。
5. Alice 点赞、重复点赞，均应为 204，数据库仍只有她的一条记录。
6. Bob 点赞后，匿名 GET count 应为 2。
7. Alice 取消后 count 为 1；重复取消后仍为 1。
8. 无 Token POST/DELETE 应为 401；不存在文章的 GET count 为 404。
9. 最后删除本次创建的示例文章，剩余 Bob 点赞应随之清理。
   若反复创建示例文章，请只清理自己本次生成的文章。

这些接口可独立使用，本次未改 ArticleResponse 或前端。
不实现 Comment、Admin、Ranking。

## 自动验证

在 backend 执行 `.\mvnw.cmd test`，或 `.\mvnw.cmd package` 同时执行测试与打包。
LikeIntegrationTests 覆盖登录点赞、重复操作、两用户计数、Guest 权限、
不存在文章、伪造 userId、草稿隔离、复合主键、并发重复请求、
带点赞的文章删除以及已删除账号。
