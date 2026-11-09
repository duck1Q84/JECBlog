-- Manual migration only. The user confirmed this table name has no collision.
-- Target: 10.32.97.1\SOTSU / 25jn01_G08. Stop the backend before execution.
-- No historical view data is fabricated; view recording starts after deployment.
SET NOCOUNT ON;
SET XACT_ABORT ON;

IF COALESCE(CONVERT(nvarchar(128), SERVERPROPERTY('InstanceName')), N'') <> N'SOTSU'
    THROW 50501, 'Wrong instance: expected SOTSU.', 1;
IF DB_NAME() <> N'25jn01_G08'
    THROW 50502, 'Wrong database: expected 25jn01_G08.', 1;
IF @@TRANCOUNT <> 0
    THROW 50503, 'Run without an existing transaction.', 1;
IF OBJECT_ID(N'dbo.jecblog_articles', N'U') IS NULL
    THROW 50504, 'Required project articles table does not exist.', 1;
IF EXISTS (SELECT 1 FROM sys.objects WHERE schema_id = SCHEMA_ID(N'dbo')
           AND name IN (N'jecblog_article_views', N'pk_jecblog_article_views', N'fk_jecblog_article_views_article'))
    THROW 50505, 'An object name is already in use. Inspect it; do not overwrite it.', 1;

BEGIN TRY
    BEGIN TRANSACTION;
    CREATE TABLE [dbo].[jecblog_article_views] (
        [id] bigint IDENTITY(1,1) NOT NULL,
        [article_id] bigint NOT NULL,
        [created_at] datetime2(6) NOT NULL,
        CONSTRAINT [pk_jecblog_article_views] PRIMARY KEY ([id]),
        CONSTRAINT [fk_jecblog_article_views_article]
            FOREIGN KEY ([article_id]) REFERENCES [dbo].[jecblog_articles] ([id])
            ON DELETE CASCADE ON UPDATE NO ACTION
    );
    CREATE INDEX [ix_jecblog_article_views_article_created]
        ON [dbo].[jecblog_article_views] ([article_id], [created_at]);
    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

-- Read-only verification: exactly these 3 columns and 2 indexes (including PK).
SELECT c.name, TYPE_NAME(c.user_type_id) AS data_type, c.is_nullable, c.is_identity, c.scale
FROM sys.columns c WHERE c.object_id = OBJECT_ID(N'dbo.jecblog_article_views');
SELECT name, is_primary_key FROM sys.indexes
WHERE object_id = OBJECT_ID(N'dbo.jecblog_article_views') AND index_id > 0;
SELECT name, delete_referential_action_desc FROM sys.foreign_keys
WHERE parent_object_id = OBJECT_ID(N'dbo.jecblog_article_views');
