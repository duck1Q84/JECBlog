-- Manual review only. Stop all application instances before applying.
-- Target: 10.32.97.1\SOTSU / 25jn01_G08. Creates one new project table; no existing table or data is changed.
-- Stores avatar / cover images uploaded through POST /api/images (JPEG, PNG, GIF, WebP; max 2MB each).
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF DB_NAME()<>N'25jn01_G08' OR COALESCE(CONVERT(nvarchar(128),SERVERPROPERTY('InstanceName')),N'')<>N'SOTSU'
 THROW 51500,'Wrong database or instance.',1;
IF @@TRANCOUNT<>0 THROW 51501,'Run without an existing transaction.',1;
IF OBJECT_ID(N'dbo.jecblog_users',N'U') IS NULL THROW 51502,'Missing users table.',1;
IF EXISTS(SELECT 1 FROM sys.objects WHERE schema_id=SCHEMA_ID(N'dbo')
 AND name IN(N'jecblog_images',N'pk_jecblog_images',N'uk_jecblog_images_token',N'fk_jecblog_images_owner'))
 THROW 51503,'An object name is already in use. Inspect it; do not overwrite it.',1;
BEGIN TRY
 BEGIN TRANSACTION;
 CREATE TABLE [dbo].[jecblog_images](
  [id] bigint IDENTITY(1,1) NOT NULL,
  [token] varchar(32) NOT NULL,
  [owner_id] bigint NOT NULL,
  [content_type] varchar(20) NOT NULL,
  [size_bytes] int NOT NULL,
  [data] varbinary(max) NOT NULL,
  [created_at] datetime2(6) NOT NULL,
  CONSTRAINT [pk_jecblog_images] PRIMARY KEY([id]),
  CONSTRAINT [uk_jecblog_images_token] UNIQUE([token]),
  CONSTRAINT [fk_jecblog_images_owner] FOREIGN KEY([owner_id]) REFERENCES [dbo].[jecblog_users]([id])
   ON DELETE CASCADE ON UPDATE NO ACTION
 );
 CREATE INDEX [ix_jecblog_images_owner_created] ON [dbo].[jecblog_images]([owner_id],[created_at]);
 COMMIT TRANSACTION;
END TRY
BEGIN CATCH
 IF XACT_STATE()<>0 ROLLBACK TRANSACTION;
 THROW;
END CATCH;
-- Read-only verification: 7 columns, PK + unique + index, 1 foreign key.
SELECT c.name,TYPE_NAME(c.user_type_id) AS type_name,c.max_length,c.is_nullable,c.is_identity
FROM sys.columns c WHERE c.object_id=OBJECT_ID(N'dbo.jecblog_images') ORDER BY c.column_id;
SELECT name,is_primary_key,is_unique FROM sys.indexes WHERE object_id=OBJECT_ID(N'dbo.jecblog_images') AND index_id>0;
SELECT name,delete_referential_action_desc FROM sys.foreign_keys WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_images');
-- Apply BEFORE starting the new backend (ddl-auto=validate fails without this table).
