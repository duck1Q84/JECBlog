-- Manual review only. Never run as an application startup migration.
-- Target: 10.32.97.1\SOTSU / 25jn01_G08 / dbo.jecblog_users.
-- No user rows or roles are changed. Existing table is not rebuilt.
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF DB_NAME() <> N'25jn01_G08'
    THROW 51000, 'Wrong database; expected 25jn01_G08.', 1;
IF COALESCE(CONVERT(nvarchar(128), SERVERPROPERTY('InstanceName')), N'') <> N'SOTSU'
    THROW 51001, 'Wrong instance; expected SOTSU.', 1;
IF @@TRANCOUNT <> 0
    THROW 51002, 'Run without an existing transaction.', 1;
DECLARE @tableId int = OBJECT_ID(N'dbo.jecblog_users', N'U');
DECLARE @roleId int;
SELECT @roleId = column_id FROM sys.columns
WHERE object_id = @tableId AND name = N'role'
  AND TYPE_NAME(user_type_id) = N'varchar' AND max_length = 20 AND is_nullable = 0;
IF @tableId IS NULL OR @roleId IS NULL
    THROW 51003, 'Expected dbo.jecblog_users.role VARCHAR(20) NOT NULL; inspect schema.', 1;

-- Inspect this result before approving execution. Unexpected names/definitions abort below.
SELECT name, definition, is_disabled, is_not_trusted
FROM sys.check_constraints WHERE parent_object_id = @tableId;
DECLARE @constraintId int = OBJECT_ID(N'dbo.ck_jecblog_users_role', N'C');
IF @constraintId IS NULL OR NOT EXISTS (
    SELECT 1 FROM sys.check_constraints WHERE object_id = @constraintId
    AND parent_object_id = @tableId AND is_disabled = 0 AND is_not_trusted = 0)
    THROW 51004, 'Expected trusted ck_jecblog_users_role missing or mismatched; report actual constraint.', 1;
IF EXISTS (
    SELECT 1 FROM sys.check_constraints c
    WHERE c.parent_object_id = @tableId AND c.object_id <> @constraintId
      AND (c.parent_column_id = @roleId OR c.definition LIKE N'%role%'
           OR EXISTS (SELECT 1 FROM sys.sql_expression_dependencies d
                      WHERE d.referencing_id = c.object_id AND d.referenced_id = @tableId
                      AND d.referenced_minor_id = @roleId)))
    THROW 51005, 'Additional role CHECK constraint found; review manually, no changes made.', 1;
DECLARE @definition nvarchar(max);
SELECT @definition = UPPER(definition) FROM sys.check_constraints WHERE object_id = @constraintId;
SET @definition = REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
    @definition, N'[', N''), N']', N''), N'(', N''), N')', N''), N' ', N''), CHAR(9), N''), CHAR(13), N''), CHAR(10), N'');
DECLARE @alreadyEnabled bit = CASE WHEN @definition IN
    (N'ROLEIN''USER'',''ADMIN''', N'ROLEIN''ADMIN'',''USER''',
     N'ROLE=''USER''ORROLE=''ADMIN''', N'ROLE=''ADMIN''ORROLE=''USER''') THEN 1 ELSE 0 END;
IF @alreadyEnabled = 0 AND @definition NOT IN (N'ROLE=''USER''', N'ROLEIN''USER''')
    THROW 51006, 'Unexpected CHECK definition; report it, do not remove blindly.', 1;
BEGIN TRY
    BEGIN TRANSACTION;
    IF EXISTS (SELECT 1 FROM dbo.jecblog_users WITH (TABLOCKX, HOLDLOCK) WHERE [role] NOT IN ('USER', 'ADMIN'))
        THROW 51007, 'Unexpected stored role; no changes made.', 1;
    IF @alreadyEnabled = 0
    BEGIN
        ALTER TABLE dbo.jecblog_users DROP CONSTRAINT ck_jecblog_users_role;
        ALTER TABLE dbo.jecblog_users WITH CHECK ADD CONSTRAINT ck_jecblog_users_role
            CHECK ([role] IN ('USER', 'ADMIN'));
    END;
    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
SELECT name, definition, is_disabled, is_not_trusted
FROM sys.check_constraints WHERE parent_object_id = @tableId AND name = N'ck_jecblog_users_role';
