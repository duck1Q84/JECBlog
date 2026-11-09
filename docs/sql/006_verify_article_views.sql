-- READ ONLY. Execute in SSMS against 10.32.97.1\SOTSU / 25jn01_G08.
-- Never rerun 005 merely to verify existing objects.
SET NOCOUNT ON;
IF DB_NAME() <> N'25jn01_G08'
    THROW 50601, 'Select database 25jn01_G08.', 1;
IF COALESCE(CONVERT(nvarchar(128), SERVERPROPERTY('InstanceName')), N'') <> N'SOTSU'
    THROW 50602, 'Expected instance SOTSU.', 1;

SELECT SERVERPROPERTY('ServerName') AS server_name, DB_NAME() AS database_name;
SELECT name AS expected_table,
       CASE WHEN OBJECT_ID(N'dbo.' + name, N'U') IS NOT NULL THEN 'OK' ELSE 'MISSING' END AS result
FROM (VALUES (N'jecblog_articles'), (N'jecblog_article_views')) t(name);

-- Both Entity column mappings. Length is bytes, datetime2 precision is scale.
WITH expected(table_name, column_name, type_name, max_length, scale, nullable, identity_column) AS (
    SELECT * FROM (VALUES
      (N'jecblog_articles',N'id',N'bigint',8,0,0,1),
      (N'jecblog_articles',N'title',N'nvarchar',400,0,0,0),
      (N'jecblog_articles',N'content',N'nvarchar',-1,0,0,0),
      (N'jecblog_articles',N'status',N'varchar',20,0,0,0),
      (N'jecblog_articles',N'author_id',N'bigint',8,0,0,0),
      (N'jecblog_articles',N'category_id',N'bigint',8,0,1,0),
      (N'jecblog_articles',N'created_at',N'datetime2',8,6,0,0),
      (N'jecblog_articles',N'updated_at',N'datetime2',8,6,0,0),
      (N'jecblog_article_views',N'id',N'bigint',8,0,0,1),
      (N'jecblog_article_views',N'article_id',N'bigint',8,0,0,0),
      (N'jecblog_article_views',N'created_at',N'datetime2',8,6,0,0)
    ) v(t,c,y,l,s,n,i)
)
SELECT e.table_name, e.column_name,
       TYPE_NAME(c.user_type_id) AS actual_type, c.max_length, c.scale, c.is_nullable, c.is_identity,
       CASE WHEN c.column_id IS NULL THEN 'MISSING'
            WHEN TYPE_NAME(c.user_type_id) = e.type_name AND c.max_length = e.max_length
             AND c.scale = e.scale AND c.is_nullable = e.nullable AND c.is_identity = e.identity_column
            THEN 'OK' ELSE 'MISMATCH' END AS result
FROM expected e
LEFT JOIN sys.columns c ON c.object_id = OBJECT_ID(N'dbo.' + e.table_name) AND c.name = e.column_name
ORDER BY e.table_name, e.column_name;

-- PKs must consist solely of id; the view lookup index must be article_id,created_at.
SELECT t.name AS expected_table, CASE WHEN EXISTS (
    SELECT 1 FROM sys.indexes i JOIN sys.index_columns ic
      ON ic.object_id = i.object_id AND ic.index_id = i.index_id
    JOIN sys.columns c ON c.object_id = ic.object_id AND c.column_id = ic.column_id
    WHERE i.object_id = OBJECT_ID(N'dbo.' + t.name) AND i.is_primary_key = 1
      AND i.is_disabled = 0 AND ic.key_ordinal = 1 AND c.name = N'id'
      AND (SELECT COUNT(*) FROM sys.index_columns k WHERE k.object_id=i.object_id
           AND k.index_id=i.index_id AND k.key_ordinal > 0) = 1
) THEN 'OK' ELSE 'MISSING_OR_MISMATCH' END AS primary_key_result
FROM (VALUES (N'jecblog_articles'), (N'jecblog_article_views')) t(name);

SELECT CASE WHEN EXISTS (
    SELECT 1 FROM sys.indexes i
    WHERE i.object_id = OBJECT_ID(N'dbo.jecblog_article_views')
      AND i.name = N'ix_jecblog_article_views_article_created'
      AND i.is_disabled = 0 AND i.has_filter = 0
      AND (SELECT COUNT(*) FROM sys.index_columns k WHERE k.object_id=i.object_id
           AND k.index_id=i.index_id AND k.key_ordinal > 0) = 2
      AND EXISTS (SELECT 1 FROM sys.index_columns k JOIN sys.columns c
          ON c.object_id=k.object_id AND c.column_id=k.column_id
          WHERE k.object_id=i.object_id AND k.index_id=i.index_id AND k.key_ordinal=1 AND c.name=N'article_id')
      AND EXISTS (SELECT 1 FROM sys.index_columns k JOIN sys.columns c
          ON c.object_id=k.object_id AND c.column_id=k.column_id
          WHERE k.object_id=i.object_id AND k.index_id=i.index_id AND k.key_ordinal=2 AND c.name=N'created_at')
) THEN 'OK' ELSE 'MISSING_OR_MISMATCH' END AS view_index_result;

SELECT CASE WHEN EXISTS (
    SELECT 1 FROM sys.foreign_keys f JOIN sys.foreign_key_columns k ON k.constraint_object_id=f.object_id
    WHERE f.name=N'fk_jecblog_article_views_article'
      AND f.parent_object_id=OBJECT_ID(N'dbo.jecblog_article_views')
      AND f.referenced_object_id=OBJECT_ID(N'dbo.jecblog_articles')
      AND COL_NAME(k.parent_object_id,k.parent_column_id)=N'article_id'
      AND COL_NAME(k.referenced_object_id,k.referenced_column_id)=N'id'
      AND f.is_disabled=0 AND f.is_not_trusted=0
      AND f.delete_referential_action_desc=N'CASCADE' AND f.update_referential_action_desc=N'NO_ACTION'
      AND (SELECT COUNT(*) FROM sys.foreign_key_columns c WHERE c.constraint_object_id=f.object_id)=1
) THEN 'OK' ELSE 'MISSING_OR_MISMATCH' END AS view_foreign_key_result;

-- Change NULL to an existing article ID. Run this block before/after REST requests.
DECLARE @articleId bigint = NULL;
DECLARE @asOf datetime2(6) = SYSUTCDATETIME();
DECLARE @since datetime2(6) = DATEADD(day, -30, @asOf);
IF @articleId IS NOT NULL
BEGIN
    SELECT COUNT_BIG(*) AS all_time_views FROM dbo.jecblog_article_views WHERE article_id=@articleId;
    SELECT a.id, a.status, @asOf AS as_of_utc,
           v.views_30d, l.likes_30d, c.comments_30d,
           v.views_30d + 3*l.likes_30d + 5*c.comments_30d AS score_30d
    FROM dbo.jecblog_articles a
    CROSS APPLY (SELECT COUNT_BIG(*) AS views_30d FROM dbo.jecblog_article_views
                 WHERE article_id=a.id AND created_at>=@since AND created_at<=@asOf) v
    CROSS APPLY (SELECT COUNT_BIG(*) AS likes_30d FROM dbo.jecblog_likes
                 WHERE article_id=a.id AND created_at>=@since AND created_at<=@asOf) l
    CROSS APPLY (SELECT COUNT_BIG(*) AS comments_30d FROM dbo.jecblog_comments
                 WHERE article_id=a.id AND is_hidden=0 AND created_at>=@since AND created_at<=@asOf) c
    WHERE a.id=@articleId;
END;
