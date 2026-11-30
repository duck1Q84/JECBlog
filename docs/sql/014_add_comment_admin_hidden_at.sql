-- Manual review only. Stop all application instances before applying.
-- Target: 10.32.97.1\SOTSU / 25jn01_G08. No comment content or relationships are changed.
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF DB_NAME()<>N'25jn01_G08' OR COALESCE(CONVERT(nvarchar(128),SERVERPROPERTY('InstanceName')),N'')<>N'SOTSU'
 THROW 51400,'Wrong database or instance.',1;
IF @@TRANCOUNT<>0 THROW 51401,'Run without an existing transaction.',1;
IF OBJECT_ID(N'dbo.jecblog_comments',N'U') IS NULL THROW 51402,'Missing comments table.',1;
IF NOT EXISTS(SELECT 1 FROM sys.columns WHERE object_id=OBJECT_ID(N'dbo.jecblog_comments') AND name=N'is_hidden' AND TYPE_NAME(user_type_id)=N'bit' AND is_nullable=0)
 THROW 51403,'Unexpected author deletion column; review schema.',1;
IF NOT EXISTS(SELECT 1 FROM sys.check_constraints WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_comments') AND name=N'ck_jecblog_comments_not_self' AND is_disabled=0 AND is_not_trusted=0)
 THROW 51404,'Review comment self-reference check constraint.',1;
IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID(N'dbo.jecblog_comments') AND name=N'ix_jecblog_comments_article_created' AND is_disabled=0)
 THROW 51405,'Review comment index.',1;
IF (SELECT COUNT(*) FROM sys.foreign_keys WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_comments') AND name IN(N'fk_jecblog_comments_article',N'fk_jecblog_comments_user',N'fk_jecblog_comments_parent') AND is_disabled=0 AND is_not_trusted=0)<>3
 THROW 51406,'Review comment foreign keys; no constraints will be replaced.',1;
BEGIN TRY
 BEGIN TRANSACTION;
 IF COL_LENGTH(N'dbo.jecblog_comments',N'admin_hidden_at') IS NULL
  EXEC(N'ALTER TABLE dbo.jecblog_comments ADD admin_hidden_at datetime2(6) NULL');
 IF NOT EXISTS(SELECT 1 FROM sys.columns WHERE object_id=OBJECT_ID(N'dbo.jecblog_comments') AND name=N'admin_hidden_at'
  AND TYPE_NAME(user_type_id)=N'datetime2' AND scale=6 AND is_nullable=1 AND is_computed=0 AND default_object_id=0)
  THROW 51407,'Unexpected admin_hidden_at definition; no replacement performed.',1;
 COMMIT TRANSACTION;
END TRY
BEGIN CATCH
 IF XACT_STATE()<>0 ROLLBACK TRANSACTION;
 THROW;
END CATCH;
SELECT name,TYPE_NAME(user_type_id) AS type_name,scale,is_nullable FROM sys.columns
WHERE object_id=OBJECT_ID(N'dbo.jecblog_comments') AND name=N'admin_hidden_at';
-- Existing rows have NULL. Apply BEFORE starting the new backend (ddl-auto=validate).
-- Do not roll back to an older application that would reveal admin-hidden comment content.
