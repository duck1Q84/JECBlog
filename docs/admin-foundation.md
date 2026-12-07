# Admin 第1段階：ロールと認可

> 第3段階で enabled / auth_version を追加。現在の失効・移行・役割変更手順は [admin-users.md](admin-users.md) を優先する。以下は第1段階の履歴。

対象：10.32.97.1\SOTSU / 25jn01_G08 / dbo.jecblog_users。
この作業ではSQL Serverへの接続・DDL・ロール更新を実行していない。
README / AGENTS の Web / 25jn0135 は旧情報。実行環境の接続変数は変更しない。

## 認証と認可

- Role は USER / ADMIN。登録は必ず USER。RegisterRequest / ProfileRequest は role を受け取らない。
  余分な role フィールドは無視され、管理者への昇格は起きない。
- 既存 BearerTokenAuthenticationFilter → JwtAuthenticationProvider を維持。
- HS256署名、issuer、期限（許容時間差0）、必須claim・正のuser IDを既存decoderで検証。
- その後 CurrentUserAuthorities が毎リクエストDBからユーザーを取得し、ID・email・roleを照合。
  Tokenだけのroleを信頼しない。ROLE_ADMIN と hasRole("ADMIN") が対応する。
- /api/admin および /api/admin/** 全体をADMIN限定にする。Guest=401、USER=403、ADMIN=許可。
- 権限の確認には GET /api/admin/dashboard を使う（旧検証専用API /api/admin/test は2026年12月7日に削除）。
- 昇格・降格後、以前のroleを持つTokenは次のリクエストで401。再ログインが必要。
  アカウント削除・email不一致も401。roleはキャッシュしない（BearerリクエストごとにDB参照が1回増える）。
- これは任意Tokenのブラックリスト機構ではない。同じroleへの再昇格時は、有効期限内の同じroleのTokenが再度有効になり得る。
  個別セッション失効・token versionは本段階の対象外。通常の降格中に旧ADMIN権限は使えない。
- User Entity に enabled / 停用機構は存在しない。停用機能は追加していない。
- ADMINも現段階の記事所有者ルールに従う。他人の下書き閲覧、編集・削除はできない。
- USERのTag作成・投稿・Like・Comment権限は維持。管理用ロール変更APIや画面は追加しない。

## SQL Serverでの手動確認と実行順序

1. SSMSで SOTSU / 25jn01_G08 に接続し、次の読取り専用SQLで実定義を確認する。

~~~sql
SELECT DB_NAME() AS database_name, SERVERPROPERTY('InstanceName') AS instance_name;
SELECT name, TYPE_NAME(user_type_id) AS type_name, max_length, is_nullable
FROM sys.columns WHERE object_id=OBJECT_ID(N'dbo.jecblog_users') AND name=N'role';
SELECT name, definition, is_disabled, is_not_trusted
FROM sys.check_constraints WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_users');
~~~

2. 期待する列は VARCHAR(20) NOT NULL。既存003の制約は ck_jecblog_users_role、USERのみ。
   実機の名称・定義はこの環境では未検証。異なる制約名、追加のrole制約、無効な制約、想定外の定義なら中止し結果を報告する。
   名前を推測してDROPしない。
3. アプリを停止し、レビューした [010](sql/010_enable_admin_role.sql) を手動実行する。
   USER / ADMIN のCHECKにだけ変更する。既存ユーザー・role・テーブルを変更しない。
   既に同じ有効な制約なら変更しない。失敗時はトランザクションをロールバックする。
4. 新しいバックエンドを起動する。ddl-auto=validate を維持する。
   HibernateのvalidateだけではCHECKの許可値まで保証しないため、手順1の確認は省略しない。
5. 利用者が明示指定した既存テストユーザーをSSMSで確認する。メール・ID・現在roleだけを取得し、password_hashを表示しない。
6. [011](sql/011_set_user_role_review.sql) のローカルコピーで、確認したIDとメール、ExpectedRole=USER、TargetRole=ADMIN、Approved=1を設定し再レビューする。
   値未設定の原本は必ず中止する。メールは1件、ID/email/現在roleが一致する1件のみ更新し、更新行数を検証する。
   roleとupdated_at以外は変更しない。記入済みコピーや秘密をGitに追加しない。
7. 011を手動実行後、対象ユーザーで再ログインし、loginレスポンスのuser.role=ADMINとAdmin API 200を確認する。
8. 降格を検証する場合も011のローカルコピーを使い、同じID/email、ExpectedRole=ADMIN、TargetRole=USERとして明示承認する。
   再ログイン前のADMIN Tokenは401、新しいUSER Tokenは403となる。

## REST Client

[admin-foundation.http](admin-foundation.http) の順に Send Request。
PowerShellで資格情報を入力し、その環境を継承する新しいVS Codeプロセスから開く。
既に起動中のVS Codeは新しい環境変数を継承しない場合があるため、一度終了して起動する。

~~~powershell
$ordinary = Get-Credential -Message '既存USERのメールとパスワード'
$env:JECBLOG_USER_EMAIL = $ordinary.UserName
$env:JECBLOG_USER_PASSWORD = $ordinary.GetNetworkCredential().Password
$administrator = Get-Credential -Message '承認済みADMINのメールとパスワード'
$env:JECBLOG_ADMIN_EMAIL = $administrator.UserName
$env:JECBLOG_ADMIN_PASSWORD = $administrator.GetNetworkCredential().Password
code .
~~~

Tokenは名前付きログインレスポンスから参照する。固定Tokenを書かない。
新規管理者アカウントの自動作成、公開登録でのADMIN指定、ブラウザーStorageの編集は行わない。
実SQL Serverの移行・昇格・認可は利用者による手動検証待ち。
