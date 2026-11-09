# TOPページ：記事一覧・検索・絞り込み

## 実装内容

参照：`design/JECBlog_wireframe.drawio`、`top_page.png`、
`top_page(logged in).png`、全タグ・ドロップダウン画像。

- ヘッダー（認証状態別メニュー）、検索、左サイドバー、右記事カード、ページ切り替え。
- カテゴリは単一選択、タグは複数選択。カテゴリ・タグ・検索語はすべて AND。
- 複数タグも AND。絞り込み・ソート変更で先頭ページに戻る。
- カテゴリ／タグの ID・表示名をハードコードしない。タグの先頭6件は公開記事での利用件数順。
- 全タグパネルは検索可能、最大高さ340pxのスクロール領域。独立タグ画面は追加しない。
- URL の `q/category/tag/sort/page` が状態の正本。再読み込み・戻る・進むで復元する。
- 古いリクエストの応答で新しい条件の結果を上書きしない。
- ログイン状態にかかわらず TOP は PUBLISHED のみ。草稿は既存 MyPage。
- Guest は既存記事詳細画面を開ける。既存編集画面の認証制限は維持。

## API

### GET /api/articles/search

TOP は必ず `publicOnly=true` を指定する。

| パラメータ | 内容 |
| --- | --- |
| publicOnly | TOP では true |
| q | タイトル／本文のキーワード。TOP モードでは省略・空白可、trim、最大200文字 |
| category | カテゴリ slug（単一） |
| tag | タグ slug。複数は tag=java&tag=springboot。最大30種類 |
| sort | newest（既定）または popular |
| page | 0始まり |
| size | 1～100、既定10 |

slug は API の値を使う（例は小文字の `springboot`）。存在しない slug は0件。
LIKEのワイルドカードは文字としてエスケープし、大小文字はDBのcollationに従う。

応答は既存 ArticleSearchResponse：
`{content: [...], page, size, totalElements, totalPages}`。
公開限定条件・件数・ソート・ページングはすべてRepositoryで処理する。
ページ取得後にそのページのタグを一括取得し、コレクションfetchによるメモリ内ページングを避ける。

`publicOnly` 省略時の既存検索仕様（キーワード必須、本人草稿を含む）は変更しない。
新しい分類フィルタ・popularは公開限定モードで使用する。

### GET /api/tags?sort=usage

公開記事でのタグ利用件数の降順、同数はid昇順。未使用タグも含む。
既定の `sort=id` は既存のid順。分類APIへの書込み権限は変更しない。

### GET /api/articles/{id}

公開記事の正常な詳細取得1回につき、ブラウザー／REST Client共通で1つの閲覧イベントを記録する。
検索一覧、いいね件数、コメント一覧、内部の可視性確認では記録しない。
草稿、404、認証失敗は記録しない。更新・編集の保存APIも記録しない。
ただし既存編集画面の初期ロードも同じ詳細APIを使うため、公開記事であれば1閲覧となる。
閲覧記録にIP、ユーザーID、Cookie等は保存しない。本段階ではユニーク訪問者数や不正アクセス除外は行わず、再読込みも1閲覧。

## 人気順の確定仕様

ユーザー確認済み：

- APIアクセスごとにUTCの現在時刻を1回取得し、その時刻から30日前まで（両端を含む）のイベントを集計。
- `score = 閲覧数 × 1 + いいね数 × 3 + コメント数 × 5`。
- 記事の作成日を30日以内に限定しない。古い記事への最近の活動も対象。
- いいねは現在残っているレコードのcreated_at、コメントは非表示でないコメント／返信のcreated_atを使う。
- 取消済みいいね・非表示コメントは除外。新規テーブルには過去の閲覧数を捏造しない。
- 将来時刻のイベントは除外。各集計は独立した相関サブクエリなので結合による件数の掛け算が発生しない。
- スコア降順 → createdAt降順 → id降順。同点時も安定した順序。
- TOP は全一致記事を対象にページング。企画書の独立ランキング「上位10件」の上限は適用しない。
- スナップショットを保存するランキングジョブ・独立ランキング画面は追加しない。
- ページ移動の間に実データが変われば順序も変わる（リアルタイム集計の仕様）。

## SQL Server への反映（手動）

本作業では学校DBへの接続・DDL実行をしていない。
`application.yml` の接続設定／validate は変更していない。

追加するテーブルは **dbo.jecblog_article_views** のみ。ユーザーが表名競合なしと確認済み。

| カラム | SQL Server型 | 制約 |
| --- | --- | --- |
| id | bigint IDENTITY(1,1) | PK、NOT NULL |
| article_id | bigint | NOT NULL、jecblog_articles.idへのFK |
| created_at | datetime2(6) | NOT NULL、Java側でUTCを設定 |

`(article_id, created_at)` インデックスを追加。
FKはON DELETE CASCADE（プロジェクト記事が正規の削除処理で削除された時、その記事の閲覧記録のみを掃除する）。
既存テーブル・学校練習データの変更や再作成はない。

1. バックエンドを停止。
2. SSMSで `10.32.97.1\\SOTSU` の `25jn01_G08` を選択。
3. [005_add_article_views.sql](sql/005_add_article_views.sql) をレビューし、全文を手動実行。
   インスタンス・DB・既存オブジェクトをチェックし、既にある場合は停止する。
   **003の再実行、updateへの切替は不要。**
4. 既存の環境変数を設定した端末で `cd backend; .\\mvnw.cmd spring-boot:run`。
   `ddl-auto=validate` で起動成功を確認。
5. 前端は `cd frontend; npm.cmd run dev`。Windowsの既存polling設定は維持。

この移行前はvalidateが新テーブル不足を検出するため、バックエンドは起動できない。
既存の003/004は7表の初期構成用として変更しない。005末尾の読取り専用クエリで追加表を確認する。

## 設計との差分と未実装範囲

- 企画書のランキング条件は上記のユーザー確認内容を優先。
- publishedAtが未定義のため、新着順／カード日付は既存createdAt（作成日）を使用。
- カバーURLフィールドがないため、サムネイルは占位表示。偽の画像や統計を表示しない。
- 新規登録画面と記事作成画面が現状存在しない。ヘッダーのボタンは「準備中」通知を表示。
  本タスクではそれらの画面を新規実装しない。ログイン・MyPage・ログアウトは実接続。
- Like／Commentの操作UI、Admin、独立Ranking、独立Category／Tag画面は追加しない。
- 実SQL Serverでの移行・起動・クエリ実行は未検証。H2結果だけでSQL Server実機成功とは扱わない。
- 大量データでの相関集計の性能／閲覧イベントの保持期間は未検証。自動削除ジョブは追加しない。

## 自動検証

- backend：` .\\mvnw.cmd -B -ntp test`（H2のみ）。
- frontend：`npm.cmd run build`。
- URL状態：`node --test src/topPageState.test.js`。
- 実ブラウザーのUI smoke test：build後に `node tests/top-page.browser.mjs`。
  Node.js 22.12以上とWindowsのEdgeが必要（`JECBLOG_BROWSER` で実行ファイル指定可）。
  本番APIではなくループバックのfixture APIのみ使用。追加npm依存は不要。
  スクリーンショットは `backend/target/top-page-browser/`（Git対象外）。

TOP統合テストは公開可視性、単独・複合フィルタ、多タグAND、本文／タイトル検索、
総数とページング、人気順の重み、30日境界、古い記事の最近のイベント、非表示コメント、
リアルタイムの再計算、10件超のページング、閲覧記録と関連APIの非記録を検証する。

## ブラウザーでの手動確認

1. 上記移行とvalidate起動後、Guestで `/` を開く。公開記事のみ表示される。
2. APIに存在するカテゴリ1つとタグ2つを選び、全条件に一致する記事だけになることを確認。
3. ヘッダーでキーワードを入力してEnter／検索。検索語・分類・タグが同時に効くことを確認。
4. 2ページ目から条件を変更し、1ページ目に戻ることを確認。
5. URLをコピーして再読込みし、ブラウザーの戻る／進むで条件とページが復元されることを確認。
6. 全タグパネルで名前検索、タグ選択／解除、スクロール、閉じる、Escを確認。
7. 選択条件を個別解除、最後に「絞り込み解除」でキーワード・分類・タグ・ソート・ページが初期化されることを確認。
8. 人気順に切替。詳細を開いて戻ると再集計されることを確認。いいね／コメントの追加は既存REST Clientを利用。
9. 存在しない検索語の空状態、バックエンド停止時のエラー、再起動後の再試行を確認。
10. Guestの記事詳細、ログイン後のヘッダー、MyPageへの遷移、ログアウトを確認。自分のDRAFTもTOPには出ない。
11. PCとスマートフォン幅でレイアウト、タグパネルと一覧のスクロールを確認。

REST Client例は [top-page.http](top-page.http)。

## 今回の検証結果

- backend：121 tests、Failures 0、Errors 0、Skipped 0、BUILD SUCCESS。
- frontend：npm.cmd run build 成功。
- URL状態テスト：5件成功。
- Edge UI smoke test：PC／モバイル、複合条件、タグ検索／スクロール、再読込み、
  戻る／進む、ページング、並べ替え、空結果、エラー／再試行、Guest詳細、認証別ヘッダーを確認。
  使用したAPIはfixtureであり、実SQL ServerとのE2Eテストではない。

## 今回の変更ファイル

backend/src/main/java/jp/ac/jec/jecblog/ を基準とする：

- controller/ArticleController.java
- controller/TagController.java
- entity/ArticleView.java（新規）
- repository/ArticleRepository.java
- repository/ArticleBrowseRepository.java（新規）
- repository/ArticleBrowseRepositoryImpl.java（新規）
- repository/ArticleViewRepository.java（新規）
- repository/TagRepository.java
- service/ArticleService.java
- service/TagService.java

その他：

- backend/src/test/java/jp/ac/jec/jecblog/TopPageIntegrationTests.java（新規）
- frontend/src/App.vue
- frontend/src/api/article.js
- frontend/src/api/classification.js（新規）
- frontend/src/router/index.js
- frontend/src/views/HomeView.vue
- frontend/src/views/MyArticleView.vue（公開詳細への最小調整）
- frontend/src/topPageState.js（新規）
- frontend/src/topPageState.test.js（新規）
- frontend/tests/top-page.browser.mjs（新規）
- docs/sql/005_add_article_views.sql（新規、未実行）
- docs/top-page.http（新規）
- docs/top-page.md（本書）

着手時点で存在した application.yml、docs/api-test.http、docs/registration.md、
SQL初期化資料・design資料の変更は本タスクの変更に含めない。Git commit/pushは未実行。
