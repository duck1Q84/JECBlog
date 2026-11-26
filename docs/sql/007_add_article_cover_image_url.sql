-- REVIEW ONLY. Do not run automatically. Existing rows remain NULL.
-- Run only after confirming the schema with the read-only query below.
IF DB_NAME() <> N'25jn01_G08' OR COALESCE(CONVERT(nvarchar(128), SERVERPROPERTY('InstanceName')),N'') <> N'SOTSU'
    THROW 50700, 'Wrong database or instance.', 1;
IF OBJECT_ID(N'dbo.jecblog_articles', N'U') IS NULL
    THROW 50701, 'Expected project article table missing.', 1;
SELECT name, TYPE_NAME(user_type_id) AS type_name, max_length, is_nullable
FROM sys.columns WHERE object_id = OBJECT_ID(N'dbo.jecblog_articles') AND name = N'cover_image_url';
IF EXISTS (SELECT 1 FROM sys.columns WHERE object_id = OBJECT_ID(N'dbo.jecblog_articles') AND name = N'cover_image_url')
    THROW 50702, 'Column already exists. Review mapping; no changes made.', 1;
ALTER TABLE dbo.jecblog_articles ADD cover_image_url NVARCHAR(1000) NULL;
