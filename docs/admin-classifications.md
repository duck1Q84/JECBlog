# Admin 第6段階：カテゴリ・タグ管理

対象：10.32.97.1\SOTSU / 25jn01_G08 / dbo。作業開始時 Git clean（HEAD be694f2）。
**DB移行は不要**：既存の jecblog_categories / jecblog_tags / jecblog_article_tags の列・制約のみを使う。ddl-auto=validate、接続設定、JWT は変更なし。

## 仕様（利用者確認済み）

| 対象 | 一覧・検索 | 作成 | 編集 | 削除 |
| --- | --- | --- | --- | --- |
| カテゴリ | ○ | ○ | 名前・slug・説明 | ○ 記事は「その他」に移動してから削除（2026-12-03 利用者決定で追加） |
| タグ | ○ | ○ | 名前・slug | ○ 規約違反タグ等。全記事から関連を外してから削除 |

- カテゴリ削除：管理者削除済み記事を含むすべての記事のカテゴリを「その他」に変更してからカテゴリを削除する。記事の本文・タグ・updated_at は変更しない。元に戻す機能はない。
- 「その他」＝名前が「その他」（NFKC＋大文字小文字無視）のカテゴリ。移動する記事があるのに存在しない場合は、名前「その他」・slug `other`・説明「削除されたカテゴリの記事の移動先」で自動作成する。記事のないカテゴリの削除では作成しない。
- 「その他」自体は削除できず、名前も変更できない（409 CATEGORY_PROTECTED）。slug・説明は変更できる。一覧・詳細の `fallback: true` で識別する。
- 未分類（category なし）の記事は従来どおり未分類のまま。
- 記事数＝そのカテゴリ/タグを使う公開・下書き記事数。管理者削除済み記事は数えない（Admin記事一覧・Dashboardと同じ口径）。
- タグ削除は管理者削除済み記事を含む **すべての** jecblog_article_tags 行を削除してからタグを削除する。記事本体・他のタグ・カテゴリ・記事の updated_at は変更しない。元に戻す機能はない。
- slug を変更すると、TOP の `?category=` / `?tags=` に旧 slug を含む既存URLは該当なしになる。画面で警告を表示する。
- 一般ユーザーのタグ作成（POST /api/tags、既存名なら再利用）は従来どおり。一般の /api/categories、/api/tags は引き続き読み取り専用。

## API（すべて ADMIN 限定。Guest 401 / USER 403）

| API | 説明 |
| --- | --- |
| GET /api/admin/categories?q=&page=0&size=20 | 名前・slug の部分一致（LIKE特殊文字escape）。名前昇順・id昇順、DBページング。size 1〜100、q 最大200 |
| GET /api/admin/categories/{id} | 詳細 |
| POST /api/admin/categories | `{"name","slug","description"}` → 201 |
| PUT /api/admin/categories/{id} | 同じ本文 → 200 |
| DELETE /api/admin/categories/{id} | 記事を「その他」へ移動＋削除 → 204 |
| GET /api/admin/tags?q=&page=0&size=20 | カテゴリと同じ |
| GET /api/admin/tags/{id} | 詳細 |
| POST /api/admin/tags | `{"name","slug"}` → 201 |
| PUT /api/admin/tags/{id} | 同じ本文 → 200 |
| DELETE /api/admin/tags/{id} | 関連解除＋削除 → 204 |

レスポンス：id, name, slug, (description), articleCount, createdAt, updatedAt（UTC、画面はJST）、カテゴリのみ fallback。一覧は content / totalElements / totalPages / number / size。

検証（バックエンドDTOが基準）：name 必須・100文字以内（NFKC・連続空白を正規化）。slug 必須・100文字以内・`[a-z0-9]+(-[a-z0-9]+)*`（前後空白除去・小文字化）。description 1000文字以内、空欄は null。

エラー：400 入力/パラメータ不正、404 CATEGORY_NOT_FOUND / TAG_NOT_FOUND、
409 CATEGORY_NAME_EXISTS / CATEGORY_SLUG_EXISTS / TAG_NAME_EXISTS / TAG_SLUG_EXISTS、同時更新でDB一意制約に当たった場合は UPDATE_CONFLICT。
カテゴリ削除：「その他」の削除・改名は CATEGORY_PROTECTED、「その他」がなく slug `other` を別カテゴリが使用中なら FALLBACK_SLUG_TAKEN（何も変更しない）、削除処理中に記事が新たにそのカテゴリへ保存された場合は UPDATE_CONFLICT（全体を取り消し。再実行すれば成功）。
名前の重複判定は既存タグ作成と同じ規則（NFKC＋大文字小文字無視）。H2 と SQL Server の照合順序の差に依存しない。

## 同時実行

タグ削除はタグ行を悲観ロックしてから関連削除→タグ削除を行う。記事の作成・更新（ArticleService）もタグを同じ悲観ロックで取得するよう変更した。
- 記事保存が先：タグ削除は記事のコミットを待ち、新しい関連も外してから削除する。
- タグ削除が先：記事保存は待機後にタグが見つからず 404 TAG_NOT_FOUND（500にはならない）。
H2 で並行テスト済み（ロックを外すと外部キー違反が再現することも確認）。SQL Server 実機での確認は未実施。

カテゴリ削除も同じ考え方で、記事の作成・更新はカテゴリ行も悲観ロックで取得するよう変更した。全記事書き込みのロック順は「記事行 → カテゴリ行 → タグ行」。
- カテゴリ削除は同じ順序で「対象記事の行（id順）→ カテゴリ行」をロックする。作者がそのカテゴリの記事を編集中でも、編集のコミットを待ってから移動するためデッドロックしない（順序を逆にすると H2 で Deadlock detected が再現することを確認済み）。
- 記事の移動は主キー指定の一括更新（jecblog_articles.category_id に索引がないため、条件更新だと SQL Server で無関係な行の走査・待機が起きうる）。パラメータ上限に合わせ1000件ずつ。
- カテゴリ行をロックした後に新たな記事が見つかった場合（削除の直前に記事がそのカテゴリで保存された）は、待機せずに 409 UPDATE_CONFLICT で全体を取り消す。再実行で成功する。
- カテゴリ削除が先：記事保存は待機後にカテゴリが見つからず 404 CATEGORY_NOT_FOUND。

## 画面

/admin/categories、/admin/tags（一覧）、…/new（新規）、…/:id（編集）。AdminLayout のメニュー「カテゴリ管理」「タグ管理」から開く（準備中表示は削除）。
既存の管理画面CSS・Axios・確認ダイアログの形を再利用。一覧/新規/編集フォームはカテゴリとタグで共通コンポーネント。
新規作成時は名前から slug を候補入力する（英数字のみ。日本語名は手入力）。slug を手で編集した後は上書きしない。
409 は該当欄の下に表示し、入力値を保持する。削除は確認ダイアログで影響記事数を表示し、カテゴリは「その他」への移動を明示する。
「その他」は一覧に「記事の移動先」バッジを付け、編集画面では名前を読み取り専用にして削除ボタンを表示しない。

## 手動確認（実SQL Server）

[admin-classifications.http](admin-classifications.http)。**テスト用のカテゴリ/タグだけを作成・変更・削除すること。** 既存の実データのタグを削除しない。
1. 新版 backend を validate で起動できる（移行不要）。
2. Guest 401、USER 403、ADMIN 200。
3. テスト用カテゴリを作成→名前/slug/説明を変更→TOP で新 slug で絞り込める。大文字小文字違い・全角の同名、同じ slug は 409。
4. テスト用タグを作成→テスト記事に付ける→記事数が増える→タグを削除→記事は残りタグだけ外れる。
5. テスト用カテゴリをテスト記事に設定→カテゴリを削除→記事は残り、カテゴリが「その他」になる（「その他」がなければ自動作成）。「その他」は削除・改名できない。
6. 画面：メニュー遷移、検索/ページ、slug候補、409表示、削除ダイアログ、スマートフォン幅。

## 未実装

カテゴリ・タグの統合（移動先の任意指定）、操作監査ログ。
