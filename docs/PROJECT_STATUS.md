# JECBlog プロジェクト進捗・コードレビュー報告

## 最新追記：整体の仕上げ（2026年12月7日）

この追記を過去記録より優先する。開始時 HEAD 5850048（パスワード再設定、push済み・利用者が実 Gmail SMTP で確認済み）。本段階は未コミット。
全体を見直し、残っていた不足を修正し、総合確認と発表用の資料を用意した。API・DB 変更なし（移行不要）。

| 項目 | 状態 | 内容 |
| --- | --- | --- |
| 自分の記事の削除 | 実装・模擬API検証済み | 記事詳細（本人のみ）に「削除」と確認ダイアログ。削除後はマイページへ移動し完了表示。API は既存の DELETE /api/articles/{id} |
| TOP の抜粋 | 修正・模擬API検証済み | Markdown の記号がそのまま表示されていた。`src/markdownText.js` の plainExcerpt に統一 |
| 管理画面の日時 | 修正・模擬API検証済み | 9画面の toLocaleString を jstDateTime（2026/12/07 09:30、日本時間）に統一 |
| 総合確認 | **利用者が実環境で実施** | [manual-walkthrough.md](manual-walkthrough.md)（役割ごと・権限の境界・スマートフォン） |
| 検証専用API | 削除 | 本番コードの GET /api/test/protected・/api/admin/test を削除。テストは実 API（/api/users/me、/api/admin/dashboard）で同じ権限境界を確認 |
| 発表資料 | 作成済み | [defense/overview.md](defense/overview.md)（概要・構成・ER図・セキュリティ・テスト）、スライドは claude.ai の Slides で作成 |

検証結果：backend 全214件成功、frontend build成功、単元26件成功、Edgeブラウザー12スイート成功。

## 記録：パスワード再設定（メールのリンク）（2026年12月7日）

開始時 HEAD c499ee6。5850048 でコミット・push済み。利用者が実 Gmail SMTP で送信・再設定を確認済み。016 は実行済み。

| 機能 | 状態 | 内容 |
| --- | --- | --- |
| 再設定 API | 実装・H2検証済み | request（常に202）/ verify / confirm。リンクは30分・1回のみ、DB はハッシュのみ、1時間3通、設定後は全 JWT 無効化 |
| メール | 実装・模擬SMTP検証済み | spring-boot-starter-mail。MAIL_HOST 未設定時はリンクを backend ログに出力（ローカル用）。実 SMTP での送信は未確認 |
| 画面 | 実装・模擬API検証済み | /password/forgot、/password/reset、ログイン画面に導線と完了表示 |
| DB移行 | **要手動実行** | [016_add_password_reset_tokens.sql](sql/016_add_password_reset_tokens.sql)（015 も未実行なら先に実行） |

検証結果：backend 全213件成功（追加12件）、frontend build成功、単元26件成功（追加1件）、Edgeブラウザー12スイート成功（追加1件）。
詳細：[password-reset.md](password-reset.md)、[REST Client](password-reset.http)。

## 記録：画像アップロード（プロフィール画像・記事サムネイル）（2026年12月7日）

開始時 HEAD d39a68a。c499ee6 でコミット・push済み。

| 機能 | 状態 | 内容 |
| --- | --- | --- |
| 画像 API | 実装・H2検証済み | POST /api/images（ログイン必須、2MB、JPEG/PNG/GIF/WebP をシグネチャで判定、24時間30枚）、GET /api/images/{token}（Guest 可） |
| 保存先 | 利用者確認済み | DB の新表 jecblog_images（varbinary(max)） |
| URL 検証 | 実装・H2検証済み | avatarUrl / coverImageUrl は HTTP/HTTPS URL または /api/images/{32桁} のみ |
| 画面 | 実装・模擬API検証済み | プロフィール編集・記事編集に「画像をアップロード」。従来の URL 入力も可 |
| DB移行 | **要手動実行** | [015_add_images.sql](sql/015_add_images.sql)。未実行のまま新 backend を起動すると validate で失敗する |

検証結果：backend 全201件成功（追加6件）、frontend build成功、単元25件成功（追加1件）、Edgeブラウザー11スイート成功。
詳細：[images.md](images.md)、[REST Client](images.http)。

## 記録：レスポンシブ調整・日付表示の統一（2026年12月7日）

開始時 HEAD a58f421。d39a68a でコミット・push済み。フロントエンドのみ、API・DB変更なし。
Edge の端末エミュレーション（320/340/360/375/390/768px、mobile）で全画面を確認し、以下を修正した。

| 問題 | 修正 |
| --- | --- |
| ログイン時ヘッダーの4ボタンが320〜360pxで画面幅を超え、ページ全体が横にずれる | ≤420px でボタンを均等4列・アイコン上／文字下に変更 |
| 記事本文の表が狭い画面で列が潰れる | セル最小幅 7em、表は横スクロール |
| 記事編集の「入力/プレビュー」タブが320pxで折り返す、下部バーがはみ出す | タブ折り返し禁止、ツールバーを折り返し可に |
| 11px の小さい文字（メタ情報・編集状態など） | 狭い画面で 12px に |
| 並び替え・404の戻るリンク・タグなどのタップ領域が小さい | ラベル/リンクを 36〜44px 以上に |
| 日付表示がバラバラ（記事詳細・コメントは生の UTC 文字列、TOPは UTC 日付、マイページは秒付き） | `src/dateFormat.js`（jstDate / jstDateTime）に統一し、すべて日本時間で表示 |

検証結果：frontend build成功、単元24件成功、Edgeブラウザー11スイート成功。再監査で横はみ出し0件・JSエラー0件。

## 記録：記事管理の「削除済み」一覧（2026年12月7日）

開始時 HEAD 8ddb96e（カテゴリ削除、push済み）。a58f421 でコミット・push済み。
管理者削除はソフト削除（行・関連データを保持）だが、従来は管理画面の一覧に出ず、IDを知らないと確認できなかった。

| 機能 | 状態 | 内容 |
| --- | --- | --- |
| 一覧API | 実装・H2検証済み | GET /api/admin/articles?deleted=true で管理者削除済み記事のみ。q/categoryId/status と組合せ可。sort=deleted（削除が新しい順）は deleted=true のみ |
| 画面 | 実装・模擬API検証済み | 公開状態の選択肢に「削除済み」、選択時のみ「削除日時順」。削除日時・削除前の状態を表示。閲覧のみ（復元なし） |
| 既存の一覧・Dashboard | 変更なし | 通常一覧は従来どおり削除済みを除外 |
| DB移行 | 不要 | 既存の admin_deleted_at を使用 |

検証結果：backend 全195件成功（追加1件）、frontend build成功、単元22件成功（追加3件）、Edgeブラウザー11スイート成功。
詳細：[admin-articles.md](admin-articles.md)、[REST Client](admin-articles.http)。

## 最新追記：カテゴリ削除（記事は「その他」へ移動）（2026年12月3日）

この追記を過去記録より優先する。開始時 HEAD d0a410c（Ranking・README更新、push済み。Ranking は利用者が確認済み）。本段階は未コミット。
利用者の要望で、第6段階の「カテゴリは削除しない」を変更した。8ddb96e としてコミット・push済み。

| 機能 | 状態 | 内容 |
| --- | --- | --- |
| カテゴリ削除 API | 実装・H2検証済み | DELETE /api/admin/categories/{id} → 204。管理者削除済みを含む全記事を「その他」へ移動してから削除。記事の updated_at・タグは不変 |
| 「その他」 | 実装・H2検証済み | 名前で識別。移動する記事があり存在しなければ slug other で自動作成。削除・改名は 409 CATEGORY_PROTECTED |
| 同時実行 | H2並行テスト済み | 記事保存もカテゴリ行をロック。ロック順「記事→カテゴリ→タグ」で統一し、編集中の記事との間でデッドロックしない（逆順で再現を確認） |
| 管理画面 | 実装・模擬API検証済み | カテゴリ編集画面に削除（移動先を明記した確認ダイアログ）、「その他」は読み取り専用名・削除なし・一覧バッジ |
| DB移行 | 不要 | 既存列・外部キーのみ使用 |
| 実SQL Server | 未検証 | admin-classifications.http（テスト用カテゴリのみ）と画面操作の確認が必要 |

検証結果：backend 全194件成功（追加5件）、frontend build成功、単元19件成功（追加1件）、Edgeブラウザー11スイート成功。
詳細：[admin-classifications.md](admin-classifications.md)、[REST Client](admin-classifications.http)。

## 最新追記：人気記事ランキング（2026年12月3日）

この追記を過去記録より優先する。開始時 HEAD 5913cf0（Admin 第6段階、利用者が実SQL Serverで確認済み・push済み）。本段階は未コミット。
AGENTS の開発順 12（Admin）は完了。本段階は 13（Ranking）。833192e としてコミット・push済み、利用者が実SQL Serverで確認済み。

| 機能 | 状態 | 内容 |
| --- | --- | --- |
| ランキング API | 実装・H2検証済み | GET /api/articles/ranking?period=week\|month\|all（Guest可）。上位10件、スコア0除外、下書き・管理者削除記事除外 |
| スコア式 | TOP人気順と共通化 | 閲覧×1＋いいね×3＋コメント×5、イベント時刻で期間判定。TOP人気順の既存テスト全件成功 |
| ランキング画面 | 実装・模擬API検証済み | /ranking、週間/月間/全期間タブ（URL同期）、ヘッダーに全員向けリンク |
| DB移行 | 不要 | 既存表の読み取りのみ |
| 実SQL Server | 未検証 | 新版backend起動と ranking.http による手動確認が必要 |

検証結果：backend 全189件成功（追加4件）、frontend build成功、単元18件成功（追加4件）、Edgeブラウザー11スイート成功（Ranking新規）。1440/1280/768/390pxで横溢れなし。
詳細：[ranking.md](ranking.md)、[REST Client](ranking.http)。
同時に README・AGENTS の旧DB表記（Web / 25jn0135）を SOTSU / 25jn01_G08 に更新し、README を現状（validate運用、実装済み機能、テスト手順）に合わせた。HANDOFF.md は削除（未追跡ファイル）。
未実装：管理操作監査ログ、作者/カテゴリ別ランキング、Refresh Token、パスワード再設定、画像アップロード。

## 最新追記：Admin 第6段階・カテゴリ/タグ管理（2026年12月3日）

開始時Git clean、HEAD be694f2。5913cf0 としてコミット・push済み。利用者が実SQL Serverで admin-classifications.http と画面操作を確認済み（2026年12月3日）。
第5段階（014移行・コメント管理）は利用者が実SQL Serverで確認済み。対象DBは SOTSU / 25jn01_G08 / dbo。

| 機能 | 状態 | 内容 |
| --- | --- | --- |
| カテゴリ一覧/作成/編集 | 実装・H2/模擬API検証済み | 名前・slug検索、DBページング、記事数、名前/slug/説明の編集。削除は提供しない（利用者決定） |
| タグ一覧/作成/編集/削除 | 実装・H2/模擬API検証済み | 削除は管理削除済み記事を含む全関連を外してから削除。記事本体・updated_atは不変 |
| 重複・入力検証 | 自動検証済み | 名前はNFKC＋大文字小文字無視（既存タグ作成と同規則）、slug形式、409は項目別コード |
| 同時実行 | H2並行テスト済み | タグ削除と記事保存が同じタグ行ロックを取得。ArticleServiceのタグ取得をロック付きに変更 |
| DB移行 | 不要 | 既存列・制約のみ使用 |
| 実SQL Server | 利用者確認済み | admin-classifications.http と画面操作 |

検証結果：backend全185件成功（追加7件）、frontend build成功、単元14件成功（追加4件）。
ローカル模擬APIによるEdgeブラウザー10スイート成功（Admin Categories/Tags 新規、Dashboardはメニュー変更に合わせ更新）。1440/1280/768/390pxで横溢れなし。
詳細：[admin-classifications.md](admin-classifications.md)、[REST Client](admin-classifications.http)。
未実装：カテゴリ削除・統合、タグ統合、管理操作監査ログ、独立Ranking。

## 最新追記：Admin 第5段階・コメント管理（2026年11月30日）

この追記を過去記録より優先する。開始時Git clean、HEAD add18ae（第4段階のコードを含む）。本段階は未コミット。
対象DBは10.32.97.1\SOTSU / 25jn01_G08 / dbo。実SQL Serverへの接続・DDL・データ操作は一切未実施。

| 機能 | 状態 | 内容 |
| --- | --- | --- |
| コメント管理一覧/詳細 | 実装・自動検証済み | 内容/投稿者/記事検索、3状態、DBページング、親/直接返信、削除記事の識別 |
| 管理非表示/復元 | 実装・H2検証済み | 独立admin_hidden_at、本文と返信保持、冪等200、作者削除は409 |
| 一般コメント表示 | 回帰検証済み | 管理非表示は本文/作者を返さず専用占位、返信保持、新規返信404 |
| Dashboard | 口径維持 | 総コメント数は作者削除/管理非表示/削除記事を含む保持レコード全件 |
| TOP人気順 | 非表示除外を追加 | 管理非表示は既存30日コメント加点から除外。閲覧/Like・重みは不変 |
| DB移行014 | スクリプトのみ作成 | admin_hidden_at DATETIME2(6) NULL。手動適用前に新版backendを学校DBで起動しない |
| 実SQL Server | 未検証 | 列/制約・ロック・照合順序・validate起動と操作の手動確認が必要 |

検証結果：backend全178件成功（追加8件）、frontend npm.cmd run build成功、既存単元10件成功。
ローカル模擬APIによるEdgeブラウザー6スイート成功：Admin Comments / Dashboard / Users / Articles、Article Interactions、TOP。
管理コメント一覧/詳細は1440・1280・768・390pxの横溢れなし。390pxスクリーンショットを目視確認。
公開UIの管理非表示占位、作者/操作の非表示、子返信保持も追加検証。実DBテストとは区別する。
JWT/auth_version、Article管理削除、接続設定、ddl-auto=validate、Dashboard口径は変更なし。

詳細：[admin-comments.md](admin-comments.md)、[REST Client](admin-comments.http)、[014移行](sql/014_add_comment_admin_hidden_at.sql)。
未実装：カテゴリ/タグ管理、管理操作監査ログ、独立Ranking。次は本段階の移行レビューと実機確認を先に行う。


## 最新追記：Admin 第4段階（2026年11月30日）

過去の記録より本追記を優先する。第3段階は325bf26に保存済み、012移行/実SQL Server操作は利用者が確認済み。
作業開始時のGitはclean。本段階は未コミット、学校DBへのSQL実行はなし。

| 機能 | 状態 | 内容 |
| --- | --- | --- |
| 管理記事一覧/詳細 | 実装・H2/模擬API検証済み | 全投稿者の公開/下書き、検索、状態/カテゴリ、DBページング/並び替え、安全Markdown。閲覧記録なし |
| 公開停止/再公開 | 実装・自動検証済み | ADMIN専用PATCH、DRAFT/PUBLISHED維持、作者/本文は不変 |
| 管理削除 | 実装・自動検証済み | admin_deleted_at UTCによる軟削除、関連行保持、公開アクセス不可、再公開409 |
| 統計整合性 | 自動検証済み | Dashboard記事数/最近投稿、Admin一覧/投稿数、MyPage/検索/タグ利用数は管理削除を除外 |
| DB移行 | 未実行 | 013、DATETIME2(6) NULL。新backend起動前に手動適用必須 |
| 実SQL Server | 手動確認待ち | 実列/FK/ロック/照合/画面・統計を確認すること |

backend全170件成功（追加7件）。frontend build、単元10件、Admin記事/Dashboard/ユーザー、TOP、Editor、Interactions、site-uiブラウザー回帰成功。
ブラウザーは模擬API。1440/1280/768/390pxで横溢れなし、スクリーンショットも確認。
JWT/auth_version/接続設定/ddl-auto=validate/普通記事所有者ルールは維持。
CommentServiceの変更は管理削除済み記事のコメント変更を止める親可視性チェックのみ。
既存作者削除は物理削除のまま。管理削除は別列・別APIで区別する。関連Like/Comment/Viewsは保持。
Dashboard総コメント数は保持行全件を数えるため管理削除では減らない。

手順：[admin-articles.md](admin-articles.md)、[REST Client](admin-articles.http)、[013移行](sql/013_add_article_admin_deleted_at.sql)。
未実装：削除復元、管理操作監査一覧、コメント/Category/Tag管理。commit/pushなし。


## 最新追記：Admin 第3段階（2026年11月26日）

この追記を過去の記録より優先する。第2段階Dashboardは利用者により実SQL Serverで確認済み。
第1・第2段階は 37711d7 に保存済み。本段階は未コミット。

| 対象 | 状態 | 内容 |
| --- | --- | --- |
| ユーザー一覧・詳細 | 実装・模擬API検証済み | /admin/users、/admin/users/:id、検索/role/状態フィルタ・DBページング・投稿数 |
| role変更・有効/無効 | H2・模擬API検証済み | ADMIN限定PATCH、確認dialog、自分の降格/無効化禁止、最後の有効ADMIN保護 |
| 同時実行保護 | H2並行テスト済み | 共通行の悲観ロック、READ_COMMITTED、ロック後actor/version再確認。実SQL Server検証待ち |
| 認証失効 | 自動検証済み | enabledとauth_version。停用中はログイン/旧JWT不可。再有効化後も旧Token不可 |
| DB移行 | スクリプトのみ準備済み・未実行 | 012、enabled BIT / auth_version BIGINT。旧データ維持。新コード起動前に手動移行必須 |
| Dashboard集計 | 維持 | totalUsersは有効/無効の全ユーザー。統計ルール変更なし |
| 管理者による記事/コメント/分類/タグ操作 | 未実装 | 今回の対象外 |

最終検証：backend 163件成功（追加11件、失敗0・エラー0）。frontend build成功、単元10件成功。
Admin Users、Admin Dashboard、site-uiブラウザーテスト成功。1440/1280/768/390pxで横溢れなし、スクリーンショット確認済み。
ブラウザーテストは模擬API、後端は隔離H2。学校SQL ServerのDDL/API/ロックは未検証・未実行。
前回のusage limitで未保存だったテストと文書を補完し、既存実装を継続した。
接続設定・ddl-auto=validate・学校データは変更していない。commit/pushなし。

**注意：012を手動レビュー・実行するまで新版バックエンドを学校DBで起動しない。**
手順・安全前提・ロールバック：[admin-users.md](admin-users.md)。[REST Client](admin-users.http)。
移行：[012_add_user_account_status.sql](sql/012_add_user_account_status.sql)。
変更したファイル一覧は本タスクのGit差分に記録される。



## 最新追記：Admin 第2段階（2026年11月26日）

本追記を以前の記録より優先する。第1段階の実SQL Server移行・ADMIN認可は利用者が成功確認済み。

| 対象 | 状態 | 内容 |
| --- | --- | --- |
| AdminLayout / Dashboard | 実装・模擬API検証済み | /admin、MyPage入口、モバイル開閉ナビ、準備中の管理メニュー |
| Dashboard API | H2自動検証済み | ADMIN限定 /api/admin/dashboard。7つのDB COUNT、直近記事/ユーザー各5件、DTO投影 |
| 権限・エラー状態 | 自動検証済み | Guest 401/ログイン、USER 403、ADMIN 200、DBロール再確認、Loading/Empty/401/403/500/ネットワーク |
| 既存機能 | 回帰検証済み | JWT認可機構・記事所有者制限・通常ユーザーAPIの変更なし |
| 実SQL Server Dashboard | 手動確認待ち | DB構造・接続設定の変更なし。DDL/データ操作なし |
| 管理操作・7日間グラフ | 未実装 | 第3段階以降に別途検討 |

後端152件成功（Dashboard新規5件）。前端build・10単元テスト・6ブラウザースイート成功。
ブラウザーテストは模擬APIであり、実SQL ServerのDashboard検証を意味しない。
仕様・件数の口径・手順：[admin-dashboard.md](admin-dashboard.md)、[REST Client](admin-dashboard.http)。
コメント総数は返信と軟削除記録を含む。日時は保存UTC、画面JST。commit/pushは行っていない。


## 最新追記：Admin 第1段階（2026年11月26日）

以下の第1〜10節は11月9日時点の履歴であり、最新の実装状態はこの追記を優先する。
直前の通常ユーザー機能/UIは 95b5537、5601f10 まで保存済み。本段階は未コミット。

| 対象 | 状態 | 内容 |
| --- | --- | --- |
| ADMINロール・管理API認可 | 実装済み・H2自動検証 | Role=USER/ADMIN、/api/admin/** は hasRole(ADMIN)。Guest 401 / USER 403 / ADMIN 200 |
| 管理者検証API | 実装済み | GET /api/admin/test → admin authenticated |
| JWTとDBロール整合性 | 実装済み・H2自動検証 | 署名/期限/issuer検証後、毎回DBのID/email/roleと照合。変更・削除後の旧Tokenは401、再ログインが必要 |
| 公開APIの提権防止 | 自動検証済み | 登録はUSER固定、Profileでrole変更不可。ADMINにも他人の記事所有者ルールを適用 |
| USER既存機能 | 回帰検証済み | Tag作成、記事、Like、Commentなどの既存テストを維持 |
| SQL Server実機 | 未検証・手動レビュー待ち | SOTSU / 25jn01_G08。010/011はファイル生成のみ。実制約名・定義は未照合 |
| Dashboard / ユーザー・記事・コメント・分類管理 | 未実装 | 本段階では実装しない。管理UIなし |
| enabled / アカウント停用 | 未実装 | 現Userモデルに該当列・仕組みなし。既存アカウント削除時の認証失効のみ検証 |

手順：[Admin基礎](admin-foundation.md)、[REST Client](admin-foundation.http)。
制約拡張：[010](sql/010_enable_admin_role.sql)。承認した既存1ユーザーのみの昇格/降格：[011](sql/011_set_user_role_review.sql)。
アプリのDB接続情報・ddl-auto=validate・H2 test設定・前端は変更していない。
追加のDB参照はBearer認証ごとに1回。roleの再変更後まで含む個別Tokenブラックリスト機構は未実装。

テスト結果：2026年11月26日、mvnw.cmd test は147件成功（失敗0・エラー0・スキップ0）。追加AdminSecurityIntegrationTestsは13件。H2のみで検証し、SQL Serverへの接続・SQL実行はしていない。前端変更なしのため本段階のfrontend buildは再実行していない。


調査日：2026年11月9日（日本時間）
対象：現在の作業ツリー。ブランチ main、HEAD `2ff9ea0`。
本書は2026年10月22日の旧スナップショットを更新したもの。

## 1. プロジェクト概要と調査範囲

JECBlogはVue 3 / Vite / Vue Router / Pinia / Axiosと、Java 17以上 / Spring Boot 3.5.16 /
Spring Data JPA / Spring Security / JWTを使用する技術ブログ。通常DBはMicrosoft SQL Server、
テストDBは隔離されたH2。Controller → Service → Repository、APIはDTOを使用する。

AGENTS.md、README.md、旧PROJECT_STATUS.md、frontend/src、backend/src、docsの機能説明、
REST Client、SQLファイル・設計資料一覧と実コードを照合した。
設計図に画面が存在することだけで実装済みとは判定しない。

本調査で変更した管理対象ファイルは **docs/PROJECT_STATUS.mdのみ**。
業務コード・設定・SQL・依存関係を変更せず、学校DBへの接続・DDL・移行・DROP・DELETEを実行していない。
テストではH2内にテスト用スキーマとデータを作成・破棄している。Git commit / push / fetchは実行していない。

## 2. 判定基準と現在地

| 判定 | 意味 |
| --- | --- |
| 完了（自動検証） | 対象の実コードがあり、今回の関連自動テストが成功。SQL Server実機検証の完了は意味しない |
| 実装済み・実機未検証 | API接続コード等は存在するが、本調査で実DBとの画面操作までは確認していない |
| 一部実装 | 必要な機能の一部のみ存在 |
| 未実装 | 対応する実コード・ルート・APIがない |

**バックエンドは登録・認証・記事・分類・検索・プロフィール・いいね・コメント・閲覧記録・TOP人気順まで実装。
フロントエンドはTOP、ログイン、MyPage、プロフィール編集、簡易詳細／編集まで。
登録画面、記事作成画面、Markdown表示・プレビュー、交流UI、管理画面が残っている。**

## 3. Gitの状態

実行：`git status`、`git log -10 --oneline`、`git diff`、
`git diff --cached --stat`、`git ls-files`、HEADの変更内容確認。

- ブランチ：main。ローカルの追跡情報ではorigin/mainと同じHEAD。fetch未実行のためリモート最新状態は未確認。
- 調査開始時：追跡ファイル変更13件、未追跡ファイル35件（ディレクトリを展開した数）、ステージ済み変更なし。
- 本報告更新後は追跡ファイル変更が1件増える。
- 最近の履歴は全8件：

| コミット | 内容 |
| --- | --- |
| 2ff9ea0 | feat: add article likes and comment threads with safe REST examples |
| 77dcc8d | feat: add profile and mypage |
| 8d8d794 | feat: implement article CRUD |
| ccdd7a0 | feat: complete authentication flow |
| 3a6f2f0 | feat: implement user registration |
| ba97436 | docs: update project for SQL Server |
| 2745c90 | docs: add development rules for Codex |
| d8d49cb | chore: initialize JECBlog repository |

### 重要な未コミット内容

| 対象 | Git上の状態 | 影響 |
| --- | --- | --- |
| Like / Comment / Reply本体、関連テスト | 2ff9ea0でコミット済み | 旧報告の「未コミット」は現在は誤り |
| TOP画面、Header、公開詳細ルート、Axios拡張 | 既存ファイル変更＋新規ファイル未追跡 | HEADだけでは現在のTOPを再現できない |
| ArticleBrowseRepository / Impl | 未追跡 | 変更済みArticleRepositoryが依存。新規ファイルを落とすとビルドできない |
| ArticleView Entity / Repository | 未追跡 | 変更済みArticleServiceが依存 |
| TopPageIntegrationTests | 未追跡 | 組合せ検索・人気順・閲覧の検証がHEADにない |
| application.yml | update → validateが未コミット | 作業ツリーとHEADでDDLの挙動が違う |
| 新DB初期化・閲覧表SQLと検証資料、TOP資料 | 未追跡 | DB導入・手動確認手順も保存対象 |
| docs/design/ | 18ファイル未追跡 | wireframeとPNG資料 |
| docs/registration.md | 既存サンプル変更 | 機能コード変更とは別に内容確認が必要 |

追跡ファイル変更（調査開始時、backendのJava基準は backend/src/main/java/jp/ac/jec/jecblog/）：

- controller/ArticleController.java、controller/TagController.java
- repository/ArticleRepository.java、repository/TagRepository.java
- service/ArticleService.java、service/TagService.java
- backend/src/main/resources/application.yml
- docs/registration.md
- frontend/src/App.vue、frontend/src/api/article.js、frontend/src/router/index.js
- frontend/src/views/HomeView.vue、frontend/src/views/MyArticleView.vue

未追跡のコード／テスト：

- backend/src/main/java/jp/ac/jec/jecblog/entity/ArticleView.java
- backend/src/main/java/jp/ac/jec/jecblog/repository/ArticleBrowseRepository.java
- backend/src/main/java/jp/ac/jec/jecblog/repository/ArticleBrowseRepositoryImpl.java
- backend/src/main/java/jp/ac/jec/jecblog/repository/ArticleViewRepository.java
- backend/src/test/java/jp/ac/jec/jecblog/TopPageIntegrationTests.java
- frontend/src/api/classification.js、frontend/src/topPageState.js、frontend/src/topPageState.test.js
- frontend/tests/top-page.browser.mjs

未追跡の資料：docs/SQLSERVER_INITIALIZATION.md、docs/article-views-verification.http、
docs/top-page.http、docs/top-page.md、docs/sql/003～006、docs/design/配下18ファイル。

## 4. バックエンド機能一覧

| 機能 | 判定 | 実コード・挙動／検証根拠 |
| --- | --- | --- |
| ユーザー登録 | 完了（自動検証） | AuthController→UserService、BCrypt、email一意、Validation、409。RegistrationIntegrationTests / UserServiceTests |
| ログイン / JWT | 完了（自動検証） | AuthService / JwtService / JwtConfig、HS256、署名・期限・issuer・claim検証、Bearer、401/403。LoginIntegrationTests / JwtConfigTests |
| Article CRUD | 完了（自動検証） | ArticleController / Service / Repository。DTO、投稿者はJWT、更新削除は本人のみ、Guest草稿404。ArticleIntegrationTests |
| Category + Tag | 完了（参照・関連付け） | GET一覧・詳細、name/slug一意、記事categoryId/tagIds。管理APIは未実装。ClassificationIntegrationTests |
| キーワード検索 | 完了（自動検証） | title/content、trim、LIKE文字エスケープ、ページング。従来検索は公開＋本人草稿。ArticleSearchIntegrationTests |
| TOP組合せ検索 | 完了（自動検証） | publicOnly=true、category単一、複数tagはAND、qとAND、DB側総数・ページング。TopPageIntegrationTests |
| Like / 取消 | 完了（自動検証） | 複合PK(user_id,article_id)、冪等POST/DELETE、匿名count、記事ロック。LikeIntegrationTests |
| Comment / Reply | 完了（自動検証） | 同一記事の親コメント、本人のみ削除、is_hiddenで軟削除、[deleted]と返信保持、扁平DTO。CommentIntegrationTests |
| Profile / MyPage | 完了（自動検証） | GET/PUT /users/me、JWT本人、displayName/bio/avatarUrl更新、本人記事分页。ProfileIntegrationTests |
| 閲覧記録 | 完了（自動検証）、SQL Server未確認 | ArticleView / Repository、ArticleService.getAndRecordView。公開詳細1回で1イベント、草稿・一覧・内部可視性確認は非記録。TOPテスト |
| 人気順 | 完了（TOPの範囲・自動検証） | 直近30日の閲覧×1＋いいね×3＋コメント×5。API毎集計、全一致記事をページング。TOPテスト |
| Admin / Dashboard | 未実装 | RoleはUSERのみ。Adminルート・集計・管理サービスなし |
| ユーザー／全記事／全コメント管理 | 未実装 | 本人用操作は存在するが、管理者操作はない |
| Category / Tag管理 | 未実装 | GET以外はSecurityで拒否。追加・更新・削除APIなし |
| 独立Ranking機能 | 一部実装 | TOPの総合点計算は存在。独立ランキングAPI・上位10件画面・定期ランキング保存はない |

人気順の仕様：UTC現在時刻から30日前までのイベント（両端含む）。記事作成日は期間で絞らない。
いいねは取消後の行が残らないため対象外、コメントはhidden=false（返信含む）。
未来時刻のイベントは除外。同点はcreatedAt DESC、id DESC。
サブクエリを分け、結合による件数の掛け算を避ける。上位10件固定ではなく全件ページング。

閲覧はユニーク訪問者数ではない。公開詳細GETを繰り返すと毎回増え、公開記事の編集画面初期ロードも同じGETのため記録される。
本段階では不正アクセス除外、イベント保持期限、定期削除は実装していない。

## 5. フロントエンド画面一覧

本番用コードは共通Axios（baseURL=/api）で実APIを呼ぶ。fixtureはブラウザーテスト専用。
Vite proxyはlocalhost:8080、watch.usePolling=trueを維持。

| ページ／機能 | ルート・ファイル | 判定・実API接続 |
| --- | --- | --- |
| TOP / 記事一覧 | /、HomeView.vue、App.vue | 実装済み・実機未検証。search?publicOnly=true、categories、tags?sort=usage。カード、総数、ページング、エラー／空状態、レスポンシブ |
| Category / Tag絞込み | TOP内 | 実装済み。APIから取得、単一カテゴリ＋複数タグAND、タグ検索パネル、個別解除・全解除 |
| 検索・新着／人気順 | TOP内、topPageState.js | 実装済み。タイトル／本文、組合せ、URL保持、条件変更で0ページ。URLテスト5件成功 |
| 記事詳細 | /articles/:id、MyArticleView.vue | 一部実装。Guestから実GET可。Markdownはpreで原文表示、交流UIなし |
| ログイン | /login、LoginView.vue | 実装済み・実機未検証。POST auth/login、Pinia、sessionStorage、戻り先遷移 |
| 新規登録 | ルートなし | 未実装。Headerのボタンは準備中通知のみ。登録API自体は存在 |
| 記事作成 | ルートなし | 未実装。記事を書くボタンは準備中通知のみ |
| 記事編集 | /articles/:id/edit、MyArticleView.vue | 一部実装。GET/PUT、本人制限、タイトル／本文／status編集。Category/Tagの選択UIなし、既存値を保持。Markdownプレビューなし |
| MyPage | /mypage、MyPageView.vue | 実装済み・実機未検証。プロフィール＋自分の公開記事／草稿、ページング、詳細／編集リンク |
| Profile Edit | /profile/edit、ProfileEditView.vue | 実装済み・実機未検証。GET/PUT users/me、保存後store更新。画像アップロードではなくURL入力 |
| Like / Comment / Reply UI | 対応ファイルなし | 未実装。APIはあるがボタン・コメント入力・返信スレッドはない |
| Adminページ | ルートなし | 未実装。設計画像はあるがVue画面なし |
| 独立Rankingページ | ルートなし | 未実装。TOP人気順のみ |

TOPのサムネイルは占位表示（EntityにカバーURLなし）。日付はpublishedAtではなくcreatedAt。
TOPは日本語、既存ログイン・MyPage・編集の多くは中国語のため表記統一は未完了。

今回buildとURL状態テストを実行。既存のEdge fixture smoke testファイルはあるが本調査では再実行しない。
2026年10月22日のブラウザーテスト成功記録はdocs/top-page.mdにあるが、
今回の実SQL ServerとのE2E検証済みという意味ではない。

## 6. データベースの状態

### 接続先の確認結果

2026年11月9日、利用者が正しい接続先を確認した。以前のOTSU表記は誤記。

- Server：`10.32.97.1\SOTSU`
- Database：`25jn01_G08`
- Username：`25jn01_G08`
- Schema：`dbo`
- application.ymlは `${DB_URL}` / `${DB_USERNAME}` / `${DB_PASSWORD}` を参照する。正しい接続設定は変更していない。
- 通常環境はddl-auto=validate。H2 testのみcreate-drop。
- SQLSERVER_INITIALIZATION.mdとSQL 004の誤記をSOTSUに修正した。SQLは実行していない。
- 調査時のツールプロセスにはDB環境変数がなく、実SQL Server接続・スキーマ一致は未検証。
- パスワードは表示・記録しない。既存表・データの変更、建表SQLの再実行は行わない。
- README・AGENTSのWeb / 25jn0135表記は旧情報。今回の限定範囲では変更していない。

### Entity / Repository / テーブルの対応

全表dbo、jecblog_接頭辞。下表はコード上の対応であり、実テーブル存在確認ではない。

| テーブル | マッピング | 関係／制約 |
| --- | --- | --- |
| jecblog_users | User / UserRepository | IDENTITY、email一意、BCrypt hash、role=USER、bio/avatarUrl |
| jecblog_articles | Article / ArticleRepository＋Browse fragment | IDENTITY、author必須、category任意、DRAFT/PUBLISHED |
| jecblog_categories | Category / CategoryRepository | name・slug一意 |
| jecblog_tags | Tag / TagRepository | name・slug一意、公開記事使用頻度クエリ |
| jecblog_article_tags | Article.tags JoinTable | article/tag多対多、組合せ一意 |
| jecblog_likes | Like / LikeId / LikeRepository | user_id＋article_id複合PK、created_at |
| jecblog_comments | Comment / CommentRepository | 記事・作者FK、nullable親コメント自己FK、is_hidden、自己参照禁止check |
| jecblog_article_views | ArticleView / ArticleViewRepository | IDENTITY、article FK、created_at、(article_id,created_at)索引、記事削除時CASCADE |

ユーザーは前回、閲覧表作成済みと報告しているが、本調査で実SQL Serverの表・索引・FKは未検証。
docs/sql/006_verify_article_views.sqlは既存の読取り専用確認用資料。本調査では実行していない。

## 7. 今回のテスト・ビルド結果

| コマンド／対象 | 結果 |
| --- | --- |
| backend: .\\mvnw.cmd -B -ntp test | BUILD SUCCESS、121 tests、Failures 0、Errors 0、Skipped 0 |
| frontend: npm.cmd run build | 成功、Vite 8.3.1、105 modules |
| frontend: node --test src/topPageState.test.js | 5件成功 |
| SQL Server接続・スキーマvalidate・実データ検索 | 未検証（環境変数なし） |
| ブラウザーE2E / fixture smoke | 本調査では未実施 |

npm.cmdはZ:\\tools\\nodejsを利用。ツール不足による前端未検証には該当しない。
backendログ：target/status-review-tests.log（Git対象外）。

| テストスイート | 件数 |
| --- | --- |
| ArticleIntegrationTests | 16 |
| ArticleSearchIntegrationTests | 7 |
| ClassificationIntegrationTests | 7 |
| CommentIntegrationTests | 11 |
| JwtConfigTests | 3 |
| GlobalExceptionHandlerTests | 1 |
| JecBlogApplicationTests | 1 |
| LikeIntegrationTests | 10 |
| LoginIntegrationTests | 19 |
| ProfileIntegrationTests | 7 |
| RegistrationIntegrationTests | 18 |
| TopPageIntegrationTests | 18 |
| UserServiceTests | 3 |

TOPテストは草稿非表示、複数タグAND、総数・ページング、人気順の重み、
30日境界、未来イベント除外、古い記事の最近の活動、閲覧記録／非記録などを含む。
H2成功はSQL Serverの照合順序、ロック、実行計画、実FK設定の保証ではない。

## 8. 見つかった問題・検証不足

| 優先度 | 内容 | 判断／対応候補 |
| --- | --- | --- |
| 高 | TOP・閲覧・人気順を含む重要コードと資料が未コミット | 保存漏れで再現不能になる。レビュー後、ユーザー判断でまとめてコミットする |
| 高 | 実SQL Serverの接続・validateは本調査では未検証 | 正式接続先は利用者確認済みのSOTSU / 25jn01_G08。README・AGENTSの旧情報は別途更新が必要 |
| 高 | READMEの骨架首页・後端不要・ddl-auto=update説明が現状と不一致 | 実際のTOPはAPI依存、設定はvalidate。本タスクでは報告のみ、README等は変更していない |
| 中 | 登録／作成ボタンは準備中 | ユーザーは画面からアカウント作成・投稿を完結できない |
| 中 | 記事詳細がMarkdown原文、編集の分類選択とプレビューがない | コア投稿／閲覧体験が未完成 |
| 中 | SQL Serverの今回E2Eなし | 人気順SQL、閲覧挿入、FK、権限、collationを実機で未検証 |
| 中 | 人気順は相関集計、閲覧イベントを無期限蓄積 | データ量増加時の性能・保持方針は未評価。現時点の障害とは断定しない |
| 中 | 閲覧は詳細GET回数、再読込み・編集初期ロードも加算 | 訪問者数とは異なる。UI/API仕様として説明する |
| 低 | MyPage空記事でも「第1頁 / 共0頁」の式 | 空表示の整合性改善候補 |
| 低 | 言語・UI表記が混在、画像は占位 | 一般向け画面完成後に統一 |

今回のテスト・build失敗はない。上記は実コードの不足・文書不整合・未検証事項であり、
本調査では修正・新機能実装を行っていない。

## 9. 次に実装すべき機能（優先順位）

| 順位 | 次の作業 | 完了の目安 |
| --- | --- | --- |
| 0 | 開発状態の保存と接続先整理 | 未コミット差分のレビュー・ユーザー判断での保存、SOTSU確認済み、既存DBでvalidateと基本API確認 |
| 1 | 記事作成画面＋既存編集の完成 | Markdown入力・プレビュー、Category/Tag選択、草稿保存／公開。最も推奨する次の機能 |
| 2 | 新規登録画面 | 登録APIと接続、Validation・重複エラー、ログインへの導線 |
| 3 | 記事詳細のMarkdown表示とLike / Comment / Reply UI | 既存APIを活かして閲覧・交流を画面で完結 |
| 4 | MyPage等の表示統一と実機回帰テスト | Guest/Alice/Bobの操作、PC／スマートフォン、実SQL Server |
| 5 | Admin権限と管理機能 | USERのみの現状から別タスクで設計・認可・DB制約を確認 |
| 6 | 独立Ranking（必要な場合） | TOPの集計を再利用し、別の上位10件API／画面要件を決定 |

本調査はここで終了。次の実装はユーザーの決定を待つ。

## 10. 保存準備の追記（2026年11月9日）

上記Git一覧は調査開始時の記録。利用者の承認により、機能コードと設計・DB資料を2つのローカルコミットに分けて保存する。pushは行わない。registration.mdの固定パスワード例はプレースホルダーに変更した。業務ロジック・接続設定・データベースは変更していない。直前レビューでは後端121件、URL状態5件、フロントbuildと模擬APIブラウザーテストが成功。実SQL ServerとのE2E成功を意味しない。

保存前の再検証：後端121件成功（失敗・エラー・スキップ0）、frontend build成功、URL状態テスト5件成功、git diff --check成功。機能コミットは 5e5d32d。本ファイルを含む設計・DB資料は後続の文書コミットに保存する。
