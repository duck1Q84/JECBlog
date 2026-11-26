-- MANUAL ONLY: explicitly approve ONE existing test user after running 010.
-- Promotion: ExpectedRole=USER, TargetRole=ADMIN. Revocation: ADMIN -> USER.
-- No account/password creation. No arbitrary API endpoint. Never commit populated values.
SET NOCOUNT ON;
SET XACT_ABORT ON;
DECLARE @TargetUserId bigint = NULL;       -- Fill with the reviewed existing ID.
DECLARE @TargetEmail nvarchar(254) = NULL; -- Fill with the reviewed exact email.
DECLARE @ExpectedRole varchar(20) = 'USER';
DECLARE @TargetRole varchar(20) = 'ADMIN';
DECLARE @Approved bit = 0;                -- Change to 1 only after reviewing the target.
IF DB_NAME() <> N'25jn01_G08' OR COALESCE(CONVERT(nvarchar(128), SERVERPROPERTY('InstanceName')), N'') <> N'SOTSU'
    THROW 51100, 'Wrong database or instance.', 1;
IF @@TRANCOUNT <> 0
    THROW 51101, 'Run without an existing transaction.', 1;
IF @Approved <> 1 OR @TargetUserId IS NULL OR @TargetUserId <= 0 OR NULLIF(LTRIM(RTRIM(@TargetEmail)), N'') IS NULL
    THROW 51102, 'Explicit ID, email and approval are required.', 1;
IF @ExpectedRole IS NULL OR @TargetRole IS NULL OR @ExpectedRole NOT IN ('USER','ADMIN')
   OR @TargetRole NOT IN ('USER','ADMIN') OR @ExpectedRole = @TargetRole
    THROW 51103, 'Expected USER -> ADMIN or ADMIN -> USER.', 1;
IF OBJECT_ID(N'dbo.jecblog_users',N'U') IS NULL
   OR COL_LENGTH(N'dbo.jecblog_users',N'role') <> 20
   OR NOT EXISTS (SELECT 1 FROM sys.check_constraints
       WHERE parent_object_id = OBJECT_ID(N'dbo.jecblog_users') AND name = N'ck_jecblog_users_role'
       AND is_disabled = 0 AND is_not_trusted = 0 AND definition LIKE '%ADMIN%')
    THROW 51104, 'Verify schema and run reviewed script 010 first.', 1;
BEGIN TRY
    BEGIN TRANSACTION;
    IF (SELECT COUNT_BIG(*) FROM dbo.jecblog_users WITH (UPDLOCK,HOLDLOCK) WHERE email = @TargetEmail) <> 1
        THROW 51105, 'Email must match exactly one account.', 1;
    IF (SELECT COUNT_BIG(*) FROM dbo.jecblog_users WITH (UPDLOCK,HOLDLOCK)
        WHERE id = @TargetUserId AND email = @TargetEmail AND [role] = @ExpectedRole) <> 1
        THROW 51106, 'ID/email/current role do not match; no changes made.', 1;
    UPDATE dbo.jecblog_users SET [role] = @TargetRole, updated_at = SYSUTCDATETIME()
    WHERE id = @TargetUserId AND email = @TargetEmail AND [role] = @ExpectedRole;
    IF @@ROWCOUNT <> 1
        THROW 51107, 'Expected exactly one updated row.', 1;
    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
SELECT id, email, [role], updated_at FROM dbo.jecblog_users WHERE id = @TargetUserId;
-- The old role JWT returns 401 on the next request. Log in again.
