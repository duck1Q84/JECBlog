-- Manual review/execution only. Target: 10.32.97.1\SOTSU / 25jn01_G08.
-- Supersedes the proposed column addition in 007; do not execute both scripts.
-- Mapping: Article.coverImageUrl, @Nationalized, @Column(length = 1000).
-- Adds a nullable column without a default or any UPDATE of existing articles.
SET NOCOUNT ON;
SET XACT_ABORT ON;

IF DB_NAME() <> N'25jn01_G08'
    THROW 50900, 'Wrong database. Select 25jn01_G08 before running this script.', 1;
IF COALESCE(CONVERT(nvarchar(128), SERVERPROPERTY('InstanceName')), N'') <> N'SOTSU'
    THROW 50901, 'Wrong SQL Server instance. Expected SOTSU.', 1;
IF OBJECT_ID(N'dbo.jecblog_articles', N'U') IS NULL
    THROW 50902, 'Expected dbo.jecblog_articles table is missing or not visible.', 1;
IF @@TRANCOUNT <> 0
    THROW 50903, 'Run this script without an existing transaction.', 1;

BEGIN TRY
    BEGIN TRANSACTION;

    IF EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.jecblog_articles', N'U')
          AND name = N'cover_image_url'
    )
    BEGIN
        IF NOT EXISTS (
            SELECT 1 FROM sys.columns
            WHERE object_id = OBJECT_ID(N'dbo.jecblog_articles', N'U')
              AND name = N'cover_image_url'
              AND user_type_id = TYPE_ID(N'nvarchar')
              AND max_length = 2000 -- NVARCHAR length in bytes: 1000 * 2
              AND is_nullable = 1
              AND is_computed = 0
              AND is_identity = 0
              AND default_object_id = 0
        )
            THROW 50904, 'Existing cover_image_url differs from NVARCHAR(1000) NULL without a default. Review manually; no change made.', 1;

        PRINT N'cover_image_url already matches; skipped.';
    END
    ELSE
    BEGIN
        ALTER TABLE dbo.jecblog_articles
            ADD cover_image_url NVARCHAR(1000) NULL;
        PRINT N'Added cover_image_url NVARCHAR(1000) NULL. Existing articles have NULL for this new column.';
    END;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0
        ROLLBACK TRANSACTION;
    THROW;
END CATCH;

-- Read-only verification. Expected: nvarchar / 1000 / 1.
SELECT N'dbo.jecblog_articles' AS table_name,
       name AS column_name,
       TYPE_NAME(user_type_id) AS data_type,
       max_length / 2 AS character_length,
       is_nullable
FROM sys.columns
WHERE object_id = OBJECT_ID(N'dbo.jecblog_articles', N'U')
  AND name = N'cover_image_url';
