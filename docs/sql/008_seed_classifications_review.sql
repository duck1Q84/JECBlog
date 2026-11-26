-- OPTIONAL seed data for review. Execute only if the APIs return [] and you approve these labels.
-- No explicit IDs, no overwrites, no deletion, no DDL. Existing names/slugs are preserved.
SET XACT_ABORT ON;
IF DB_NAME() <> N'25jn01_G08' OR COALESCE(CONVERT(nvarchar(128), SERVERPROPERTY('InstanceName')),N'') <> N'SOTSU'
    THROW 50800, 'Wrong database or instance.', 1;
IF OBJECT_ID(N'dbo.jecblog_categories',N'U') IS NULL OR OBJECT_ID(N'dbo.jecblog_tags',N'U') IS NULL
    THROW 50801, 'Expected project classification tables missing.', 1;
BEGIN TRY
    BEGIN TRANSACTION;
    INSERT INTO dbo.jecblog_categories (name, slug, description, created_at, updated_at)
    SELECT v.name, v.slug, NULL, SYSUTCDATETIME(), SYSUTCDATETIME()
    FROM (VALUES (N'フロントエンド','frontend'),(N'バックエンド','backend'),(N'データベース','database'),
        (N'インフラ・DevOps','infra-devops'),(N'AI・機械学習','ai-ml'),(N'モバイル開発','mobile'),(N'その他','other')) v(name,slug)
    WHERE NOT EXISTS (SELECT 1 FROM dbo.jecblog_categories c WITH (UPDLOCK,HOLDLOCK) WHERE c.name=v.name OR c.slug=v.slug);
    INSERT INTO dbo.jecblog_tags (name, slug, created_at, updated_at)
    SELECT v.name, v.slug, SYSUTCDATETIME(), SYSUTCDATETIME()
    FROM (VALUES (N'Java','java'),(N'Spring Boot','spring-boot'),(N'Vue','vue'),(N'SQL Server','sql-server')) v(name,slug)
    WHERE NOT EXISTS (SELECT 1 FROM dbo.jecblog_tags t WITH (UPDLOCK,HOLDLOCK) WHERE t.name=v.name OR t.slug=v.slug);
    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
SELECT id, name, slug FROM dbo.jecblog_categories ORDER BY id;
SELECT id, name, slug FROM dbo.jecblog_tags ORDER BY id;
