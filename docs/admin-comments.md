# Admin 第5段階：コメント管理

対象：10.32.97.1\SOTSU / 25jn01_G08 / dbo。
作業開始時はGit clean（HEAD add18ae）。実DB接続・SQL実行・データ変更・commit/pushは行っていない。
実列の確認は未実施。既存Entity、003建表SQL、013移行SQLと照合した。README/AGENTSの旧DB表記より現在の接続環境変数を優先する。

## 起動前の必須移行

**新しいComment Entityは admin_hidden_at を参照するため、014移行を手動適用してから新版バックエンドを起動すること。**
Hibernate ddl-auto=validate、H2テスト設定、JWT/auth_version、DB接続設定は変更しない。

1. 既存アプリ全インスタンスを停止し、学校の手順でバックアップを確保する。
2. SSMSで SOTSU / 25jn01_G08 を選ぶ。既存の012/013適用と、commentsのis_hidden BIT NOT NULL、親/記事/ユーザーFK、自己参照CHECK、記事日時索引を確認する。
3. [014_add_comment_admin_hidden_at.sql](sql/014_add_comment_admin_hidden_at.sql)をレビューして手動実行する。
   インスタンス/DB・テーブル・既存削除列・制約名と有効性を確認し、不一致なら中止する。既存制約を削除・置換しない。
   追加列は dbo.jecblog_comments.admin_hidden_at DATETIME2(6) NULL、既定値なし。
   既存レコードはNULL、既存本文/返信/FKは保持。既存列があれば型/精度/NULLを検証するため再実行可能。失敗時はロールバック。
4. 既存環境変数で新版backendを起動し、Hibernate validate成功を確認する。
5. 新版frontendとセットで手動検証する。

ロールバック：列を削除せず保持する。旧backendは管理非表示を認識せず本文を公開するため、**管理非表示データが存在する状態で旧版へ戻さない**。アプリを停止して管理者レビューを受ける。自動復旧SQLは提供しない。

## 状態と権限

| 状態 | DB条件 | 管理操作 | 一般ページ |
| --- | --- | --- | --- |
| 表示中 VISIBLE | is_hidden=false / admin_hidden_at=NULL | 非表示にする | 本文・作者を表示 |
| 非表示 HIDDEN | is_hidden=false / admin_hidden_at非NULL | 表示に戻す | 「このコメントは管理者により非表示にされています。」 |
| 削除済み DELETED | is_hidden=true（優先） | 変更不可・409 | 既存の削除済み占位 |

管理非表示はUTC時刻、管理者は他の管理者が非表示にしたコメントも復元可能。操作主体の監査履歴は本段階では未実装。
同じhidden値を再送しても200、日時は書き換えない。ユーザー削除済みはhiddenの指定値にかかわらず409。
管理APIでもユーザー削除済み本文は削除占位に置換する。管理者は記録の投稿者情報を確認できる。
一般APIは非表示/削除時に本文をそれぞれ[hidden]/[deleted]、authorをnullに置換し、hidden（作者削除）とadminHidden（管理非表示）を別々に返す。
一般UIは占位を一度だけ表示し、作者・返信/削除ボタンを表示しない。日時・id・親idを維持する。
既存の子返信は表示・操作可能。非表示/削除済みへの新規返信は404。通常の作者削除APIの権限と意味は維持し、作者が管理非表示の自分のコメントをAPIで削除した後は管理者も復元できない。
管理操作は記事行ロック後コメントを再読込みする。作者削除・返信・記事削除の同じ記事ロックと直列化し、古い削除状態で復元しない。
記事の管理削除後もAdminからコメントを確認・非表示変更できるが、一般APIは記事可視性を先に確認して404。復元しても記事を復元しない。

## API

既存 /api/admin/** ADMIN制御を再利用する。Guest401、USER403、無効化/古いauth_version401。Storageのroleのみでは認証しない。

| API | 入力/出力 |
| --- | --- |
| GET /api/admin/comments | q（本文）、author（表示名）、article（記事タイトル）、status=VISIBLE/HIDDEN/DELETED、page=0〜、size=1〜100（既定10） |
| GET /api/admin/comments/{id} | 詳細、親情報、直接の返信。replyPage=0〜、返信は20件/ページ |
| PATCH /api/admin/comments/{id}/visibility | {"hidden":true} / {"hidden":false}。管理コメントDTOを返す |

一覧：content / totalElements / totalPages / number / size。
コメントDTO：id, content, author{id,displayName,avatarUrl}, articleId, articleTitle, articleStatus, articleDeleted, parentCommentId, status, createdAt, updatedAt, adminHiddenAt。
詳細：{comment, parent, replies}。parentはトップレベルならnull、repliesはページDTO。
本文は最大2000文字。一覧画面では120文字に省略する。APIは本文を管理目的で返すがpasswordHash/email/JWTは返さない。
検索は条件間AND、各文字列最大200文字、trim、LIKE特殊文字escape、DB照合順序に従う。削除済み本文の検索は保存記録で照合するがレスポンス本文は伏せる。
DBでCOUNT・ページング。createdAt DESC,id DESC。直接の返信はcreatedAt ASC,id ASC。to-one EntityGraphで関連をまとめて取得し、collection fetchによるメモリページングを避ける。
400：不正ID/ページ/状態/JSON/hidden欠落。404：不存在コメント。409：作者削除済み。既存ApiError形式。PATCHで本文・作者・親idを変更することはできない。

## 画面

/admin/comments、/admin/comments/:id。既存AdminLayout・確認dialog・共通CSS・Axiosを再利用。
検索は送信時に実行、URL条件/ページを保持。Loading/Empty/Errorと再試行、失敗時は操作前の状態を保持する。
記事リンクは管理詳細へのリンクだけで、公開詳細を呼ばず閲覧記録を追加しない。削除記事は明記する。
直接の返信をページ表示し、詳細リンクで深い返信関係も辿れる。新しいツリー編集機能はない。

## 統計

Dashboard総コメント数の口径は変更なし：Commentの保持レコード全件。
作者削除・管理非表示・管理削除済み記事のコメントも含む。画面では「件のコメント（保持記録）」と明示。
一般コメント一覧は占位を含めた返信レコード一覧。件数の別APIは追加しない。
TOP人気順の既存30日コメント加点は、作者削除に加えて管理非表示も除外する。表示復元後は投稿日が30日以内なら再加点。閲覧/Likeの重み・期間・記事可視性は変更しない。

## 検証

自動検証はH2およびローカル模擬APIであり、実SQL Server検証ではない。
コマンド：backendで .\mvnw.cmd test、frontendで npm.cmd run build、node --test、node tests/admin-comments.browser.mjs。
既存Admin Dashboard/Users/Articles、Article Interactions、TOPのブラウザー回帰も実行する。
確認幅：1440/1280/768/390px。公開UIの管理非表示占位・作者非表示・子返信保持もテストする。
結果はPROJECT_STATUSの最新追記を参照。

手動検証：[admin-comments.http](admin-comments.http)。実在テストアカウントの認証情報は環境変数へ設定し、文書へ保存しない。
1. 014を確認/適用後、validateで起動。
2. ADMINとUSERログイン。Guest401、USER403、ADMIN200を確認。
3. テスト用公開記事、親コメント、返信を用意する。リスト検索/状態/ページ/日時を確認。
4. 管理者が親を非表示にし、一般表示で本文/作者なし・既存返信保持・新規返信404を確認。
5. 同一非表示再送200、復元200。本文/作者の一般表示が戻る。
6. 作者が削除した親を復元しようとすると409。子返信は残る。
7. 管理削除したテスト記事のコメントはAdminで記事削除済みと判別でき、一般取得/投稿は404。
8. Dashboard総コメント数が隠蔽/復元/作者削除で減らないこと、人気順では管理非表示を加点しないことを確認。
9. 無効ADMINは401、モバイルのメニュー/検索/確認dialog/返信ページングを確認。

未実装：操作監査ログ、コメント本文編集・物理削除、カテゴリ/タグ管理、独立Ranking。実SQL Serverの列/ロック/照合順序は手動確認待ち。

## 変更ファイル

- backend entity: Comment.java
- backend DTO: CommentResponse.java、AdminCommentStatus.java、AdminCommentResponse.java、AdminCommentPage.java、AdminCommentDetail.java、AdminCommentVisibilityRequest.java
- backend Controller/Service/Repository: AdminCommentController.java、AdminCommentService.java、AdminCommentRepository.java、CommentService.java、ArticleBrowseRepositoryImpl.java
- backend tests: AdminCommentIntegrationTests.java
- frontend: src/api/adminComments.js、src/views/AdminCommentsView.vue、src/views/AdminCommentDetailView.vue、src/layouts/AdminLayout.vue、src/router/index.js、src/components/ArticleComments.vue
- frontend tests: tests/admin-comments.browser.mjs、tests/admin-dashboard.browser.mjs、tests/article-interactions.browser.mjs
- docs: admin-comments.md、admin-comments.http、comments.md、PROJECT_STATUS.md、sql/014_add_comment_admin_hidden_at.sql

最終結果：backend178件成功、frontend build成功、単元10件成功、ブラウザー6スイート成功、git diff --check問題なし。
