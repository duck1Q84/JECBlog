# 管理者ダッシュボード（第2段階）

> 第4段階以降、記事数と最近投稿は管理削除済みを除外する。総コメント数は保持レコード全件のまま。[記事管理](admin-articles.md)を優先する。

> 第3段階のユーザー管理・012移行については [admin-users.md](admin-users.md) を参照。Dashboard集計ルールは変更しない。実SQL Server上のDashboardは利用者が確認済み。以下のテスト記録は第2段階時点。

## ページ・認可

- /admin は AdminLayout + AdminDashboardView。ADMINのマイページに入口を表示する。
- Guestは既存Router guardで /login?redirect=/admin へ移動する。
- AdminLayoutは毎回 /api/users/me を取得し、ADMINを確認するまで統計画面を表示しない。
  USERは403の案内を表示。Storage内のroleを判定根拠にしない。
- 最終認可は既存Spring Security /api/admin/** とDB照合済みJWTによる。
  GET /api/admin/dashboard：Guest 401、USER 403、ADMIN 200。
- API 401は既存Axios処理でTokenを消去してログインへ。403は権限エラー、500/ネットワーク障害は手動再試行。
  失敗を0件として表示せず、無限再試行もしない。
- 左側の管理ナビはDesktop sticky、900px以下ではキーボード操作可能な開閉ボタンを表示する。
  未実装メニューは「準備中」のdisabled項目。管理操作へのリンクはない。

## APIと集計ルール

専用DashboardResponseを返す。Controller → Service → AdminDashboardRepository。
Entityを返さず、直近リストもスカラー投影。passwordHash、email、JWT、記事本文、接続情報は含めない。

| フィールド | 定義 |
| --- | --- |
| totalUsers | 全登録ユーザー数。USERとADMINを含む。第3段階以降も有効/無効の両方を含む |
| totalArticles | 現存記事数。公開と下書きを含む。記事は物理削除のため削除済みは含まれない |
| publishedArticles | status=PUBLISHEDの件数 |
| draftArticles | status=DRAFTの件数 |
| totalComments | 現存コメント行数。返信とis_hidden=trueの軟削除占位を含む。記事削除時に物理削除された行は含まない |
| totalCategories | 全カテゴリ行数 |
| totalTags | 全タグ行数（未使用も含む） |
| recentArticles | createdAt DESC、id DESCの最新5件。id/title/authorDisplayName/status/createdAtのみ。公開・下書き両方 |
| recentUsers | createdAt DESC、id DESCの最新5人。id/displayName/role/createdAtのみ |

COUNTはDBで実行し、直近5件はPageableでDB側に上限を指定する。7つのCOUNTと2つの投影クエリで、
件数に比例するN+1は発生しない。認証のDBユーザー照合は別途1回。
読み取り専用トランザクションを使い、DB既定の分離レベルを変更しない。
同時投稿・削除のタイミングでは各COUNTの間でデータが変化する可能性があり、厳密な同一時点スナップショットではない。

createdAtは既存のUTC LocalDateTime。フロントはUTCとして読み、日本時間Asia/Tokyoで表示しJSTを明記する。
「投稿日時」は記事の作成日時であり、公開日時の別フィールドはない。7日間グラフは本段階では未実装。
他人の下書きについて管理者に表示するのはこの概要のみ。通常記事APIの閲覧・所有者制限は変えないため、記事リンクは付けない。
完全空DBではServiceは0と空リストを返す。認証済みADMINがいる実DBではtotalUsersは最低1になる。

## 手動テスト

1. 既存の環境変数を使いbackendを起動し、frontendで npm.cmd run dev。
   SQL Serverは 10.32.97.1\SOTSU / 25jn01_G08、ddl-auto=validate。移行・サンプルデータ投入は不要。
2. [REST Client](admin-dashboard.http)でGuest 401 → USERログイン/403 → ADMINログイン/200を確認する。
   資格情報はadmin-foundation.mdと同じprocessEnvを使用する。
3. Guestで /admin を開きログインへの遷移と戻り先を確認する。
4. USERで /admin に入って403案内、ADMINでMyPageから管理者ダッシュボードに入って統計・最新5件を確認する。
5. SSMSの既存データと件数を照合する（書込みSQLは不要）。草稿、返信、軟削除コメントの口径に注意する。
6. 通信をオフラインにして再読み込み・再試行し、0に偽装されないことを確認する。
7. 1440/1280/768/390pxで横スクロール、モバイルメニュー、フォーカス、ログアウトを確認する。
8. JWTの降格・失効動作は第1段階のまま。通常ユーザーの投稿・Tag・Like・Commentと所有者制限も回帰確認する。

## 自動検証と未実装

後端152件成功（新Dashboardテスト5件を含む）。H2のみで検証。
前端build、既存単元テスト、TOP/Editor/Register/Interactions/site-uiと新Dashboardブラウザーテストを実行。
ブラウザーはローカルの模擬APIを使用。実SQL Server上でのDashboard件数・実行計画・表示は利用者確認待ち。
第1段階の実SQL Server移行と認可は利用者から成功報告済み。

未実装：ユーザー/記事/コメント/カテゴリ/タグ管理操作、封禁、ロール変更UI、7日間グラフ、独立Ranking。
本段階ではDDL・データ変更SQLの実行、接続設定変更、commit/pushを行わない。
