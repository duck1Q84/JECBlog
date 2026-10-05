# 文章搜索

GET /api/articles/search?q=spring&page=0&size=10

搜索 title 和 Markdown content 中的普通文本。关键词前后空白会去除。
不手工转换大小写，实际比较行为遵循学校 SQL Server 当前 collation。
使用 Spring Data JPA 的参数化 JPQL LIKE 与显式转义，不使用 native SQL，不新增表或字段。
百分号、下划线和方括号按普通字符匹配，不是 LIKE 通配符。

- q 必填，去除首尾空白后须为 1–200 字符。
- page 默认为 0，从 0 开始；size 默认为 10，范围为 1–100。
- 无效参数返回 400；分页偏移量不能大于 Integer.MAX_VALUE。
- Guest 仅能看到 PUBLISHED；登录用户还可看到自己的 DRAFT。
- totalElements / totalPages 只统计当前用户可见且命中的文章。
- 按 createdAt DESC、id DESC 排序；不接受自定义排序。
- 没有结果或页码超出结果范围，返回 200 和空 content；无结果时总数为 0。
- 非法或过期 Bearer Token 返回 401，即使该接口允许匿名读取。

响应采用专用分页 DTO，content 中沿用 ArticleResponse，包含分类/标签 DTO，
不会直接暴露实体或用户密码字段。例如：

```json
{
  "content": [],
  "page": 0,
  "size": 10,
  "totalElements": 0,
  "totalPages": 0
}
```

数据库负责分页。分页查询只抓取 author/category 单值关联，不在分页查询中抓取 tags 集合，
避免集合关联导致内存分页。标签在服务只读事务中加载并转换为 DTO。

## REST Client 手动验证

1. 保留既有 DB_URL / DB_USERNAME / DB_PASSWORD / JWT_SECRET，
   在 backend 目录执行 `.\mvnw.cmd spring-boot:run`。
2. 打开 [search.http](search.http)，填写已注册的测试账号并执行 login。
   不要提交真实账号密码或令牌。
3. 执行两条创建请求，准备标题命中的公开文章和正文命中的本人草稿。
4. 不携带 token 搜索应仅返回公开文章；使用作者 token 应返回两篇。
5. 使用另一个已注册账号登录后复制其 token 发起相同搜索，应看不到第一位作者的草稿。
6. 验证 size=1 的两页无重复且按创建时间倒序；空关键词返回 400，无匹配返回空 content。
7. 文件末尾删除请求仅清理此次示例创建的两篇文章。重复执行创建会产生更多样例，
   应根据实际数据判断总数。

自动测试：在 backend 执行 `.\mvnw.cmd test`。
ArticleSearchIntegrationTests 覆盖标题、正文、草稿权限、空结果、空关键词、分页、
非法参数、无效 token、Unicode 和特殊字符。自动测试使用 H2；
学校 SQL Server 的实际 collation 行为需本机按上述请求确认。
