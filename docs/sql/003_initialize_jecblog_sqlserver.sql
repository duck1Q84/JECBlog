-- JECBlog schema initialization; review before running manually in SSMS.
-- Target: 10.32.97.1\SOTSU / 25jn01_G08 / dbo.
-- Snapshot: current JPA entities; Role = USER only.
-- Execute the WHOLE file in one batch. No GO, CREATE DATABASE, DROP, or seed data.
-- This is a first-install script, not an upgrade: any existing named object aborts.
-- No database defaults: JPA initializes role/is_hidden and UTC timestamps.
-- NVARCHAR uses the database's existing collation; no collation is changed.

SET NOCOUNT ON;
SET XACT_ABORT ON;

IF COALESCE(CONVERT(NVARCHAR(128), SERVERPROPERTY('InstanceName')), N'') <> N'SOTSU'
    THROW 50301, 'Wrong SQL Server instance. Connect to 10.32.97.1\SOTSU.', 1;
IF DB_NAME() <> N'25jn01_G08'
    THROW 50302, 'Wrong database. Select 25jn01_G08 in SSMS.', 1;
IF SCHEMA_ID(N'dbo') IS NULL
    THROW 50303, 'dbo schema is missing. Stop and contact the database administrator.', 1;
IF @@TRANCOUNT <> 0
    THROW 50304, 'Use a session with no active transaction.', 1;

BEGIN TRY
    BEGIN TRANSACTION;

    -- Include constraints as well as table names to avoid collisions.
    IF EXISTS (
        SELECT 1 FROM sys.objects
        WHERE schema_id = SCHEMA_ID(N'dbo')
          AND name IN (N'jecblog_users',
                       N'jecblog_categories',
                       N'jecblog_tags',
                       N'jecblog_articles',
                       N'jecblog_article_tags',
                       N'jecblog_likes',
                       N'jecblog_comments',
                       N'pk_jecblog_users',
                       N'uk_jecblog_users_email',
                       N'ck_jecblog_users_role',
                       N'pk_jecblog_categories',
                       N'uk_jecblog_categories_name',
                       N'uk_jecblog_categories_slug',
                       N'pk_jecblog_tags',
                       N'uk_jecblog_tags_name',
                       N'uk_jecblog_tags_slug',
                       N'pk_jecblog_articles',
                       N'ck_jecblog_articles_status',
                       N'fk_jecblog_articles_author',
                       N'fk_jecblog_articles_category',
                       N'pk_jecblog_article_tags',
                       N'uk_jecblog_article_tags',
                       N'fk_jecblog_article_tags_article',
                       N'fk_jecblog_article_tags_tag',
                       N'pk_jecblog_likes',
                       N'fk_jecblog_likes_user',
                       N'fk_jecblog_likes_article',
                       N'pk_jecblog_comments',
                       N'fk_jecblog_comments_article',
                       N'fk_jecblog_comments_user',
                       N'fk_jecblog_comments_parent',
                       N'ck_jecblog_comments_not_self')
    )
        THROW 50305, 'A target table or constraint already exists. Nothing will be overwritten.', 1;

    CREATE TABLE [dbo].[jecblog_users] (
        [id] BIGINT IDENTITY(1,1) NOT NULL,
        [email] NVARCHAR(254) NOT NULL,
        [password_hash] VARCHAR(60) NOT NULL,
        [display_name] NVARCHAR(100) NOT NULL,
        [bio] NVARCHAR(1000) NULL,
        [avatar_url] NVARCHAR(500) NULL,
        [role] VARCHAR(20) NOT NULL,
        [created_at] DATETIME2(6) NOT NULL,
        [updated_at] DATETIME2(6) NOT NULL,
        CONSTRAINT [pk_jecblog_users] PRIMARY KEY ([id]),
        CONSTRAINT [uk_jecblog_users_email] UNIQUE ([email]),
        CONSTRAINT [ck_jecblog_users_role] CHECK ([role] IN ('USER'))
    );

    CREATE TABLE [dbo].[jecblog_categories] (
        [id] BIGINT IDENTITY(1,1) NOT NULL,
        [name] NVARCHAR(100) NOT NULL,
        [slug] VARCHAR(100) NOT NULL,
        [description] NVARCHAR(1000) NULL,
        [created_at] DATETIME2(6) NOT NULL,
        [updated_at] DATETIME2(6) NOT NULL,
        CONSTRAINT [pk_jecblog_categories] PRIMARY KEY ([id]),
        CONSTRAINT [uk_jecblog_categories_name] UNIQUE ([name]),
        CONSTRAINT [uk_jecblog_categories_slug] UNIQUE ([slug])
    );

    CREATE TABLE [dbo].[jecblog_tags] (
        [id] BIGINT IDENTITY(1,1) NOT NULL,
        [name] NVARCHAR(100) NOT NULL,
        [slug] VARCHAR(100) NOT NULL,
        [created_at] DATETIME2(6) NOT NULL,
        [updated_at] DATETIME2(6) NOT NULL,
        CONSTRAINT [pk_jecblog_tags] PRIMARY KEY ([id]),
        CONSTRAINT [uk_jecblog_tags_name] UNIQUE ([name]),
        CONSTRAINT [uk_jecblog_tags_slug] UNIQUE ([slug])
    );

    CREATE TABLE [dbo].[jecblog_articles] (
        [id] BIGINT IDENTITY(1,1) NOT NULL,
        [title] NVARCHAR(200) NOT NULL,
        [content] NVARCHAR(MAX) NOT NULL,
        [status] VARCHAR(20) NOT NULL,
        [author_id] BIGINT NOT NULL,
        [category_id] BIGINT NULL,
        [created_at] DATETIME2(6) NOT NULL,
        [updated_at] DATETIME2(6) NOT NULL,
        CONSTRAINT [pk_jecblog_articles] PRIMARY KEY ([id]),
        CONSTRAINT [ck_jecblog_articles_status] CHECK ([status] IN ('DRAFT','PUBLISHED')),
        CONSTRAINT [fk_jecblog_articles_author] FOREIGN KEY ([author_id]) REFERENCES [dbo].[jecblog_users] ([id]) ON DELETE NO ACTION ON UPDATE NO ACTION,
        CONSTRAINT [fk_jecblog_articles_category] FOREIGN KEY ([category_id]) REFERENCES [dbo].[jecblog_categories] ([id]) ON DELETE NO ACTION ON UPDATE NO ACTION
    );

    CREATE TABLE [dbo].[jecblog_article_tags] (
        [article_id] BIGINT NOT NULL,
        [tag_id] BIGINT NOT NULL,
        CONSTRAINT [pk_jecblog_article_tags] PRIMARY KEY ([article_id], [tag_id]),
        CONSTRAINT [uk_jecblog_article_tags] UNIQUE ([article_id], [tag_id]),
        CONSTRAINT [fk_jecblog_article_tags_article] FOREIGN KEY ([article_id]) REFERENCES [dbo].[jecblog_articles] ([id]) ON DELETE NO ACTION ON UPDATE NO ACTION,
        CONSTRAINT [fk_jecblog_article_tags_tag] FOREIGN KEY ([tag_id]) REFERENCES [dbo].[jecblog_tags] ([id]) ON DELETE NO ACTION ON UPDATE NO ACTION
    );

    CREATE TABLE [dbo].[jecblog_likes] (
        [user_id] BIGINT NOT NULL,
        [article_id] BIGINT NOT NULL,
        [created_at] DATETIME2(6) NOT NULL,
        CONSTRAINT [pk_jecblog_likes] PRIMARY KEY ([user_id], [article_id]),
        CONSTRAINT [fk_jecblog_likes_user] FOREIGN KEY ([user_id]) REFERENCES [dbo].[jecblog_users] ([id]) ON DELETE NO ACTION ON UPDATE NO ACTION,
        CONSTRAINT [fk_jecblog_likes_article] FOREIGN KEY ([article_id]) REFERENCES [dbo].[jecblog_articles] ([id]) ON DELETE NO ACTION ON UPDATE NO ACTION
    );

    CREATE TABLE [dbo].[jecblog_comments] (
        [id] BIGINT IDENTITY(1,1) NOT NULL,
        [article_id] BIGINT NOT NULL,
        [user_id] BIGINT NOT NULL,
        [parent_comment_id] BIGINT NULL,
        [content] NVARCHAR(2000) NOT NULL,
        [is_hidden] BIT NOT NULL,
        [created_at] DATETIME2(6) NOT NULL,
        [updated_at] DATETIME2(6) NOT NULL,
        CONSTRAINT [pk_jecblog_comments] PRIMARY KEY ([id]),
        CONSTRAINT [fk_jecblog_comments_article] FOREIGN KEY ([article_id]) REFERENCES [dbo].[jecblog_articles] ([id]) ON DELETE NO ACTION ON UPDATE NO ACTION,
        CONSTRAINT [fk_jecblog_comments_user] FOREIGN KEY ([user_id]) REFERENCES [dbo].[jecblog_users] ([id]) ON DELETE NO ACTION ON UPDATE NO ACTION,
        CONSTRAINT [fk_jecblog_comments_parent] FOREIGN KEY ([parent_comment_id]) REFERENCES [dbo].[jecblog_comments] ([id]) ON DELETE NO ACTION ON UPDATE NO ACTION,
        CONSTRAINT [ck_jecblog_comments_not_self] CHECK ([parent_comment_id] IS NULL OR [parent_comment_id] <> [id])
    );

    -- Explicit @Index declarations in Like and Comment.
    CREATE INDEX [ix_jecblog_likes_article]
        ON [dbo].[jecblog_likes] ([article_id]);
    CREATE INDEX [ix_jecblog_comments_article_created]
        ON [dbo].[jecblog_comments] ([article_id], [created_at], [id]);

    COMMIT TRANSACTION;
    SELECT N'JECBlog: seven tables created. Run 004_verify_jecblog_schema.sql next.' AS [result];
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
