-- Manual review ONLY. Stop all application instances before migration.
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF DB_NAME()<>N'25jn01_G08' OR COALESCE(CONVERT(nvarchar(128),SERVERPROPERTY('InstanceName')),N'')<>N'SOTSU'
 THROW 51300,'Wrong database or instance.',1;
IF @@TRANCOUNT<>0 THROW 51301,'Run without an existing transaction.',1;
IF OBJECT_ID(N'dbo.jecblog_articles',N'U') IS NULL THROW 51302,'Missing articles table.',1;
IF NOT EXISTS(SELECT 1 FROM sys.check_constraints WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_articles')
 AND name=N'ck_jecblog_articles_status' AND is_disabled=0 AND is_not_trusted=0 AND definition LIKE '%DRAFT%' AND definition LIKE '%PUBLISHED%')
 THROW 51303,'Review existing publication status constraint.',1;
BEGIN TRY
 BEGIN TRANSACTION;
 IF COL_LENGTH(N'dbo.jecblog_articles',N'admin_deleted_at') IS NULL
  EXEC(N'ALTER TABLE dbo.jecblog_articles ADD admin_deleted_at datetime2(6) NULL');
 IF NOT EXISTS(SELECT 1 FROM sys.columns WHERE object_id=OBJECT_ID(N'dbo.jecblog_articles') AND name=N'admin_deleted_at'
  AND TYPE_NAME(user_type_id)=N'datetime2' AND scale=6 AND is_nullable=1 AND is_computed=0 AND default_object_id=0)
  THROW 51304,'Unexpected admin_deleted_at definition; no replacement performed.',1;
 COMMIT TRANSACTION;
END TRY
BEGIN CATCH
 IF XACT_STATE()<>0 ROLLBACK TRANSACTION;
 THROW;
END CATCH;
SELECT name,TYPE_NAME(user_type_id) AS type_name,scale,is_nullable FROM sys.columns
WHERE object_id=OBJECT_ID(N'dbo.jecblog_articles') AND name=N'admin_deleted_at';
-- Existing rows remain NULL. No author, content, status or related data is changed.
-- New backend requires this column BEFORE startup with ddl-auto=validate.
