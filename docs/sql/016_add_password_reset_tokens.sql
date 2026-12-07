-- Manual review only. Stop all application instances before applying.
-- Target: 10.32.97.1\SOTSU / 25jn01_G08. Creates one new project table; no existing table or data is changed.
-- Stores password-reset links (SHA-256 hash only, never the emailed token). Rows older than 1 day are deleted by the app.
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF DB_NAME()<>N'25jn01_G08' OR COALESCE(CONVERT(nvarchar(128),SERVERPROPERTY('InstanceName')),N'')<>N'SOTSU'
 THROW 51600,'Wrong database or instance.',1;
IF @@TRANCOUNT<>0 THROW 51601,'Run without an existing transaction.',1;
IF OBJECT_ID(N'dbo.jecblog_users',N'U') IS NULL THROW 51602,'Missing users table.',1;
IF EXISTS(SELECT 1 FROM sys.objects WHERE schema_id=SCHEMA_ID(N'dbo')
 AND name IN(N'jecblog_password_reset_tokens',N'pk_jecblog_password_reset_tokens',
  N'uk_jecblog_password_reset_tokens_hash',N'fk_jecblog_password_reset_tokens_user'))
 THROW 51603,'An object name is already in use. Inspect it; do not overwrite it.',1;
BEGIN TRY
 BEGIN TRANSACTION;
 CREATE TABLE [dbo].[jecblog_password_reset_tokens](
  [id] bigint IDENTITY(1,1) NOT NULL,
  [user_id] bigint NOT NULL,
  [token_hash] varchar(64) NOT NULL,
  [expires_at] datetime2(6) NOT NULL,
  [used_at] datetime2(6) NULL,
  [created_at] datetime2(6) NOT NULL,
  CONSTRAINT [pk_jecblog_password_reset_tokens] PRIMARY KEY([id]),
  CONSTRAINT [uk_jecblog_password_reset_tokens_hash] UNIQUE([token_hash]),
  CONSTRAINT [fk_jecblog_password_reset_tokens_user] FOREIGN KEY([user_id]) REFERENCES [dbo].[jecblog_users]([id])
   ON DELETE CASCADE ON UPDATE NO ACTION
 );
 CREATE INDEX [ix_jecblog_password_reset_tokens_user_created]
  ON [dbo].[jecblog_password_reset_tokens]([user_id],[created_at]);
 COMMIT TRANSACTION;
END TRY
BEGIN CATCH
 IF XACT_STATE()<>0 ROLLBACK TRANSACTION;
 THROW;
END CATCH;
-- Read-only verification: 6 columns, PK + unique + index, 1 foreign key.
SELECT c.name,TYPE_NAME(c.user_type_id) AS type_name,c.max_length,c.scale,c.is_nullable,c.is_identity
FROM sys.columns c WHERE c.object_id=OBJECT_ID(N'dbo.jecblog_password_reset_tokens') ORDER BY c.column_id;
SELECT name,is_primary_key,is_unique FROM sys.indexes
WHERE object_id=OBJECT_ID(N'dbo.jecblog_password_reset_tokens') AND index_id>0;
SELECT name,delete_referential_action_desc FROM sys.foreign_keys
WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_password_reset_tokens');
-- Apply BEFORE starting the new backend (ddl-auto=validate fails without this table).
