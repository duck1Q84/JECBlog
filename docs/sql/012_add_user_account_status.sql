-- MANUAL ONLY. Stop all application instances; review before running. No role changes.
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF DB_NAME() <> N'25jn01_G08' OR COALESCE(CONVERT(nvarchar(128),SERVERPROPERTY('InstanceName')),N'') <> N'SOTSU'
    THROW 51200, 'Wrong database or instance.', 1;
IF @@TRANCOUNT <> 0 THROW 51201, 'Run without an existing transaction.', 1;
IF OBJECT_ID(N'dbo.jecblog_users',N'U') IS NULL THROW 51202, 'Missing users table.', 1;
IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_users')
    AND name=N'ck_jecblog_users_role' AND is_disabled=0 AND is_not_trusted=0 AND definition LIKE '%ADMIN%')
    THROW 51203, 'Review ADMIN role constraint.', 1;
IF EXISTS (SELECT 1 FROM sys.columns WHERE object_id=OBJECT_ID(N'dbo.jecblog_users') AND
    ((name=N'enabled' AND (TYPE_NAME(user_type_id)<>N'bit' OR is_nullable<>0 OR is_computed<>0)) OR
     (name=N'auth_version' AND (TYPE_NAME(user_type_id)<>N'bigint' OR is_nullable<>0 OR is_computed<>0))))
    THROW 51204, 'Unexpected existing column definition.', 1;
BEGIN TRY
    BEGIN TRANSACTION;
    IF COL_LENGTH(N'dbo.jecblog_users',N'enabled') IS NULL
        EXEC(N'ALTER TABLE dbo.jecblog_users ADD enabled bit NOT NULL CONSTRAINT df_jecblog_users_enabled DEFAULT (1) WITH VALUES');
    IF COL_LENGTH(N'dbo.jecblog_users',N'auth_version') IS NULL
        EXEC(N'ALTER TABLE dbo.jecblog_users ADD auth_version bigint NOT NULL CONSTRAINT df_jecblog_users_auth_version DEFAULT (0) WITH VALUES');
    IF (SELECT COUNT(*) FROM sys.default_constraints d JOIN sys.columns c ON c.object_id=d.parent_object_id AND c.column_id=d.parent_column_id
        WHERE d.parent_object_id=OBJECT_ID(N'dbo.jecblog_users') AND
        ((c.name=N'enabled' AND d.name=N'df_jecblog_users_enabled' AND REPLACE(REPLACE(d.definition,'(',''),')','')='1') OR
         (c.name=N'auth_version' AND d.name=N'df_jecblog_users_auth_version' AND REPLACE(REPLACE(d.definition,'(',''),')','')='0')))<>2
        THROW 51205, 'Unexpected defaults; review manually.', 1;
    IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_users') AND name=N'ck_jecblog_users_auth_version')
        EXEC(N'ALTER TABLE dbo.jecblog_users WITH CHECK ADD CONSTRAINT ck_jecblog_users_auth_version CHECK (auth_version >= 0)');
    IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_users') AND name=N'ck_jecblog_users_auth_version'
        AND is_disabled=0 AND is_not_trusted=0 AND REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(definition,'(',''),')',''),'[',''),']',''),' ','')='auth_version>=0')
        THROW 51206, 'Unexpected auth_version constraint; review manually.', 1;
    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE()<>0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
SELECT name,TYPE_NAME(user_type_id) AS type_name,is_nullable FROM sys.columns
WHERE object_id=OBJECT_ID(N'dbo.jecblog_users') AND name IN(N'enabled',N'auth_version');
-- Existing users: enabled=1, auth_version=0. Existing profile/role data preserved.
-- New User mapping requires this migration BEFORE startup with ddl-auto=validate.
