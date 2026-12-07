# Admin 第4段階：記事管理

対象：10.32.97.1\SOTSU / 25jn01_G08 / dbo。学校DBへのSQL実行・接続・データ操作は行っていない。
既存の012移行とユーザー管理の実機確認は利用者から完了報告済み。

## ページとAPI

/admin/articles は全投稿者の未削除記事を表示する。公開状態で「削除済み」を選ぶと管理者削除済み記事だけを表示する（閲覧のみ。2026-12-07 追加）。/admin/articles/:id は管理専用詳細。
AdminLayout、認証、青白のCard、日付のJST表示、確認dialogを再利用する。
一般記事詳細APIを呼ばないため、管理画面閲覧でArticleViewを記録しない。
本文は既存のMarkdownContent（HTML無効・DOMPurify・コードハイライト）、画像は既存ArticleThumbnailを利用する。

| API | 入力・結果 |
| --- | --- |
| GET /api/admin/articles | q(タイトル/投稿者表示名、最大200文字)、status(DRAFT/PUBLISHED)、categoryId(正のID)、deleted(true/false、既定false)、sort(newest/oldest/updated、deleted=true のときのみ deleted も可)、page(0以上)、size(1〜100、既定10) |
| GET /api/admin/articles/{id} | 管理DTO。削除済みもIDを指定した管理詳細でのみ確認可能 |
| PATCH /api/admin/articles/{id}/status | {"status":"DRAFT"} または {"status":"PUBLISHED"}。更新後管理DTO |
| DELETE /api/admin/articles/{id} | 管理者ソフト削除。204。物理DELETEではない |

一覧：content / totalElements / totalPages / number / size。
管理DTO：id,title,content,status,author{id,displayName},category,tags,coverImageUrl,createdAt,updatedAt,adminDeletedAt。
一覧ではcontent=null、tags=[]。本文とタグは詳細で取得する。email/passwordHash/JWTは返さない。
カテゴリなしはnull。検索は空白をstrip、LIKE特殊文字をescape。大文字小文字はDBのcollationに従う。
条件はAND。newestはcreatedAt DESC,id DESC、oldestは昇順、updatedはupdatedAt DESC,id DESC。
deleted=true は admin_deleted_at が入った記事だけを返す（false は従来どおり除外）。q・categoryId・status も同じく効き、status は削除時点の公開状態。
sort=deleted は adminDeletedAt DESC,id DESC（削除が新しい順）で、deleted=true 以外では400。画面では「削除済み」選択時だけ「削除日時順」を表示する。
削除済み一覧は閲覧専用：各項目に削除日時と「削除前：公開中/下書き」を表示し、詳細へのリンクのみ。復元・再公開・再削除はできない（既存どおり409）。
DBページング・COUNT・to-one EntityGraphを使用し、ページング中のタグcollection fetchやN+1取得を避ける。
不存在categoryIdのフィルタは空結果。失敗時は0件と偽装せずエラーを表示する。

## 状態・削除・関連データ

- 公開状態はDRAFT/PUBLISHEDのまま。第三のstatusは追加しない。
- 公開停止はDRAFTへの変更。作者は通常APIの既存権限で再公開できる（投稿禁止機能ではない）。
- 管理変更はstatus/updatedAtのみ。author/content/category/tags/coverImageUrlを変更しない。
- 管理者削除はadmin_deleted_atにUTC日時を記録し、updatedAtを更新。元のstatusと内容を保持する。
  列名と管理専用APIで作者による削除と区別する。実行者IDの監査台帳は本段階では追加しない。
- 管理画面の削除は不可逆のUI操作。復元APIはない。削除済みのstatus変更・再削除は409。
- Like、Comment（返信含む）、Views、article_tagsを保持する。User/Category/Tagは削除しない。
- TOP、検索、旧一覧、MyPage、通常詳細では管理削除記事を除外する。作者自身にも404。
- Like/count/me、コメント一覧・投稿は既存ArticleServiceの可視性判定で404。
  コメント本人削除にも親記事削除済みチェックだけを追加し、保持データの変更を防ぐ。
  通常のLike/Commentの権限・軟削除ロジックは変更しない。
- 作者の通常DELETEは既存の物理削除方式を維持する。管理削除済み記事には使えない。
  003のLike/Comment/タグFKはNO ACTION、005のViews FKは既存ON DELETE CASCADE。
  管理削除は物理削除をしないので、これらのカスケードを実行しない。
- 状態変更・管理削除・作者編集/削除・閲覧記録・Like/Comment作成は同じ記事行の悲観ロックを利用する。
  作者編集にもロックを追加し、管理削除と競合して古い状態を書き戻すことを防ぐ。所有者チェック自体は不変。

## Dashboard・件数

総記事数/公開記事数/下書き記事数/最近投稿5件はadminDeletedAt IS NULLだけを対象とする。
Admin一覧、ユーザー管理の投稿数、MyPageも同じ未削除条件。公開タグ利用数も削除記事を除外。
総コメント数は従来通り保持している全コメント行（返信、コメント軟削除、管理削除記事のコメントも含む）。
管理削除後も総コメント数が減らないのはこの定義による。その他のDashboard統計は変更しない。

## 認可とエラー

既存 /api/admin/** のADMIN検証を利用。JWT/auth_version/無効化処理を変更しない。
Guest=401、USER=403、停用ADMIN=401。フロントのroleやボタン表示だけに依存しない。
ADMINも通常Article Edit APIでは他人の記事を編集できない。
400：不正なID/検索長/ページ/size/sort/status/追加JSONフィールド。
404：記事なし、一般APIでは管理削除も404。409：ARTICLE_ADMIN_DELETED、ロック競合は既存UPDATE_CONFLICT。

## 必須移行（実行していない）

**013を実行する前に新版backendを学校DBで起動しない。** User移行012は実施済みとの利用者報告。
Article Entityが新列を参照するため、未移行ならHibernate validateが起動を拒否する。updateに変えない。

1. 全アプリインスタンスを停止し、学校のバックアップ手順に従う。
2. SSMSでSOTSU / 25jn01_G08を選び、実定義を読取り確認する。

~~~sql
SELECT DB_NAME() AS database_name, SERVERPROPERTY('InstanceName') AS instance_name;
SELECT name,TYPE_NAME(user_type_id) AS type_name,scale,is_nullable FROM sys.columns
WHERE object_id=OBJECT_ID(N'dbo.jecblog_articles');
SELECT name,definition,is_disabled,is_not_trusted FROM sys.check_constraints
WHERE parent_object_id=OBJECT_ID(N'dbo.jecblog_articles');
SELECT name,OBJECT_NAME(parent_object_id) AS child_table,delete_referential_action_desc
FROM sys.foreign_keys WHERE referenced_object_id=OBJECT_ID(N'dbo.jecblog_articles');
~~~

3. [013_add_article_admin_deleted_at.sql](sql/013_add_article_admin_deleted_at.sql)をレビュー後、手動実行。
   dbo.jecblog_articles.admin_deleted_at DATETIME2(6) NULLのみ追加。既存行はNULLで内容/statusは不変。
   インスタンス/DB/テーブル/CHECK/既存列型を検査する。既存列が適合なら再追加しない。
   未知の定義は中止、失敗はトランザクションロールバック。制約を推測して削除しない。
4. 成功後、新backendをddl-auto=validateで起動。接続設定の変更不要。
5. REST Clientとブラウザーで下記を検証する。

ロールバック：移行失敗は自動rollback。成功後に列を削除したり日時をNULLに戻さない。
旧アプリは削除マーカーを無視して公開記事を再露出させるため、単純な旧版復帰は不可。
サービス停止下で削除条件を維持した修正版をレビューする。

## 手動確認

[admin-articles.http](admin-articles.http)は既存の承認済みテスト記事だけを操作する。targetArticleIdは空で、手動指定必須。

1. Guest401、USER403、ADMIN200。ADMINから他人のDRAFTを確認し、Viewsが増えないことを確認。
2. タイトル/投稿者検索、status/categoryの組合せ、最新/最古/更新順、ページ/件数を確認。公開状態「削除済み」で削除済み記事だけが表示され、削除日時順・削除日時・削除前の状態が正しいことを確認。
3. 公開→下書き→公開を確認。作者/本文が不変、Guest可視性とDashboard件数が同期することを確認。
4. 危険操作確認をキャンセルして無変更、その後レビューしたテスト記事だけを管理削除する。
5. 通常詳細/検索/Like/Commentで取得不可、DashboardとAdmin一覧から除外、関連行は保持されることを確認。
6. 削除済みの管理詳細で削除表示、再公開/再削除409。普通編集経由でも復活できないことを確認。
7. 停用ADMIN/USERの直接API操作拒否、1440/1280/768/390px、通信失敗を確認。

H2テストと模擬APIブラウザーテストは実SQL Serverの検証を代替しない。
実機のDDL・FK・ロック・LIKE照合・件数・画面は手動確認待ち。テスト結果はPROJECT_STATUS.md参照。
未実装：削除復元、削除実行者の記録（管理操作の監査一覧）。コメント・カテゴリ/タグ管理はその後の段階で実装済み。
