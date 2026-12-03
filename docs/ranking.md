# 人気記事ランキング（AGENTS 開発順 13）

対象：10.32.97.1\SOTSU / 25jn01_G08 / dbo。**DB移行は不要**：既存の articles / article_views / likes / comments のみを読み取る。ddl-auto=validate、接続設定、JWT は変更なし。

## 仕様（利用者確認済み）

| 項目 | 内容 |
| --- | --- |
| 対象 | 記事のみ。公開中かつ管理者削除されていない記事 |
| 期間 | 週間（直近7日）・月間（直近30日）・全期間。既定は週間 |
| スコア | 閲覧 ×1 ＋ いいね ×3 ＋ コメント ×5（TOP「人気順」と同一定義・同一コード） |
| 集計方法 | リクエストごとに実時間で集計。スナップショット表・定期処理なし |
| 件数 | 上位10件。ページングなし |
| 同点 | 記事作成日時の新しい順、さらに id の大きい順（TOP 人気順と同じ） |
| 除外 | 期間内スコア0の記事は表示しない。下書き・管理者削除記事は活動があっても対象外 |

- 期間判定は**イベント発生時刻**（閲覧・いいね・コメントの created_at）で行い、記事の作成日時ではない。下限は「現在 − 7日/30日」を含み、現在より未来の時刻は数えない。時刻は UTC。
- コメントは作者削除（is_hidden）・管理者非表示（admin_hidden_at）を除外する。
- 閲覧数は記事詳細 API の呼び出し回数（独立訪問者数ではない）。ランキング API 自体は閲覧を記録しない。
- 月間ランキングの順位は、TOP「人気順」（直近30日）の先頭10件のうちスコア0を除いたものと一致する。

## API（Guest 可）

`GET /api/articles/ranking?period=week|month|all`

- period 省略・空文字は `week`。それ以外の値（大文字 `WEEK` 等を含む）は 400。
- 応答：`{ period, since, asOf, items: [{ rank, score, viewCount, likeCount, commentCount, article }] }`。all の `since` は null。`article` は既存の記事応答（作者・カテゴリ・タグ・カバー画像URL）と同じ形で、passwordHash 等は含まない。

## 実装

- スコア式は `ArticleBrowseRepositoryImpl` の `score()` に一本化し、TOP 人気順とランキングの両方が使う。
- 1回目のクエリで上位10件の id と3種の件数を取得（相関サブクエリ、ORDER BY ＋ OFFSET/FETCH。SQL Server 互換の JPQL のみ）、2回目で作者・カテゴリ・タグを一括取得する。
- `ArticleRankingService` が期間検証・スコア0除外・順位付けを行い、`ArticleController` の `GET /api/articles/ranking` が呼ぶ。
- 画面：`/ranking`（`RankingView.vue`）。期間タブは URL の `?period=` と同期し、週間は `/ranking` のまま。ヘッダーに「ランキング」リンクを全員向けに追加。

## 自動検証

- backend：`ArticleRankingIntegrationTests`（重み・件数・除外条件、期間境界・未来イベント、10件上限と同点順、空結果・不正 period）。TOP 人気順の既存テストもスコア式の共通化後に全件成功。
- frontend：`ranking.test.js`（期間解析・URL・JST 日付・Markdown 抜粋）、`tests/ranking.browser.mjs`（模擬 API。ヘッダー導線、タブ、空状態、履歴戻る、不正 period、遅い旧応答の破棄、500 と再試行、Guest/ログイン時の 1440/1280/768/390px）。

## 手動確認（実 SQL Server）

1. 新版 backend を起動（移行不要）。frontend で `npm.cmd run dev`。
2. [ranking.http](ranking.http) を順に実行し、200・400 と各期間の件数を確認する。
3. 未ログインでヘッダーの「ランキング」を開き、週間・月間・全期間を切り替える。
4. テスト用の公開記事を開く・いいね・コメントしてから再読み込みし、スコアと順位が即時に変わることを確認する。
5. 月間の順位が TOP「人気順」の先頭（スコア0を除く）と一致することを確認する。

## 未実装

作者ランキング、カテゴリ別ランキング、ランキング履歴の保存。
