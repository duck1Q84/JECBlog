# 新毕业制作数据库初始化：SOTSU / 25jn01_G08

本次仅准备脚本，未连接 SQL Server、未执行 DDL、未修改业务代码或 application.yml。
学校已由用户确认分配空数据库，schema 为 dbo。
旧 AGENTS.md / README.md / PROJECT_STATUS.md 的 Web / 25jn0135 是此前环境记录；
本次以用户明确指定的 **10.32.97.1\SOTSU / 25jn01_G08** 为准。
本说明不表示应用环境已经切换完成。

## 文件

- [003_initialize_jecblog_sqlserver.sql](sql/003_initialize_jecblog_sqlserver.sql)：首次建表，一次性创建七张表。
- [004_verify_jecblog_schema.sql](sql/004_verify_jecblog_schema.sql)：只读系统目录查询，不自动修复数据库。
- 不执行旧的 001/002 脚本：它们针对旧数据库，且 001 仅包含早期用户表。
- 本初始化脚本不迁移旧数据、不插入账号或示例分类、不创建数据库或登录账号、不分配权限。

## 与实际代码的对应

| Entity / 映射 | 表 | 主要约束 |
| --- | --- | --- |
| User / UserRepository | dbo.jecblog_users | BIGINT IDENTITY PK，email唯一，role只允许USER |
| Category / CategoryRepository | dbo.jecblog_categories | BIGINT IDENTITY PK，name/slug分别唯一 |
| Tag / TagRepository | dbo.jecblog_tags | BIGINT IDENTITY PK，name/slug分别唯一 |
| Article / ArticleRepository | dbo.jecblog_articles | BIGINT IDENTITY PK，author_id非空，category_id可空，status为DRAFT/PUBLISHED |
| Article.tags / @JoinTable | dbo.jecblog_article_tags | article_id/tag_id复合PK，并保留显式命名的组合UNIQUE |
| Like + LikeId / LikeRepository | dbo.jecblog_likes | user_id/article_id复合PK，不添加IDENTITY或额外id |
| Comment / CommentRepository | dbo.jecblog_comments | BIGINT IDENTITY PK，parent_comment_id可空、自外键与禁止直接自引用CHECK |

共 41 列、7 个主键、6 个显式 UNIQUE、9 个外键、3 个 CHECK、2 个显式普通索引。
主键及 UNIQUE 自带索引，不再为同一约束额外创建索引。
article_tags 的复合PK已保证唯一；额外保留 uk_jecblog_article_tags 是为了对应 Entity 明确声明的约束，存在同列索引冗余，不是新的业务规则。

类型已逐项按 Entity 核对：
- @Nationalized 字符串使用 NVARCHAR；文章 @Lob @Nationalized 使用 NVARCHAR(MAX)。
- password_hash 为 VARCHAR(60)，slug 为 VARCHAR(100)，role/status 为 VARCHAR(20)；这些字段没有 @Nationalized。
- bio NVARCHAR(1000)、avatar_url NVARCHAR(500)、category description NVARCHAR(1000) 可空。
- 评论 content NVARCHAR(2000) 非空，is_hidden BIT 非空。
- LocalDateTime 使用 DATETIME2(6)，由应用写入 UTC。不是 SQL Server TIMESTAMP/ROWVERSION。
- 本地 Hibernate 6.6.53.Final 的 SQLServerDialect / Dialect 字节码确认了大文本映射及默认时间精度6。
- 所有标识符以方括号限定，schema 固定 dbo。
- 所有外键均 NO ACTION，不设置级联删除，避免 SQL Server 多重级联路径及自引用级联问题。
- 文章删除由现有 ArticleService 清理评论父引用、评论、Like 和标签关联；单条评论删除仍为软删除。
- Role.java 当前只有 USER，没有添加 ADMIN，也没有修改权限逻辑。
- 所有 Repository 为当前七表提供查询，没有额外 Repository 所需表、序列、视图、触发器或存储过程。
- 仅创建 Entity 已声明的普通索引：Like.article_id、Comment(article_id,created_at,id)。暂不增加推测性的查询优化索引。
- 不指定 COLLATE，保留数据库当前 collation，邮箱唯一性/搜索比较行为遵循该配置。
- 不增加数据库 DEFAULT：role、is_hidden、created_at、updated_at 由 Java 初始化/生命周期回调赋值。手工插入时需自己提供必填值。
- slug格式、评论长度、父评论属于同一文章等仍由现有 Validation/Service 校验；数据库自外键和直接自引用CHECK不等于完整线程业务校验。

## 003 的保护措施

1. 必须连接命名实例 SOTSU 并在 SSMS 中选中 25jn01_G08；不自动 USE 或 CREATE DATABASE。
   脚本检查实例名和数据库名；主机IP需操作人员核对。
2. 拒绝在已有未提交事务的会话执行。
3. 在创建前检查目标表及约束同名对象（不仅是表）。
4. 一张目标表或同名约束已存在即停止，不跳过、不覆盖、不删除。
5. 全部 DDL 在同一 TRY/CATCH 事务中运行，失败则回滚本次事务。
6. 文件没有 GO；必须整份执行，不能选中某段 CREATE 单独执行而绕过检查。
7. 成功后再次运行会拒绝，符合首次初始化用途。失败后应检查报错和现状，不手动删表重试。
8. 需有 CREATE TABLE / dbo schema 权限和足够的元数据可见性；权限错误应向学校确认，不修改脚本绕过。

## SSMS 手动执行顺序（审核通过后）

1. 保持后端停止，避免默认 ddl-auto=update 提前建表。
2. 在 SSMS 使用 SQL Server Authentication：
   - Server：10.32.97.1\SOTSU
   - Database：25jn01_G08
   - Username：25jn01_G08
   - Password：在 SSMS 输入，不写入脚本或仓库。
3. 新建查询窗口，将数据库下拉框设为 25jn01_G08。先只读确认：

```sql
SELECT SERVERPROPERTY('ServerName') AS server_name,
       SERVERPROPERTY('InstanceName') AS instance_name,
       DB_NAME() AS database_name;
SELECT SCHEMA_NAME(schema_id) AS schema_name, name AS table_name
FROM sys.tables WHERE is_ms_shipped = 0
ORDER BY schema_name, table_name;
```

4. 打开 003，审核后整份执行。成功应显示 seven tables created 消息。
5. 打开 004，整份执行：
   - 7张表都为 OK；
   - 全部41列、主键/唯一/索引、外键检查为 OK；
   - 三个CHECK显示 OK_REVIEW_DEFINITION，并人工核对 definition：
     role只含USER、status只含DRAFT/PUBLISHED、parent允许NULL但不得等于id；
   - 默认约束查询应无结果。
6. 如果出现 MISSING/MISMATCH/UNEXPECTED_COLUMN 或错误，先停止并保留错误信息。不要用 update/create/create-drop 自动修复。
7. 004按预期名称检查键/索引/外键，不等于完整数据库审计；CHECK表达式需人工核对。Hibernate validate 也不会全面验证索引、唯一约束和CHECK，因此两者都需要。

## 建表后以 validate 启动（手动，非本次执行）

application.yml 目前仍是 update，本次没有修改。
下一次启动前使用环境变量覆盖，并明确传启动参数：

```powershell
cd backend
$env:DB_URL = 'jdbc:sqlserver://10.32.97.1;instanceName=SOTSU;databaseName=25jn01_G08;encrypt=true;trustServerCertificate=true'
$dbCredential = Get-Credential -UserName '25jn01_G08' -Message 'New graduation project database'
$env:DB_USERNAME = $dbCredential.UserName
$env:DB_PASSWORD = $dbCredential.GetNetworkCredential().Password
$env:SPRING_JPA_HIBERNATE_DDL_AUTO = 'validate'
# 保留已有有效 JWT_SECRET；没有则按原认证文档设置，不能在源码中写死。
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.arguments=--spring.jpa.hibernate.ddl-auto=validate'
```

命名实例不假定1433端口；连接失败时核对学校的实例发现设置或确认实际端口。
示例沿用现有开发环境的 trustServerCertificate=true；不修改服务器证书设置。

确认日志没有 Schema-validation 错误并出现 Started JecBlogApplication。
validate 只检查映射，不会建表；失败时记录具体缺失表/列或类型，不临时切回 update。
环境变量只影响当前进程及子进程，新的 PowerShell 窗口仍需明确设置。
不要在新库建表前运行后端或旧 README 中的默认 update 命令。

## 本次检查结果与限制

- 现有后端测试：103件成功，0失败、0错误、0跳过，BUILD SUCCESS。
- 测试使用 H2；它验证现有功能回归，不代表 003 已在 SQL Server 成功执行。
- SQL 按实体与本地方言静态审查；未执行 SQL Server DDL、未做实际 validate 启动。
- 当前环境未找到 Microsoft.SqlServer.TransactSql.ScriptDom 离线解析器；未安装新工具。
- 不修改业务代码、配置、数据库、旧脚本；不执行 commit/push。
- 审核后由用户在 SSMS 执行并提供验证结果，再决定是否正式更新项目数据库配置文档。
