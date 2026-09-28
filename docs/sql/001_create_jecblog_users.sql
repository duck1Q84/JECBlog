-- Run manually in the school SQL Server database. Never alters existing objects.
SET XACT_ABORT ON;
IF DB_NAME() <> N'25jn0135'
    THROW 50001, 'Select the school database 25jn0135 before running this script.', 1;
IF OBJECT_ID(N'dbo.jecblog_users') IS NOT NULL
    THROW 50002, 'dbo.jecblog_users already exists. Stop and verify ownership; no objects were changed.', 1;

CREATE TABLE dbo.jecblog_users (
    id BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_jecblog_users PRIMARY KEY,
    email NVARCHAR(254) NOT NULL,
    password_hash VARCHAR(60) NOT NULL,
    display_name NVARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL CONSTRAINT df_jecblog_users_role DEFAULT 'USER',
    created_at DATETIME2(6) NOT NULL,
    updated_at DATETIME2(6) NOT NULL,
    CONSTRAINT uk_jecblog_users_email UNIQUE (email),
    CONSTRAINT ck_jecblog_users_role CHECK (role = 'USER')
);
