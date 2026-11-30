# Admin 第3段階：ユーザー管理

> 012移行と実環境確認は利用者より完了報告済み。第4段階以降、投稿数は管理削除済み記事を除外する。[記事管理](admin-articles.md)参照。

対象：10.32.97.1\SOTSU / 25jn01_G08 / dbo。実SQL Serverへの接続・DDL・データ変更は実行していない。
第2段階Dashboardの実DB表示は利用者が確認済み。この文書は第1段階のToken失効説明より優先する。

## 起動前の必須作業

**新しいUser Entityは enabled / auth_version を参照する。012の移行前に新バックエンドを学校DBへ起動してはいけない。**
Hibernateは引き続き ddl-auto=validate。移行前は列不足で起動に失敗する。updateで回避しない。
H2テストは独立したテスト用スキーマを生成するため、学校DBの移行を必要としない。

1. 既存アプリを全インスタンス停止し、学校の運用手順に従ってバックアップを確保する。
2. SSMSでSOTSU / 25jn01_G08を選択し、次の読取り専用SQLで実列・制約を確認する。

~~~sql
SELECT DB_NAME() AS database_name, SERVERPROPERTY('InstanceName') AS instance_name;
SELECT name, TYPE_NAME(user_type_id) AS type_name, is_nullable
FROM sys.columns WHERE object_id=OBJECT_ID(N'dbo.jecblog_users');
SELECT name, definition, is_disabled, is_not_trusted
FROM sys.check_constraints WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_users');
SELECT name, definition FROM sys.default_constraints
WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_users');
~~~

3. [012_add_user_account_status.sql](sql/012_add_user_account_status.sql)をレビューし、手動実行する。
   enabled BIT NOT NULL DEFAULT 1、auth_version BIGINT NOT NULL DEFAULT 0、非負CHECKを追加する。
   既存ユーザーは有効のまま、role・プロフィール・投稿は変更しない。
   実列が既に存在する場合は型/NULL/default/checkを照合し、想定外なら中止する。未知の制約は置換しない。
   失敗時はトランザクションをロールバックする。二重実行で列追加を繰り返さない。
4. 成功後だけ新しいバックエンドとフロントエンドを起動し、validateとAPIを確認する。
   接続環境変数とJWT_SECRETを変更する必要はない。

ロール昇格、サンプルユーザー投入、SQL自動実行はない。実列の有無はこのツール環境では未検証。
旧011の直接role更新はauth_versionを増やさず、安全制約を迂回するため、この段階以降の通常運用では使わない。
必要な復旧SQLは別途レビューし、サービス停止下で実施する。

## ページ

- /admin/users：表示名/メール検索、role・enabledフィルタ、10件ずつのページング、投稿数、詳細リンク。
- /admin/users/:id：表示名、メール、自己紹介、アバター、UTC保存日時のJST表示、role、状態、投稿数。
- AdminLayoutと既存認証を再利用。Guestは戻り先を付けてログインへ、USERは403。
- サーバーの現在のプロフィールでADMINを確認。localStorageのroleは認可根拠にしない。
- 操作は日本語のページ内dialogで再確認。キャンセル、処理中の二重送信防止、失敗時の元状態保持。
- 自分の降格/無効化ボタンは無効。最終判断はバックエンド。
- ユーザー名の独立フィールドは存在しないのでdisplayNameを使用する。

## API・DTO

全て /api/admin/** の既存 hasRole(ADMIN) を適用する。Controller → Service → Repository。

| Method / Path | リクエスト | レスポンス |
| --- | --- | --- |
| GET /api/admin/users | q(任意、100文字まで), role(USER/ADMIN), enabled(true/false), page(0以上), size(1〜100、既定10) | content / totalElements / totalPages / number / size |
| GET /api/admin/users/{id} | 正のID | AdminUserResponse |
| PATCH /api/admin/users/{id}/role | {"role":"USER"} または {"role":"ADMIN"} | 更新後AdminUserResponse |
| PATCH /api/admin/users/{id}/status | {"enabled":true} または {"enabled":false} | 更新後AdminUserResponse |

管理DTO：id, displayName, email, role, enabled, bio, avatarUrl, createdAt, articleCount。
passwordHash、JWT、authVersionは返さない。PATCHは指定された1フィールドのみ許可し、余分なフィールド/型変換を拒否する。
qは前後空白を除去し、表示名またはメールの部分一致。LIKEの%、_、[、!は文字としてエスケープする。
大文字小文字はDBのcollationに従う。フィルタはAND。createdAt DESC, id DESC。
DBのCOUNT、ページング、投稿数サブクエリを使用し、全表のEntity取得やユーザーごとの追加問い合わせをしない。
articleCountは現存する公開・下書きの両方。Dashboardの集計ルールは変更せず、totalUsersには無効ユーザーも含む。

| HTTP | 意味 |
| --- | --- |
| 400 | 不正なID、page/size/検索文字数、role/状態値、JSON型/余分なフィールド |
| 401 | 未認証、期限切れ、停用、Tokenのrole/version不一致 |
| 403 | 非ADMIN、またはロック待ち中に操作者が管理資格を失った場合 |
| 404 | USER_NOT_FOUND |
| 409 | SELF_ADMIN_CHANGE / LAST_ACTIVE_ADMIN / UPDATE_CONFLICT |

## 安全性・同時実行

- 公開登録はUSER・enabled=true・auth_version=0。Profileからrole/状態/versionを変更できない。
- パスワード照合後、enabled=falseなら一般的なログイン失敗401。同じ理由で既存JWTも毎回拒否する。
- 実際のrole/状態変化ごとにauth_versionを+1。再有効化・同じroleへの復帰でも旧Tokenは復活しない。
  同一値へのPATCHは冪等でversionを増やさない。再ログインで最新versionのJWTを取得する。
- 旧形式の署名済みToken（authVersionなし）はDB version=0の間だけ互換扱い。最初の変更後は無効。
- JWT署名、期限、issuer、DBのID/email/role検証は維持。Token versionを追加検証する。
- 管理変更トランザクションはREAD_COMMITTED。まずusersの最小ID行をPESSIMISTIC_WRITEでロックし、
  全管理変更をDBレベルで直列化する（JVM内ロックではないので複数インスタンスでも共通）。
  その後actor/targetをロックして再読込し、actorのenabled/role/Token versionを再確認する。
  最後に有効ADMIN数をCOUNTして更新し、commitまでロックを保持する。
- このロック基点は既存users行であり、新テーブル不要。新規登録はIDENTITYでIDが増える。
  **ユーザー物理削除APIは存在せず、このロック基点を削除しないことが前提。**
  将来の削除機能や直接SQL運用は、同じ直列化規則を含めて再設計が必要。
- 自分自身の降格/停用は409。最終有効ADMINを失う変更も409。
  相互変更が競合すると先行操作だけ成立し、後続は再認証/権限/競合エラーになる。
- Profile更新がrole/enabled/versionの古い値を上書きしないようUserはDynamicUpdateを使用する。
- ロック競合は409を返し、UIは自動再送しない。再読込して判断する。
- SQL Serverの実ロック挙動・並行リクエストは学校環境で別途確認が必要。H2並行テストと同一とは断定しない。

## 手動テスト

[admin-users.http](admin-users.http)で、既存の承認済みテストアカウントだけを使用する。
REST Clientを起動するPowerShellにJECBLOG_ADMIN_EMAIL/PASSWORD、JECBLOG_USER_EMAIL/PASSWORDを安全に設定する。
ユーザーIDは検索結果を確認して対象を選び、空のtargetUserIdへ入力する。管理者自身や実利用ユーザーを誤指定しない。

1. Guest 401、USER 403、ADMIN 200。検索・role/状態フィルタ・ページを確認。
2. 自分の詳細を確認し、自分の降格/停用が409で拒否されることを確認。
3. 承認した別テストUSERをADMINへ変更。対象の旧Tokenが401、新規ログイン後ADMINになることを確認。
4. 対象をUSERへ戻し、旧ADMIN Tokenが401になることを確認。
5. 対象を無効化し、ログインと旧JWTを両方拒否することを確認。記事/コメントは残る。
6. 有効化後も古いTokenは401、新しいログインだけ成功することを確認。
7. 2つの承認済みテストADMINで相互降格/停用の同時リクエストを行い、有効ADMINが残ることを確認。
   実データで無計画に行わず、復旧手順を事前レビューする。APIに自動昇格や復旧処理はない。
8. /admin/users、詳細画面、確認/キャンセル、通信失敗、403/404、1440/1280/768/390pxを確認する。

## ロールバック

012が失敗した場合はそのトランザクションをロールバックする。正常完了後は列/データを削除しない。
旧アプリへ単純に戻すとenabledとversionを無視して無効ユーザーが認証されるため危険。
サービスを停止し、セキュリティ機能を維持した修正版へ戻す計画を先にレビューする。
auth_versionを減らす、0へ戻す、列を削除する操作は旧Tokenを復活させ得るため行わない。

## 検証範囲

H2自動テスト、フロントbuild/単元テスト、模擬APIブラウザー回帰を実行する。
結果はPROJECT_STATUS.mdを参照。実SQL Serverの移行・API・ロックは手動確認待ち。
本段階では記事/コメント/カテゴリ/タグ管理、削除、Rankingを追加しない。commit/pushも行わない。
