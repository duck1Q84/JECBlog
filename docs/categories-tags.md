# Category + Tag

本文件说明公开的读取 API。管理员的新增/编辑（分类、标签）和标签删除见 [admin-classifications.md](admin-classifications.md)。
测试通过 Repository 创建数据；开发环境可手动运行本目录的 SQL 样例。

## 数据库变更

已根据学校数据库查询截图确认三个新表名无冲突。
保留 SQL Server 配置及环境变量，不创建数据库，不操作学校练习表。
启动后 Hibernate `ddl-auto=update` 将映射以下项目表：

| 表 | 字段与约束 |
| --- | --- |
| dbo.jecblog_categories | id bigint identity 主键；name nvarchar(100) 非空唯一；slug varchar(100) 非空唯一；description nvarchar(1000) 可空；created_at / updated_at 非空 |
| dbo.jecblog_tags | id bigint identity 主键；name nvarchar(100) 非空唯一；slug varchar(100) 非空唯一；created_at / updated_at 非空 |
| dbo.jecblog_article_tags | article_id / tag_id 非空外键；两列组合唯一，同一文章不能重复绑定同一标签 |

现有 dbo.jecblog_articles 新增可空 category_id 外键，指向分类。
保留历史文章及旧版请求兼容性：文章可不分类，最多属于一个分类。
删除文章只删除其标签关联，不删除分类或标签。

slug 使用小写 ASCII 字母、数字、单个连字符分隔，例如 spring-boot。
Java 构造器会去除首尾空格并转小写，实体校验拒绝空值、斜杠、空格等。
name 和 slug 分别具有数据库唯一约束；大小写比较遵循 SQL Server 数据库排序规则。
时间采用 UTC。

## API

| 请求 | 成功响应 |
| --- | --- |
| GET /api/categories | 200 分类 DTO 数组 |
| GET /api/categories/{id} | 200 单个分类 DTO |
| GET /api/tags | 200 标签 DTO 数组 |
| GET /api/tags/{id} | 200 单个标签 DTO |

读取允许 Guest，不返回关联文章或用户敏感字段。
不存在的 ID 返回 404（CATEGORY_NOT_FOUND / TAG_NOT_FOUND），非数字 ID 返回 400。
公开路径 /api/categories、/api/tags 不开放写操作（POST /api/tags 的用户标签创建除外）：Guest 写请求返回 401，登录用户写请求返回 403。管理操作使用 /api/admin/categories、/api/admin/tags。

POST /api/articles 与 PUT /api/articles/{id} 支持：

```json
{
  "title": "Spring Boot notes",
  "content": "# Markdown",
  "status": "PUBLISHED",
  "categoryId": 1,
  "tagIds": [1, 2]
}
```

请用实际读取到的 ID 替换示例。
categoryId 可空；tagIds 可省略或为 null，此时视为空数组。
PUT 为完整更新：省略或置空 categoryId 会清除分类，省略 tagIds 或传 [] 会清除标签。
tagIds 最多 50 项，元素必须是正整数且不可为 null；重复 ID 自动去重。
不存在的分类/标签返回 404，非法字段返回 400，失败事务不会部分更新文章。
作者从 JWT 获取；只有作者能修改文章及其关联。

文章响应在原字段之外新增：

```json
{
  "category": {
    "id": 1,
    "name": "Backend",
    "slug": "backend",
    "description": "Backend development",
    "createdAt": "2026-10-05T00:00:00",
    "updatedAt": "2026-10-05T00:00:00"
  },
  "tags": [
    {
      "id": 1,
      "name": "Java",
      "slug": "java",
      "createdAt": "2026-10-05T00:00:00",
      "updatedAt": "2026-10-05T00:00:00"
    }
  ]
}
```

未分类时 category 为 null；无标签时 tags 为 []，标签按 id 排序。

## REST Client 手动验证

1. 按 README 设置 DB_URL / DB_USERNAME / DB_PASSWORD / JWT_SECRET，在 backend 执行：
   `.\mvnw.cmd spring-boot:run`。
2. 在 SSMS 的 25jn0135 中确认上述项目表已建立。
3. 可选：执行 [示例数据脚本](sql/002_seed_categories_tags.sql)。
   脚本只向项目分类、标签表插入缺失的示例数据，不覆盖或删除已有记录。
4. 用 VS Code REST Client 打开 [请求文件](categories-tags.http)。
   先发送四个 GET，根据真实响应填写 categoryId/tagOneId/tagTwoId。
5. 填入已注册的测试账号，发送 login，再逐项发送文章创建、读取、替换标签、非法 ID、
   清空关联和删除请求。访问令牌由 login 响应自动引用；不要提交真实凭据或令牌。
6. 重复 tagId 创建请求应只返回两个标签；非法关联返回 404 且原文章不变；
   普通用户 POST 分类/标签返回 403。
7. 用另一用户的令牌修改该文章应返回 403；不带令牌创建文章返回 401。
   原有草稿可见性规则保持不变。

## 自动测试

在 backend 执行 `.\mvnw.cmd test`。
ClassificationIntegrationTests 使用隔离的 H2 数据库覆盖持久化/读取、唯一约束、URL slug 校验、
文章分类和多个标签、重复绑定约束、替换和清空、删除关联、非法 ID 及事务回滚、公开读取和写入权限。
现有 ArticleIntegrationTests 继续验证旧请求格式与文章权限。
H2 测试不代表已在学校 SQL Server 执行建表；学校数据库需按上述步骤验证。
