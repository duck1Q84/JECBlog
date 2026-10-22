# JECBlog プロジェクト進捗・コードレビュー報告

調査日：2026年10月22日（日本時間）
対象：現在の作業ツリー。HEAD は `77dcc8d`。未コミットの Like / Comment 実装を含む。

## 1. プロジェクト概要

JECBlog は、ユーザー登録、技術記事の作成・公開、分類、検索、いいね、コメントを提供する卒業制作の技術ブログである。

| 区分 | 現在の構成 |
| --- | --- |
| フロントエンド | Vue 3 / Vite / Vue Router / Pinia / Axios |
| バックエンド | Java 17 以上 / Spring Boot 3.5.16 / Spring Security / Spring Data JPA / Bean Validation / Maven Wrapper |
| 認証 | BCrypt、HS256 JWT、Authorization Bearer、ステートレス |
| 本番・開発用DB | Microsoft SQL Server、Server: 10.32.97.1\\Web、Database: 25jn0135 |
| テスト用DB | H2 インメモリDB、test プロファイルのみ |
| 基本構造 | Controller → Service → Repository。レスポンスは DTO |

調査では AGENTS.md、README.md、frontend/src、backend/src、pom.xml、Vite 設定、docs 配下の機能説明・REST Client・SQL スクリプトを確認した。機能の判定根拠は実コードと今回のテスト結果であり、設計上の予定とは区別している。

**本調査で学校DBへの接続・SQL実行・通常プロファイルでのサーバー起動はしていない。** 既存の業務コード、設定、依存関係、SQLスクリプトは変更していない。新規作成は本報告書のみであり、テスト・ビルドにより無視対象の target / dist は再生成された。

## 2. 現在の実装状況

**バックエンドは登録からコメント・返信まで実装済み。フロントエンドはログイン、MyPage、プロフィール編集、簡易記事表示・編集の段階で、一般利用者向けブログ画面は未完成。**

判定基準：

- **完了**：表に記した対象範囲の実コードが存在し、対応するバックエンドテストが今回成功。
- **一部完了**：一部の画面・操作のみ存在、または画面動作の自動テスト等が不足。
- **未実装**：対象コード・ルート・API が見つからない。
- 完了は本番運用、SQL Server の実機検証、全設計要件の完了を意味しない。フロントエンドの build 成功もブラウザー操作試験の代わりにはならない。

### Git の状況

実行したコマンド：`git status`、`git log -10 --oneline`、`git diff`、`git diff --cached --stat`。

- ブランチ：main。
- ローカルの追跡情報では origin/main と一致。今回 fetch はしておらず、リモートの最新状態までは保証しない。
- 調査開始時：変更済みの追跡ファイル 5 件、未追跡ファイル 20 件。ステージ済み変更なし。
- 追跡対象の diff は 27 行追加、2 行削除。未追跡の実装ファイルはこの統計に含まれない。
- Like / Comment は作業ツリー上には存在しテストも通るが、HEAD には含まれない。新規 clone や HEAD のみでは同じ機能状態にならない。
- TODO / FIXME / NotImplemented 等の明示的な未完成マーカーは今回の src 検索では見つからなかった。ただし未実装の画面がないことを意味しない。
- commit / push / reset / checkout は実行していない。

直近履歴は全 7 件（要求の最大10件より少ない）：

| コミット | メッセージ |
| --- | --- |
| 77dcc8d | feat: add profile and mypage |
| 8d8d794 | feat: implement article CRUD |
| ccdd7a0 | feat: complete authentication flow |
| 3a6f2f0 | feat: implement user registration |
| ba97436 | docs: update project for SQL Server |
| 2745c90 | docs: add development rules for Codex |
| d8d49cb | chore: initialize JECBlog repository |

調査開始時の追跡ファイル変更：

- README.md
- backend/src/main/java/jp/ac/jec/jecblog/config/SecurityConfig.java
- backend/src/main/java/jp/ac/jec/jecblog/exception/GlobalExceptionHandler.java
- backend/src/main/java/jp/ac/jec/jecblog/repository/ArticleRepository.java
- backend/src/main/java/jp/ac/jec/jecblog/service/ArticleService.java

未追跡ファイル（backend 主コードの基準パスは backend/src/main/java/jp/ac/jec/jecblog/）：

- controller/LikeController.java、controller/CommentController.java
- dto/LikeCountResponse.java、dto/CommentRequest.java、dto/CommentResponse.java、dto/CommentAuthorResponse.java
- entity/Like.java、entity/LikeId.java、entity/Comment.java
- exception/CommentNotFoundException.java
- repository/LikeRepository.java、repository/CommentRepository.java
- service/LikeService.java、service/CommentService.java
- backend/src/test/java/jp/ac/jec/jecblog/LikeIntegrationTests.java
- backend/src/test/java/jp/ac/jec/jecblog/CommentIntegrationTests.java
- docs/likes.http、docs/likes.md、docs/comments.http、docs/comments.md

上記差分の主内容は、公開 GET の許可、コメント例外、記事の悲観ロック、記事削除時の関連データ清掃、Like / Comment の新規実装である。本報告書はこれらに追加される未追跡ファイルとなる。

## 3. バックエンド機能一覧

主コードの基準パス：backend/src/main/java/jp/ac/jec/jecblog/。

| 機能 | 状態 | 実コード・API の確認結果 | 対応テスト |
| --- | --- | --- | --- |
| 1. ユーザー登録 | 完了 | AuthController / UserService。POST /api/auth/register。メール正規化・一意制約、BCrypt、入力検証、重複409、DTO | RegistrationIntegrationTests、UserServiceTests |
| 2. ログイン / JWT | 完了 | AuthService / JwtService / JwtConfig / SecurityConfig。POST /api/auth/login。署名・期限・issuer・必須claim検証、401/403 | LoginIntegrationTests、JwtConfigTests |
| 3. Article CRUD | 完了 | ArticleController / ArticleService / ArticleRepository。GET一覧・詳細、POST、PUT、DELETE。本人だけ更新・削除、公開記事＋本人草稿 | ArticleIntegrationTests |
| 4. Category + Tag | 完了（参照・記事関連付け） | Category/Tag の Entity・Repository・Service・Controller。GET一覧・詳細、記事の categoryId/tagIds、name/slug一意。管理機能は別項目 | ClassificationIntegrationTests |
| 5. 記事検索 | 完了 | GET /api/articles/search。title/content の JPQL LIKE、入力trim、空語400、ページング、createdAt/id降順、可視性を維持 | ArticleSearchIntegrationTests |
| 6. Profile / MyPage API | 完了 | UserController / UserService。GET/PUT /api/users/me、GET /api/users/me/articles。JWT主体、プロフィール許可項目だけ更新、本人記事ページング | ProfileIntegrationTests |
| 7. Like / 取消 | 完了（未コミット） | LikeController / LikeService / LikeRepository。POST/DELETE /api/articles/{id}/likes は幂等204、GET count は公開記事で匿名可。複合PK、記事ロック | LikeIntegrationTests |
| 8. Comment / Reply Thread | 完了（未コミット） | CommentController / CommentService / CommentRepository。GET/POST記事コメント、DELETE本人コメント。親ID付き平坦配列、同一記事検証、軟削除 | CommentIntegrationTests |
| 9. Ranking | 未実装 | 集計API、Service、Repositoryクエリなし | なし |
| 10. Admin Dashboard | 未実装 | 管理者専用API・集計処理なし | なし |
| 11. ユーザー管理 | 未実装（管理者向け） | 全ユーザー一覧、権限変更、停止等なし。本人プロフィール機能とは別 | なし |
| 12. 記事管理 | 未実装（管理者向け） | 全記事管理、他人の記事操作なし。通常ユーザーの所有者CRUDのみ | なし |
| 13. コメント管理 | 未実装（管理者向け） | 全コメント管理・管理者非表示なし。本人軟削除のみ | なし |
| 14. Category / Tag 管理 | 未実装 | GETのみ。書き込みは SecurityConfig で denyAll。管理APIなし | 管理が拒否されるテストのみ |

補足：

- Role.java は **USER のみ**。JWTに role claim はあるが、ADMIN権限実装があるわけではない。
- Controller が直接 Repository を呼ぶ構造ではなく、DTOを返している。
- コメント軟削除後は content が [deleted]、author が null、hidden が true。子返信は残る。
- 記事全体の DELETE は物理削除で、コメント親参照を解除後コメント・Like を清掃する。単体コメントの軟削除とは異なる。
- Like と Comment は既存記事可視性を再利用する。非公開草稿は本人以外に404。本人草稿への操作は可能。
- 検索と MyPage はページング済みだが、通常記事一覧とコメント一覧にはページングがない。
- Category/Tag の検索条件による絞り込み、Refresh Token、パスワード再設定はない。
- /api/test/protected の認証確認用エンドポイントは残っている。

## 4. フロントエンド画面一覧

実在する Vue ページは5ファイル、ルートは6件。frontend/src/router/index.js と views / api の実コードを照合した。

| 画面・機能 | 状態 | ページ / ルート | 実API接続・未完成部分 |
| --- | --- | --- | --- |
| Top | 一部完了 | HomeView.vue、/ | 静的な「骨格準備済み」表示のみ。記事API呼出しなし |
| 記事一覧 | 未実装 | 専用ページなし | 公開記事一覧表示・ページ移動なし。MyPageの本人一覧は別 |
| Login | 一部完了（実装あり、画面試験未実施） | LoginView.vue、/login | POST /api/auth/login、Pinia保存、戻り先遷移、エラー表示あり |
| Register | 未実装 | /register なし | 登録フォーム・登録APIクライアントなし |
| Article Detail | 一部完了 | MyArticleView.vue、/articles/:id | GET記事API接続済み。ただし要ログイン。Markdownはpreによるソース表示、整形表示なし |
| Article Create | 未実装 | /articles/new 等なし | POST記事のフロントAPI関数・作成フォームなし |
| Article Edit | 一部完了 | MyArticleView.vue、/articles/:id/edit | GET/PUT接続済み。本人判定、タイトル・本文・状態更新。分類タグは既存IDを維持するだけで変更UIなし |
| 記事削除UI | 未実装 | なし | APIは存在するがフロントの削除関数・ボタンなし |
| MyPage | 一部完了（実装あり、画面試験未実施） | MyPageView.vue、/mypage | GET本人資料・本人記事、ページング、公開/草稿表示、編集/閲覧リンクあり |
| Profile Edit | 一部完了（実装あり、画面試験未実施） | ProfileEditView.vue、/profile/edit | GET/PUT本人資料、保存・取消、入力上限、エラー表示あり |
| Category + Tag 絞り込み | 未実装 | なし | フロントAPI関数なし。バックエンドも絞り込み条件未提供 |
| 検索 | 未実装 | なし | 検索APIを呼ぶ画面・関数なし |
| Like / 取消 | 未実装 | なし | バックエンドのみ。ボタン、件数取得、本人状態取得UIなし |
| Comment / Reply Thread | 未実装 | なし | バックエンドのみ。投稿フォーム、一覧、返信ツリーなし |
| Admin画面 / Ranking画面 | 未実装 | なし | ルート、API呼出し、権限分岐画面なし |

共通基盤：

- api/client.js の Axios インスタンスを再利用。API関数は api/auth.js、api/user.js、api/article.js に分離。
- stores/auth.js が存在し、Tokenは sessionStorage に保存。401時に状態削除・ログインへ遷移。
- ルートガードは Token の存在を確認し、実際の有効性はサーバーへのAPI要求で判定。
- MyPage、プロフィール、記事閲覧・編集は requiresAuth=true。
- Vite は usePolling=true。/api の開発用プロキシは localhost:8080。
- package.json にフロント自動テストのスクリプト・フレームワークはない。今回は追加していない。
- ブラウザー上での実操作、レスポンシブ表示、SQL Server接続を伴う画面E2Eは今回未実施。

## 5. データベースの状況

### コード上のマッピング

以下は Entity / Repository から確認した設計であり、学校DBの実テーブルを今回照会した結果ではない。全て dbo スキーマ、jecblog_ プレフィックス。

| 論理名 | 実マッピング | Entity / Repository | 主な関係・制約 |
| --- | --- | --- | --- |
| users | dbo.jecblog_users | User / UserRepository | id PK、email一意、BCrypt hash、display_name、bio、avatar_url、role、日時 |
| articles | dbo.jecblog_articles | Article / ArticleRepository | author_id→users、category_id→categories（可空）、DRAFT/PUBLISHED、Markdown本文、日時 |
| categories | dbo.jecblog_categories | Category / CategoryRepository | id PK、nameとslugそれぞれ一意、description、日時 |
| tags | dbo.jecblog_tags | Tag / TagRepository | id PK、nameとslugそれぞれ一意、日時 |
| article_tags | dbo.jecblog_article_tags | Article.tags の @ManyToMany / @JoinTable | article_id/tag_id 外部キー、組合せ一意。専用Entity/Repositoryは不要な設計 |
| likes | dbo.jecblog_likes | Like + LikeId / LikeRepository | user_id/article_id複合PK、各外部キー、created_at、article_id索引 |
| comments | dbo.jecblog_comments | Comment / CommentRepository | id PK、article_id/user_id外部キー、可空parent_comment_id自己外部キー、content、is_hidden、日時、記事/日時索引、直接自己参照禁止 |

関係は User 1:N Article、Article N:1 Category、Article N:M Tag、User/Article それぞれ1:N Like・Comment、Comment の親子自己参照。親コメントが同一記事かどうかは Service で確認する。DBの単独自己外部キーと自己参照CHECKだけでは、同一記事条件や長い循環まで保証しないが、現APIは既存親への新規作成のみで親変更APIがない。

### 確認範囲と環境

- pom.xml は Microsoft JDBC Driver を利用。MySQL Driver はない。
- application.yml は DB_URL / DB_USERNAME / DB_PASSWORD / JWT_SECRET を参照。
- 現プロセスではDB接続に必要な環境変数一式が揃っていない。
- 通常設定の ddl-auto=update はDBを変更し得るため、今回は通常サーバーを起動していない。
- SQL Server実機のテーブル有無、列型、外部キー、既存データ、collation、接続状態は**今回未検証**。過去の手動成功報告と本調査の証拠を混同しない。
- tests の create-drop は H2 のみに適用。学校DBに対する変更・削除・再作成は行っていない。
- docs/sql/001_create_jecblog_users.sql と 002_seed_categories_tags.sql は読み取りのみ。実行していない。
- docs に完全なスキーマ移行履歴はなく、後続拡張は主に Hibernate update に依存している。

## 6. テスト結果

2026年10月22日に再実行した結果。

| 対象 | コマンド | 結果 |
| --- | --- | --- |
| バックエンド | backend で .\\mvnw.cmd -B -ntp test | **103件成功、失敗0、エラー0、スキップ0。BUILD SUCCESS** |
| フロントエンド | Z:\\tools\\nodejs をプロセスPATHに追加し npm.cmd run build | **成功。Vite 8.3.1、101モジュール、dist出力** |
| 学校SQL Server | 接続・DDL実行なし | 未検証 |
| ブラウザーE2E | 実行なし | 未検証 |

| テストクラス | 件数 | 主な対象 |
| --- | ---: | --- |
| RegistrationIntegrationTests | 18 | 登録、メール重複、入力検証、role/hash偽装 |
| UserServiceTests | 3 | SQL Server一意制約エラー変換 |
| LoginIntegrationTests | 19 | ログイン、JWT、改ざん・期限・認証失敗 |
| JwtConfigTests | 3 | 秘密鍵と有効期限の設定検証 |
| ArticleIntegrationTests | 16 | CRUD、草稿可視性、所有者権限 |
| ArticleSearchIntegrationTests | 7 | 検索、可視性、ページング、特殊文字 |
| ClassificationIntegrationTests | 7 | 分類タグ、一意性、関連変更・不正ID |
| ProfileIntegrationTests | 7 | 本人資料、許可フィールド、本人記事 |
| LikeIntegrationTests | 10 | 幂等性、2ユーザー、並行重複、記事削除 |
| CommentIntegrationTests | 11 | 投稿・返信、軟削除、権限、親関係、記事削除 |
| GlobalExceptionHandlerTests | 1 | 内部情報を漏らさないエラー応答 |
| JecBlogApplicationTests | 1 | testプロファイル起動 |

合計103件。結果ファイルは backend/target/surefire-reports、今回の実行ログは backend/target/status-review-tests.log（Git無視対象）。SQL Server固有のロック動作・collation・DDLの実機保証は含まれない。新しいテストやフロント試験環境は追加していない。

## 7. 未完成の機能

| 領域 | 未完成内容 |
| --- | --- |
| 一般利用フロー | 公開記事一覧、Guest記事詳細、登録画面、記事作成・削除UI |
| Markdown | 表示変換、作成/編集プレビュー |
| 分類・検索 | 分類タグ選択UI、絞り込みAPI/UI、検索UI |
| 交流機能 | いいね・取消・件数UI、コメント投稿/削除/返信UI、返信ツリー表示 |
| 管理 | ADMINロール導入、管理者認可、Dashboard、ユーザー/記事/コメント/分類/タグ管理 |
| Ranking | 集計仕様、API、画面 |
| 品質・運用 | フロント操作試験、SQL Server再検証、スキーマ移行整理、文書整合 |

Like APIには件数だけのGETがあり、likedByCurrentUser の取得はない。フロントの初期表示を設計する際に、本人のいいね状態の扱いを決める必要がある。これは現Like APIのテスト失敗ではなく、画面実装時の未決事項。

## 8. 現在見つかっている問題

本調査では修正していない。「確認済み」と「確認が必要な懸念」を区別する。

| 優先度 | 問題・根拠 | 影響 / 次の確認 |
| --- | --- | --- |
| 高 | Like/Commentの主要コードが未追跡、関連変更も未コミット | HEADのみでは現在の機能を復元できない。内容確認後、ユーザー判断で保存・コミットする |
| 高 | docs/api-test.http に固定JWT形式の文字列があり、git ls-filesでも追跡対象と確認 | 値は本報告に転載しない。有効性・利用者・履歴は未確認。後続作業でプレースホルダー/命名レスポンス参照に置換し、必要な失効対応を判断する |
| 高 | frontend/src/router/index.js の /articles/:id が requiresAuth=true、MyArticleView.vue は常に loadProfile を実行 | Guestの公開記事閲覧がフロントでできない。後端仕様とユーザーフローが一致しない |
| 中 | README.md 冒頭と docs/authentication.md に「コメント・Like未実装」、READMEに「業務store未作成」が残る | 実コードと説明が矛盾し、再開時に進度を誤認する。README末尾の実装済み説明との整合が必要 |
| 中 | Role.java は USERのみ。初期SQLの ck_jecblog_users_role も USERのみ許可 | 現段階の設計と整合するが、Admin機能を画面だけ追加しても動かない。実DBの制約を別途確認してから管理者設計が必要 |
| 中 | 初期ユーザー建表SQLには bio/avatar_url がなく、後続DDLを網羅する移行ファイルもない | 初期スクリプトだけでは現Entityと同じ構造にならない。Hibernate update依存と移行手順を整理する |
| 中 | フロント自動テストなし。今回の検証はbuildのみ | 保存・取消・認証切れ・戻り先遷移等の操作は本機で確認が必要 |
| 中 | ArticleRepository.findVisible とコメント一覧が無制限、記事DTOは本文全体も返す | データ増加時の応答量が大きくなる。現時点の障害としては未再現。ページング/要約を後続検討 |
| 中 | 検索/MyPageのDTO変換時にタグを遅延ロード | ページ内の記事数に応じた追加クエリ（N+1）の可能性。性能測定は未実施 |
| 低 | MyPageView.vue は空ページでも「第1頁 / 共0頁」を表示する式 | 空リスト時の表示を後続修正 |
| 低 | MyArticleView.vue は記事を pre で表示 | Markdownソースのままで、設計上の技術ブログ閲覧体験が未完成 |
| 要確認 | SQL Server実機では今回テストしていない | H2成功だけでテーブル・外部キー・ロック・照合順序が同じとは断定できない |

旧文書の「本段階では対象外」という記述は履歴として有用な場合もある。原始企画書・学校提出資料を勝手に書き換えず、現状の説明との区別を明確にする。

## 9. 次に実装すべき機能（優先順位付き）

以下は提案であり、今回の調査では実装していない。

| 順位 | 次の作業 | 完了の目安 |
| --- | --- | --- |
| 0 | 現状の保存と文書・固定Tokenの整理 | 未追跡コードを確認し、ユーザー判断でGitに保存。秘密情報を除去、READMEの現状を統一。実DBは安全な読み取り確認を別途実施 |
| 1 | 公開Top/記事一覧・Guest詳細・登録画面 | 未ログインで記事閲覧→登録→ログインがブラウザーで完結 |
| 2 | 記事作成/編集/削除UIとMarkdown | 新規記事・草稿保存・公開・削除、Markdown表示/プレビュー、分類タグ選択ができる |
| 3 | 検索UI、分類/タグ絞り込み | 既存検索APIに接続。絞り込みAPIは別途追加し可視性テストを維持 |
| 4 | Like / Comment の画面接続 | いいね状態・件数、コメント投稿/返信/本人削除、削除済み親のスレッドが動く |
| 5 | 品質確認とSQL Server・スキーマ手順整理 | Guest/Alice/Bobの一連操作を本機で検証。既存103件に加え必要な画面検証を整備 |
| 6 | Admin基盤と各管理機能 | ADMINロール、サーバー側認可、DB制約確認後にユーザー/記事/コメント/分類タグ管理 |
| 7 | Ranking | 基本の閲覧・投稿・交流・管理が安定してから集計基準と画面を実装 |

最も効果が高い再開地点は、**後端APIを増やすことより、既存APIを使って一般利用者のフロントエンド導線を完成させること**である。次の作業はユーザーの選択後に開始する。

## 追記：2026年10月22日のコミット前レビュー

上記は調査開始時のスナップショットである。その後、ユーザー指示により Like / Comment と本報告をコミット対象として確認した。
REST Client の固定JWTと入力済みパスワードを現在のファイルから除去し、環境変数とログイン応答参照に変更した。
README / authentication.md の古い実装状況説明も修正した。
過去コミット内の値は残る。履歴の改変、認証情報の失効操作、push は今回行わない。
実行方法は REST_CLIENT.md を参照。その他の未実装機能・DB実機未検証という調査結果は変わらない。