-- Run manually in SSMS only after Hibernate has created the JECBlog tables.
-- Inserts example classification data only; never updates or deletes existing rows.
SET XACT_ABORT ON;
IF DB_NAME() <> N'25jn0135'
    THROW 50001, 'Select database 25jn0135 before running this script.', 1;
IF OBJECT_ID(N'dbo.jecblog_categories', N'U') IS NULL OR OBJECT_ID(N'dbo.jecblog_tags', N'U') IS NULL
    THROW 50002, 'Start the backend to create the project tables first.', 1;

BEGIN TRANSACTION;
INSERT INTO dbo.jecblog_categories (name, slug, description, created_at, updated_at)
SELECT N'Backend', 'backend', N'Backend development', SYSUTCDATETIME(), SYSUTCDATETIME()
WHERE NOT EXISTS (SELECT 1 FROM dbo.jecblog_categories WHERE name = N'Backend' OR slug = 'backend');

INSERT INTO dbo.jecblog_tags (name, slug, created_at, updated_at)
SELECT N'Java', 'java', SYSUTCDATETIME(), SYSUTCDATETIME()
WHERE NOT EXISTS (SELECT 1 FROM dbo.jecblog_tags WHERE name = N'Java' OR slug = 'java');

INSERT INTO dbo.jecblog_tags (name, slug, created_at, updated_at)
SELECT N'Spring Boot', 'spring-boot', SYSUTCDATETIME(), SYSUTCDATETIME()
WHERE NOT EXISTS (SELECT 1 FROM dbo.jecblog_tags WHERE name = N'Spring Boot' OR slug = 'spring-boot');
COMMIT TRANSACTION;

SELECT id, name, slug FROM dbo.jecblog_categories ORDER BY id;
SELECT id, name, slug FROM dbo.jecblog_tags ORDER BY id;
