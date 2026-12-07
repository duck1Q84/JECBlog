# JECBlog 初期セットアップ手順書

対象：JECBlog を新しい PC で動かす開発者・評価者。
所要時間：約 30 分（データベースが用意済みの場合）。

> 認証情報（DB のパスワード、JWT の秘密鍵、SMTP のパスワード）は**環境変数でのみ**渡します。ファイルに書いたり、リポジトリにコミットしたりしないでください。

## 1. 構成

| 部分 | 内容 | 既定の URL |
| --- | --- | --- |
| フロントエンド | Vue 3 ＋ Vite（`frontend/`） | http://localhost:5173 |
| バックエンド | Spring Boot 3（`backend/`、REST API は `/api` 以下） | http://localhost:8080 |
| データベース | Microsoft SQL Server（`dbo.jecblog_*` の 10 表） | `10.32.97.1\SOTSU` / `25jn01_G08` |

開発時は Vite の開発サーバーが `/api` をバックエンド（8080）へ転送するため、ブラウザではフロントエンドの URL だけを開きます。

## 2. 必要なソフトウェア

| ソフトウェア | バージョン | 確認コマンド |
| --- | --- | --- |
| JDK | 17 以上（Java 21 で動作確認） | `java -version` |
| Node.js | 20.19 以上 または 22.12 以上（Node 24 で動作確認） | `node -v` |
| SQL Server Management Studio（SSMS） | 任意の新しい版 | ― |
| ブラウザ | Microsoft Edge または Google Chrome | ― |

- Maven のインストールは不要です（同梱の Maven Wrapper `mvnw.cmd` を使用）。初回はインターネット接続が必要です。
- 学校の PC では Node.js が `Z:\tools\nodejs` にあります。PowerShell で `$env:PATH = "Z:\tools\nodejs;$env:PATH"` を実行してから使ってください。
- PowerShell では `npm` ではなく `npm.cmd` を使います。

## 3. データベースの準備

### 3-1. 学校のデータベース（既に構築済みの場合）

学校の `25jn01_G08` には、移行スクリプト 001〜016 がすべて適用済みです。**作業は不要**です。SSMS で次を実行し、10 表があることだけ確認します。

```sql
SELECT DB_NAME() AS database_name;
SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
WHERE TABLE_TYPE = 'BASE TABLE' AND TABLE_NAME LIKE 'jecblog[_]%'
ORDER BY TABLE_NAME;
```

期待結果：`jecblog_article_tags`、`jecblog_article_views`、`jecblog_articles`、`jecblog_categories`、`jecblog_comments`、`jecblog_images`、`jecblog_likes`、`jecblog_password_reset_tokens`、`jecblog_tags`、`jecblog_users`。

### 3-2. 新しいデータベースに一から作る場合

`docs/sql/` のスクリプトを、内容を確認してから SSMS で**手動で**、次の順に実行します。どのスクリプトも、対象 DB の確認や二重実行の防止を行い、既存の表を削除しません。

| 順 | スクリプト | 内容 |
| --- | --- | --- |
| 1 | `003_initialize_jecblog_sqlserver.sql` | 基本の 7 表を作成（詳細：[SQLSERVER_INITIALIZATION.md](SQLSERVER_INITIALIZATION.md)） |
| 2 | `004_verify_jecblog_schema.sql` | 作成結果の確認（読み取りのみ） |
| 3 | `005_add_article_views.sql` → `006_verify_article_views.sql` | 閲覧記録の表 |
| 4 | `009_add_article_cover_image_url.sql` | 記事のサムネイル列（007 の後継。どちらか一方でよい） |
| 5 | `010_enable_admin_role.sql` | ADMIN 権限を有効化 |
| 6 | `012` → `013` → `014` | アカウント状態、記事・コメントの管理者削除／非表示 |
| 7 | `015_add_images.sql` → `016_add_password_reset_tokens.sql` | 画像、パスワード再設定 |
| 8 | `008_seed_classifications_review.sql`（任意） | サンプルのカテゴリ・タグ（「その他」を含む） |

- 表の構造は [ER図](design/jecblog-er.png) を参照してください。
- スクリプトは学校の環境（`SOTSU` / `25jn01_G08`）以外では止まるように書かれています。別の環境で使う場合は、冒頭の確認部分を読んでから判断してください。
- `002_seed_categories_tags.sql` は初期の検証用の古いスクリプトです。使いません。

## 4. バックエンドの起動

PowerShell を開き、リポジトリの `backend` フォルダーで実行します。

```powershell
cd backend
$env:DB_URL = 'jdbc:sqlserver://10.32.97.1;instanceName=SOTSU;databaseName=25jn01_G08;encrypt=true;trustServerCertificate=true'
$env:DB_USERNAME = Read-Host 'SQL Server ユーザー名'
$dbCredential = Get-Credential -UserName $env:DB_USERNAME -Message 'SQL Server のパスワード'
$env:DB_PASSWORD = $dbCredential.GetNetworkCredential().Password
# JWT の秘密鍵（32 バイトの乱数を Base64 にしたもの）。既に設定済みなら同じ値を使い続ける
if (-not $env:JWT_SECRET) {
    $bytes = New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $env:JWT_SECRET = [Convert]::ToBase64String($bytes)
}
.\mvnw.cmd spring-boot:run
```

コンソールに `Started JecBlogApplication` と表示されれば成功です。

| 環境変数 | 必須 | 説明 |
| --- | --- | --- |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | 必須 | SQL Server の接続先と認証情報 |
| `JWT_SECRET` | 必須 | ログイン用トークンの署名鍵。32 バイト以上の乱数を Base64 で。変更すると全員がログアウトされる |
| `JWT_EXPIRATION_SECONDS` | 任意 | ログインの有効時間（既定 3600 秒） |
| `SERVER_PORT` | 任意 | バックエンドのポート（既定 8080） |
| `MAIL_HOST` ほか | 任意 | パスワード再設定メールの送信（5 章） |

- 表は自動で作成・変更しません（`ddl-auto=validate`）。必要な列が足りないと起動時にエラーになるため、3 章の移行が済んでいるか確認してください。
- 学校のデータベースに対して `create`・`create-drop`・`update` を設定してはいけません。

## 5. パスワード再設定メール（任意）

`MAIL_HOST` を設定しない場合、メールは送らず、再設定リンクをバックエンドのログに出力します（ローカルでの確認・デモ用）。実際に送信する場合は、バックエンドを起動する前に次を設定します。

| 環境変数 | 説明 |
| --- | --- |
| `MAIL_HOST` / `MAIL_PORT` | SMTP サーバーとポート（既定 587、STARTTLS） |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | SMTP のアカウントとパスワード（Gmail は「アプリ パスワード」を使用） |
| `MAIL_FROM` | 差出人アドレス（省略時は `MAIL_USERNAME`） |
| `FRONTEND_BASE_URL` | メール内リンクの URL（既定 `http://localhost:5173`） |

## 6. フロントエンドの起動

**別の** PowerShell を開き、`frontend` フォルダーで実行します。

```powershell
$env:PATH = "Z:\tools\nodejs;$env:PATH"   # 学校の PC の場合
cd frontend
npm.cmd ci          # 初回、または依存関係が変わったとき
npm.cmd run dev
```

表示された URL（通常 http://localhost:5173 ）をブラウザで開き、TOP ページが表示されれば完了です。

## 7. 最初の管理者を作る

1. 画面の「新規登録」でアカウントを作ります。
2. SSMS で `docs/sql/011_set_user_role_review.sql` を開き、冒頭の `@TargetUserId`（ID）と `@TargetEmail`（メールアドレス）を入力し、内容を確認してから `@Approved = 1` にして実行します。
3. そのアカウントでログインし直すと、マイページに「管理者ダッシュボード」のリンクが表示され、管理画面（`/admin`）に入れます。
4. 2 人目以降の管理者は、管理画面の「ユーザー → ユーザー詳細 →『管理者に変更』」で設定できます。

> 値を入力した 011 のスクリプトはコミットしないでください。実行後は `NULL` に戻します。

## 8. 動作確認とテスト

| 確認 | 方法 |
| --- | --- |
| 画面の総合確認 | [manual-walkthrough.md](manual-walkthrough.md) のチェックリスト |
| バックエンドの自動テスト | `backend` で `.\mvnw.cmd test`（H2 のメモリ DB を使うため SQL Server 不要） |
| フロントエンドのビルド | `frontend` で `npm.cmd run build` |
| フロントエンドの単体テスト | `frontend` で `node --test` |
| ブラウザテスト | `frontend` で `node tests/<名前>.browser.mjs`（先に build が必要。Edge を自動操作） |

## 9. よくあるトラブル

| 症状 | 原因と対処 |
| --- | --- |
| バックエンド起動時に `Login failed for user` | `DB_USERNAME` / `DB_PASSWORD` の誤り。入力し直して再起動 |
| 起動時に `Schema-validation: missing column` / `missing table` | 移行スクリプトの未実行。3 章の該当スクリプトを確認して実行 |
| 起動時に JWT_SECRET のエラー | 未設定、または 32 バイト未満。4 章の方法で作り直す |
| 画面に「サーバーに接続できません。」と出る | バックエンドが起動していない、またはポートが 8080 以外（`frontend/vite.config.js` の転送先も合わせる） |
| `npm.cmd` が見つからない | Node.js が PATH にない。`$env:PATH = "Z:\tools\nodejs;$env:PATH"` を実行 |
| 再起動したら全員ログアウトされた | `JWT_SECRET` が変わった。毎回同じ値を設定する |
| パスワード再設定メールが届かない | `MAIL_HOST` 未設定ならリンクはバックエンドのログに出る。Gmail は通常のパスワードではなくアプリ パスワードが必要。同じアカウントへの送信は 1 時間に 3 通まで |
