-- Read-only metadata verification for 003. Execute the WHOLE file.
-- No DDL, DML, data changes, DBCC, or automatic repair.
-- Requires metadata visibility for all seven project tables.
-- Review each result set; every automated check must be OK.
-- Final CHECK definitions must also be reviewed: Hibernate validate is not exhaustive.
SET NOCOUNT ON;
IF COALESCE(CONVERT(NVARCHAR(128), SERVERPROPERTY('InstanceName')), N'') <> N'SOTSU'
    THROW 50401, 'Wrong instance. Connect to 10.32.97.1\SOTSU.', 1;
IF DB_NAME() <> N'25jn01_G08'
    THROW 50402, 'Wrong database. Select 25jn01_G08.', 1;

SELECT SERVERPROPERTY('ServerName') AS server_name, DB_NAME() AS database_name,
       DATABASEPROPERTYEX(DB_NAME(),'Collation') AS database_collation;

-- 1. Seven expected tables.
WITH expected(table_name) AS (
    SELECT v.table_name FROM (VALUES
        (N'jecblog_users'),
        (N'jecblog_categories'),
        (N'jecblog_tags'),
        (N'jecblog_articles'),
        (N'jecblog_article_tags'),
        (N'jecblog_likes'),
        (N'jecblog_comments')
    ) v(table_name)
)
SELECT e.table_name, CASE WHEN t.object_id IS NULL THEN 'MISSING' ELSE 'OK' END AS verification
FROM expected e LEFT JOIN sys.tables t
ON t.schema_id = SCHEMA_ID(N'dbo') AND t.name = e.table_name
ORDER BY e.table_name;

-- 2. Column types, byte lengths (NVARCHAR: characters * 2), scale, nullability and IDENTITY.
WITH expected(table_name,column_name,type_name,max_length,scale,is_nullable,is_identity) AS (
    SELECT * FROM (VALUES
        (N'jecblog_users',N'id',N'bigint',8,0,0,1),
        (N'jecblog_users',N'email',N'nvarchar',508,0,0,0),
        (N'jecblog_users',N'password_hash',N'varchar',60,0,0,0),
        (N'jecblog_users',N'display_name',N'nvarchar',200,0,0,0),
        (N'jecblog_users',N'bio',N'nvarchar',2000,0,1,0),
        (N'jecblog_users',N'avatar_url',N'nvarchar',1000,0,1,0),
        (N'jecblog_users',N'role',N'varchar',20,0,0,0),
        (N'jecblog_users',N'created_at',N'datetime2',8,6,0,0),
        (N'jecblog_users',N'updated_at',N'datetime2',8,6,0,0),
        (N'jecblog_categories',N'id',N'bigint',8,0,0,1),
        (N'jecblog_categories',N'name',N'nvarchar',200,0,0,0),
        (N'jecblog_categories',N'slug',N'varchar',100,0,0,0),
        (N'jecblog_categories',N'description',N'nvarchar',2000,0,1,0),
        (N'jecblog_categories',N'created_at',N'datetime2',8,6,0,0),
        (N'jecblog_categories',N'updated_at',N'datetime2',8,6,0,0),
        (N'jecblog_tags',N'id',N'bigint',8,0,0,1),
        (N'jecblog_tags',N'name',N'nvarchar',200,0,0,0),
        (N'jecblog_tags',N'slug',N'varchar',100,0,0,0),
        (N'jecblog_tags',N'created_at',N'datetime2',8,6,0,0),
        (N'jecblog_tags',N'updated_at',N'datetime2',8,6,0,0),
        (N'jecblog_articles',N'id',N'bigint',8,0,0,1),
        (N'jecblog_articles',N'title',N'nvarchar',400,0,0,0),
        (N'jecblog_articles',N'content',N'nvarchar',-1,0,0,0),
        (N'jecblog_articles',N'status',N'varchar',20,0,0,0),
        (N'jecblog_articles',N'author_id',N'bigint',8,0,0,0),
        (N'jecblog_articles',N'category_id',N'bigint',8,0,1,0),
        (N'jecblog_articles',N'created_at',N'datetime2',8,6,0,0),
        (N'jecblog_articles',N'updated_at',N'datetime2',8,6,0,0),
        (N'jecblog_article_tags',N'article_id',N'bigint',8,0,0,0),
        (N'jecblog_article_tags',N'tag_id',N'bigint',8,0,0,0),
        (N'jecblog_likes',N'user_id',N'bigint',8,0,0,0),
        (N'jecblog_likes',N'article_id',N'bigint',8,0,0,0),
        (N'jecblog_likes',N'created_at',N'datetime2',8,6,0,0),
        (N'jecblog_comments',N'id',N'bigint',8,0,0,1),
        (N'jecblog_comments',N'article_id',N'bigint',8,0,0,0),
        (N'jecblog_comments',N'user_id',N'bigint',8,0,0,0),
        (N'jecblog_comments',N'parent_comment_id',N'bigint',8,0,1,0),
        (N'jecblog_comments',N'content',N'nvarchar',4000,0,0,0),
        (N'jecblog_comments',N'is_hidden',N'bit',1,0,0,0),
        (N'jecblog_comments',N'created_at',N'datetime2',8,6,0,0),
        (N'jecblog_comments',N'updated_at',N'datetime2',8,6,0,0)
    ) v(t,c,ty,l,s,n,i)
), actual AS (
    SELECT t.name AS table_name,c.name AS column_name,ty.name AS type_name,
           c.max_length,c.scale,c.is_nullable,c.is_identity,
           ic.seed_value,ic.increment_value
    FROM sys.tables t JOIN sys.columns c ON c.object_id=t.object_id
    JOIN sys.types ty ON ty.user_type_id=c.user_type_id
    LEFT JOIN sys.identity_columns ic ON ic.object_id=c.object_id AND ic.column_id=c.column_id
    WHERE t.schema_id=SCHEMA_ID(N'dbo') AND t.name IN (N'jecblog_users', N'jecblog_categories', N'jecblog_tags', N'jecblog_articles', N'jecblog_article_tags', N'jecblog_likes', N'jecblog_comments')
)
SELECT COALESCE(e.table_name,a.table_name) AS table_name,
       COALESCE(e.column_name,a.column_name) AS column_name,
       e.type_name AS expected_type,a.type_name AS actual_type,
       e.max_length AS expected_bytes,a.max_length AS actual_bytes,
       e.scale AS expected_scale,a.scale AS actual_scale,
       e.is_nullable AS expected_nullable,a.is_nullable AS actual_nullable,
       e.is_identity AS expected_identity,a.is_identity AS actual_identity,
       a.seed_value,a.increment_value,
       CASE WHEN e.column_name IS NULL THEN 'UNEXPECTED_COLUMN'
            WHEN a.column_name IS NULL THEN 'MISSING'
            WHEN e.type_name<>a.type_name OR e.max_length<>a.max_length OR e.scale<>a.scale
              OR e.is_nullable<>a.is_nullable OR e.is_identity<>a.is_identity
              OR (e.is_identity=1 AND
                  (CONVERT(BIGINT,a.seed_value)<>1 OR CONVERT(BIGINT,a.increment_value)<>1))
            THEN 'MISMATCH' ELSE 'OK' END AS verification
FROM expected e FULL OUTER JOIN actual a
ON a.table_name=e.table_name AND a.column_name=e.column_name
ORDER BY table_name,column_name;

-- 3. PK / UNIQUE and explicit indexes, including key column order.
WITH expected(table_name,index_name,key_columns,is_unique,is_primary_key) AS (
    SELECT * FROM (VALUES
        (N'jecblog_users',N'pk_jecblog_users',N'id',1,1),
        (N'jecblog_users',N'uk_jecblog_users_email',N'email',1,0),
        (N'jecblog_categories',N'pk_jecblog_categories',N'id',1,1),
        (N'jecblog_categories',N'uk_jecblog_categories_name',N'name',1,0),
        (N'jecblog_categories',N'uk_jecblog_categories_slug',N'slug',1,0),
        (N'jecblog_tags',N'pk_jecblog_tags',N'id',1,1),
        (N'jecblog_tags',N'uk_jecblog_tags_name',N'name',1,0),
        (N'jecblog_tags',N'uk_jecblog_tags_slug',N'slug',1,0),
        (N'jecblog_articles',N'pk_jecblog_articles',N'id',1,1),
        (N'jecblog_article_tags',N'pk_jecblog_article_tags',N'article_id,tag_id',1,1),
        (N'jecblog_article_tags',N'uk_jecblog_article_tags',N'article_id,tag_id',1,0),
        (N'jecblog_likes',N'pk_jecblog_likes',N'user_id,article_id',1,1),
        (N'jecblog_comments',N'pk_jecblog_comments',N'id',1,1),
        (N'jecblog_likes',N'ix_jecblog_likes_article',N'article_id',0,0),
        (N'jecblog_comments',N'ix_jecblog_comments_article_created',N'article_id,created_at,id',0,0)
    ) v(t,n,c,u,p)
), actual AS (
    SELECT t.name AS table_name,i.name AS index_name,i.is_unique,i.is_primary_key,
           i.is_disabled,i.has_filter,
           STUFF((SELECT ','+c.name
                  FROM sys.index_columns ic JOIN sys.columns c
                    ON c.object_id=ic.object_id AND c.column_id=ic.column_id
                  WHERE ic.object_id=i.object_id AND ic.index_id=i.index_id AND ic.key_ordinal>0
                  ORDER BY ic.key_ordinal
                  FOR XML PATH(''),TYPE).value('.','nvarchar(max)'),1,1,'') AS key_columns
    FROM sys.tables t JOIN sys.indexes i ON i.object_id=t.object_id
    WHERE t.schema_id=SCHEMA_ID(N'dbo') AND t.name IN (N'jecblog_users', N'jecblog_categories', N'jecblog_tags', N'jecblog_articles', N'jecblog_article_tags', N'jecblog_likes', N'jecblog_comments') AND i.index_id>0
)
SELECT e.table_name,e.index_name,e.key_columns AS expected_columns,a.key_columns AS actual_columns,
       CASE WHEN a.index_name IS NULL THEN 'MISSING'
            WHEN a.key_columns<>e.key_columns OR a.is_unique<>e.is_unique
              OR a.is_primary_key<>e.is_primary_key OR a.is_disabled=1 OR a.has_filter=1
            THEN 'MISMATCH' ELSE 'OK' END AS verification
FROM expected e LEFT JOIN actual a ON a.table_name=e.table_name AND a.index_name=e.index_name
ORDER BY e.table_name,e.index_name;

-- 4. Foreign key endpoints, enabled/trusted state and NO ACTION.
WITH expected(table_name,fk_name,column_name,reference_table,reference_column) AS (
    SELECT * FROM (VALUES
        (N'jecblog_articles',N'fk_jecblog_articles_author',N'author_id',N'jecblog_users',N'id'),
        (N'jecblog_articles',N'fk_jecblog_articles_category',N'category_id',N'jecblog_categories',N'id'),
        (N'jecblog_article_tags',N'fk_jecblog_article_tags_article',N'article_id',N'jecblog_articles',N'id'),
        (N'jecblog_article_tags',N'fk_jecblog_article_tags_tag',N'tag_id',N'jecblog_tags',N'id'),
        (N'jecblog_likes',N'fk_jecblog_likes_user',N'user_id',N'jecblog_users',N'id'),
        (N'jecblog_likes',N'fk_jecblog_likes_article',N'article_id',N'jecblog_articles',N'id'),
        (N'jecblog_comments',N'fk_jecblog_comments_article',N'article_id',N'jecblog_articles',N'id'),
        (N'jecblog_comments',N'fk_jecblog_comments_user',N'user_id',N'jecblog_users',N'id'),
        (N'jecblog_comments',N'fk_jecblog_comments_parent',N'parent_comment_id',N'jecblog_comments',N'id')
    ) v(t,n,c,rt,rc)
), actual AS (
    SELECT t.name AS table_name,fk.name AS fk_name,c.name AS column_name,
           rt.name AS reference_table,rc.name AS reference_column,
           SCHEMA_NAME(rt.schema_id) AS reference_schema,
           fk.is_disabled,fk.is_not_trusted,fk.delete_referential_action,fk.update_referential_action
    FROM sys.foreign_keys fk JOIN sys.foreign_key_columns fkc ON fkc.constraint_object_id=fk.object_id
    JOIN sys.tables t ON t.object_id=fk.parent_object_id
    JOIN sys.columns c ON c.object_id=t.object_id AND c.column_id=fkc.parent_column_id
    JOIN sys.tables rt ON rt.object_id=fk.referenced_object_id
    JOIN sys.columns rc ON rc.object_id=rt.object_id AND rc.column_id=fkc.referenced_column_id
    WHERE t.schema_id=SCHEMA_ID(N'dbo') AND t.name IN (N'jecblog_users', N'jecblog_categories', N'jecblog_tags', N'jecblog_articles', N'jecblog_article_tags', N'jecblog_likes', N'jecblog_comments')
)
SELECT e.*,a.column_name AS actual_column,a.reference_table AS actual_reference_table,
       a.reference_column AS actual_reference_column,
       CASE WHEN a.fk_name IS NULL THEN 'MISSING'
            WHEN e.column_name<>a.column_name OR e.reference_table<>a.reference_table
              OR e.reference_column<>a.reference_column OR a.reference_schema<>N'dbo'
              OR a.is_disabled=1 OR a.is_not_trusted=1
              OR a.delete_referential_action<>0 OR a.update_referential_action<>0
            THEN 'MISMATCH' ELSE 'OK' END AS verification
FROM expected e LEFT JOIN actual a ON a.table_name=e.table_name AND a.fk_name=e.fk_name
ORDER BY e.table_name,e.fk_name;

-- 5. Check names and state automatically; inspect definition manually:
-- role only USER; status only DRAFT/PUBLISHED; parent NULL or not self.
WITH expected(table_name,check_name) AS (
    SELECT * FROM (VALUES
        (N'jecblog_users',N'ck_jecblog_users_role'),
        (N'jecblog_articles',N'ck_jecblog_articles_status'),
        (N'jecblog_comments',N'ck_jecblog_comments_not_self')
    ) v(t,n)
)
SELECT e.table_name,e.check_name,c.definition,
       CASE WHEN c.object_id IS NULL THEN 'MISSING'
            WHEN c.is_disabled=1 OR c.is_not_trusted=1 THEN 'DISABLED_OR_UNTRUSTED'
            ELSE 'OK_REVIEW_DEFINITION' END AS verification
FROM expected e
LEFT JOIN sys.tables t ON t.schema_id=SCHEMA_ID(N'dbo') AND t.name=e.table_name
LEFT JOIN sys.check_constraints c ON c.parent_object_id=t.object_id AND c.name=e.check_name;

-- 6. Defaults are intentionally absent (values are supplied by JPA).
SELECT t.name AS table_name,c.name AS column_name,dc.name AS default_name,dc.definition
FROM sys.default_constraints dc
JOIN sys.tables t ON t.object_id=dc.parent_object_id
JOIN sys.columns c ON c.object_id=t.object_id AND c.column_id=dc.parent_column_id
WHERE t.schema_id=SCHEMA_ID(N'dbo') AND t.name IN (N'jecblog_users', N'jecblog_categories', N'jecblog_tags', N'jecblog_articles', N'jecblog_article_tags', N'jecblog_likes', N'jecblog_comments');
