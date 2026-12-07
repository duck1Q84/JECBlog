# JECBlog ― 技術ブログシステム 卒業制作概要

## 1. 概要

**JECBlog** は、複数のユーザーが技術記事を Markdown で書いて公開し、カテゴリ・タグ・検索で探し、いいね・コメントで交流できるブログシステムです。
フロントエンド（Vue）とバックエンド（Spring Boot）を分離し、REST API と JWT 認証でつないでいます。管理者は利用者・記事・コメント・分類を管理画面から運用できます。

| 項目 | 内容 |
| --- | --- |
| 目的 | 学んだ技術を記事として共有し、読み手の反応（閲覧・いいね・コメント）が見える場を作る |
| 利用者 | ゲスト（閲覧のみ）・一般ユーザー（投稿・交流）・管理者（運用） |
| 開発期間 | 2026年9月〜12月（Git コミット 26件） |
| 規模 | API 51本、画面 25ルート、DB 表 10個（すべて `jecblog_` 接頭辞） |
| ソース量 | バックエンド Java 約3,800行（127ファイル）、フロントエンド 約2,500行（Vue・JS・CSS） |
| テスト量 | バックエンド 214件、フロント単体 26件、ブラウザ E2E 12シナリオ（テストコード 約5,900行） |

## 2. 機能一覧

| 区分 | 機能 | ゲスト | ユーザー | 管理者 |
| --- | --- | :-: | :-: | :-: |
| 閲覧 | 公開記事の一覧・詳細（Markdown 表示、日本時間） | ○ | ○ | ○ |
| 検索 | キーワード・カテゴリ・複数タグの組み合わせ、新着順／人気順、ページ送り | ○ | ○ | ○ |
| ランキング | 週間・月間・全期間の人気記事 上位10件 | ○ | ○ | ○ |
| アカウント | 新規登録、ログイン、パスワード再設定（メールのリンク） | ○ | ― | ― |
| 投稿 | 記事の作成・編集・削除、下書き／公開、プレビュー、カテゴリ・タグ（新規タグも作成可）、サムネイル画像 | | 自分の記事のみ | |
| プロフィール | 表示名・自己紹介・プロフィール画像（アップロード可）、マイページ（自分の記事一覧） | | ○ | ○ |
| 交流 | いいね、コメント・返信、自分のコメント削除 | | ○ | ○ |
| 管理 | ダッシュボード（統計・最近の記事／ユーザー） | | | ○ |
| 管理 | ユーザー：検索、権限変更、無効化／有効化 | | | ○ |
| 管理 | 記事：公開状態の変更、削除（ソフト削除）、削除済み一覧 | | | ○ |
| 管理 | コメント：非表示／再表示 | | | ○ |
| 管理 | カテゴリ・タグ：追加・編集・削除 | | | ○ |

スマートフォン（幅 320px〜）からタブレット・PC まで、同じ画面がレスポンシブに表示されます。

## 3. システム構成

```mermaid
flowchart LR
  B["ブラウザ<br>Vue 3 SPA"] -- "HTTP / JSON<br>Authorization: Bearer JWT" --> C
  subgraph S["Spring Boot 3（Java）"]
    direction TB
    F["Spring Security<br>JWT 検証・権限確認"] --> C["Controller<br>入力検証・DTO"]
    C --> SV["Service<br>業務ロジック・トランザクション"]
    SV --> R["Repository<br>Spring Data JPA"]
  end
  R --> D[("SQL Server<br>dbo.jecblog_*")]
  SV -. "パスワード再設定メール<br>（非同期）" .-> M["SMTP"]
```

- **層の分離**：Controller → Service → Repository → DB。Controller は Repository を直接使わず、業務ルールと権限の判断は Service に置いています。
- **DTO**：API の入出力は専用の DTO を使い、Entity をそのまま返しません。パスワードのハッシュなどは応答に含まれません。
- **フロントエンド**：画面（views）・部品（components）・API 呼び出し（api）・状態管理（Pinia の stores）・ルーティング（router）に分けています。

| 層 | 主な技術 |
| --- | --- |
| フロントエンド | Vue 3（Composition API）、Vite、Vue Router、Pinia、Axios、markdown-it ＋ highlight.js ＋ DOMPurify |
| バックエンド | Java 17+、Spring Boot 3.5（Web・Security・Data JPA・Validation・Mail）、OAuth2 Resource Server（JWT）、Maven |
| データベース | Microsoft SQL Server（学校サーバー。`ddl-auto=validate` で表は手動の移行スクリプトで管理） |
| テスト | JUnit 5・MockMvc・H2（バックエンド）、Node test runner（フロント単体）、Edge ヘッドレス＋DevTools Protocol（ブラウザ E2E） |

## 4. データベース設計

全列（型・PK/FK・NOT NULL）を記載した詳細版：[ER図（PNG）](../design/jecblog-er.png)（元データ：[jecblog-er.mmd](../design/jecblog-er.mmd)）。下は表どうしの関係だけを示した簡略版です。

```mermaid
erDiagram
  jecblog_users ||--o{ jecblog_articles : "author_id"
  jecblog_categories |o--o{ jecblog_articles : "category_id"
  jecblog_articles ||--o{ jecblog_article_tags : "article_id"
  jecblog_tags ||--o{ jecblog_article_tags : "tag_id"
  jecblog_articles ||--o{ jecblog_comments : "article_id"
  jecblog_users ||--o{ jecblog_comments : "user_id"
  jecblog_comments |o--o{ jecblog_comments : "parent_comment_id（返信）"
  jecblog_articles ||--o{ jecblog_likes : "article_id"
  jecblog_users ||--o{ jecblog_likes : "user_id"
  jecblog_articles ||--o{ jecblog_article_views : "article_id"
  jecblog_users ||--o{ jecblog_images : "owner_id"
  jecblog_users ||--o{ jecblog_password_reset_tokens : "user_id"
```

| 表 | 役割 | 主な設計上の工夫 |
| --- | --- | --- |
| jecblog_users | 利用者 | メール一意、BCrypt ハッシュ、`role`・`enabled`、`auth_version`（ログイン状態の一括失効用） |
| jecblog_articles | 記事 | Markdown 本文、`status`（下書き／公開）、`admin_deleted_at`（管理者のソフト削除） |
| jecblog_categories / jecblog_tags / jecblog_article_tags | 分類 | 名前・slug の一意制約、記事とタグは多対多 |
| jecblog_comments | コメント・返信 | `parent_comment_id` で返信、`is_hidden`（本人削除）、`admin_hidden_at`（管理者の非表示） |
| jecblog_likes | いいね | （ユーザー, 記事）の複合主キーで二重いいねを DB でも防止 |
| jecblog_article_views | 閲覧記録 | 期間別の人気集計に使う（記事詳細 API の呼び出しごとに1行） |
| jecblog_images | アップロード画像 | 画像本体を `varbinary(max)` で保存。推測できない32桁の token で公開 |
| jecblog_password_reset_tokens | 再設定リンク | リンクの SHA-256 ハッシュのみ保存、有効期限・使用済み日時 |

学校の共有データベースを使うため、既存の授業用の表には一切触れず、すべての表に `jecblog_` 接頭辞を付けています。表の作成・変更は番号付きの SQL スクリプト（`docs/sql/001〜016`）として用意し、内容を確認してから手動で実行しています。アプリ側は `validate` のみで、表を自動で作成・削除しません。

## 5. API 設計（抜粋）

すべて `/api` で始まり、HTTP メソッドとステータスコードを使い分けています。エラーは `{ code, message, fieldErrors }` の共通形式で返し、スタックトレースや SQL の内容は返しません。

| 領域 | 例 | 権限 |
| --- | --- | --- |
| 認証 | `POST /api/auth/register`・`/login`・`/password-reset/{request,verify,confirm}` | 全員 |
| 記事 | `GET /api/articles/search`・`/ranking`・`/{id}`、`POST`・`PUT`・`DELETE /api/articles/{id}` | 参照は全員、更新は本人のみ |
| 交流 | `POST`・`DELETE /api/articles/{id}/likes`、`GET`・`POST /api/articles/{id}/comments`、`DELETE /api/comments/{id}` | 参照は全員、操作はログイン |
| 利用者 | `GET`・`PUT /api/users/me`、`GET /api/users/me/articles`、`POST /api/images` | ログイン |
| 管理 | `/api/admin/dashboard`・`users`・`articles`・`comments`・`categories`・`tags` | ADMIN のみ |

## 6. セキュリティ対策

| 脅威 | 対策 |
| --- | --- |
| パスワード漏えい | BCrypt でハッシュ化。応答・ログに出さない。登録・再設定とも 8〜72文字（BCrypt の 72バイト上限も検証） |
| なりすまし・権限昇格 | JWT（署名鍵は環境変数）。リクエストごとに DB の `enabled`・`role`・`auth_version` と照合し、無効化・権限変更・パスワード変更で**発行済みトークンを即時失効** |
| 他人の記事の改ざん | 編集・削除の本人確認は**バックエンドで必ず実施**（画面でボタンを隠すだけにしない）。他人の下書きは「存在しない」として 404 |
| 管理機能の悪用 | `/api/admin/**` は ADMIN ロール必須。最後の管理者や自分自身の降格・無効化を禁止 |
| XSS | Markdown を HTML にした後 DOMPurify で無害化。`javascript:` リンクや画像の onerror などを除去 |
| 不正なファイル | 画像はファイル先頭の署名で JPEG/PNG/GIF/WebP のみ受け付け（SVG・HTML を拒否）、2MB 上限、配信時に `nosniff` と `sandbox` |
| アカウントの探索 | ログイン失敗・パスワード再設定の応答を、登録の有無で変えない（処理時間の差も抑える） |
| 再設定リンクの悪用 | 32バイト乱数・30分・1回限り、DB はハッシュのみ、同時送信でも1回だけ成功（行ロック）、1時間3通まで |
| 資源の乱用 | 画像アップロードは 24時間30枚まで |
| 機密情報の流出 | DB・JWT・SMTP の認証情報は環境変数のみ（リポジトリに含めない）。エラー応答に内部情報を含めない |

## 7. 工夫した点

1. **人気スコアの統一** ― 「閲覧×1＋いいね×3＋コメント×5」を1か所のコードにまとめ、TOP の人気順とランキングで同じ計算を使っています。期間判定は記事の作成日ではなく、閲覧・いいね・コメントが**発生した時刻**で行います。
2. **安全なカテゴリ削除** ― 記事が付いたカテゴリを削除すると、記事を自動で「その他」へ移します。記事の保存と同時に起きても止まらない（デッドロックしない）よう、ロックを取る順番を統一しました。順番を逆にするとデッドロックが起きることもテストで確認しています。
3. **管理者のソフト削除** ― 管理者が削除した記事・非表示にしたコメントはデータを残し、一般画面からだけ見えなくしています。削除済み一覧から後で確認できます。
4. **同時操作への備え** ― いいねの二重登録、同じ再設定リンクの同時送信などは DB の制約と行ロックで防ぎ、並列実行のテストで確かめています。
5. **画面の使いやすさ** ― 入力内容は保存失敗時も消さない、未保存のまま離れると確認する、ログイン切れの後に編集内容を復元する、日時はすべて日本時間で表示する、幅 320px のスマートフォンでもはみ出さない、などを実装しました。

## 8. テストと品質確認

| 種類 | 内容 | 件数 |
| --- | --- | --- |
| バックエンド結合テスト | MockMvc ＋ H2 で API を実際に呼び、権限・入力検証・境界値・同時実行を確認 | 214件 |
| フロント単体テスト | URL と画面状態の変換、入力ルール、日付表示、画像 URL の安全性など | 26件 |
| ブラウザ E2E | 実ブラウザ（Edge ヘッドレス）で模擬 API に対し画面を操作。1440／1280／768／390／320px で表示崩れ（横はみ出し）も検査 | 12シナリオ |
| 実環境の総合確認 | 実際の SQL Server とブラウザで、役割ごとの操作と権限の境界を確認 | [チェックリスト](../manual-walkthrough.md) |

テストが本当に不具合を検出できるかを確かめるため、重要な箇所ではコードをわざと壊して（ロック順の逆転、ロック前の古いデータの使用など）テストが失敗することも確認しました。

## 9. 今後の課題

- 管理者の操作履歴（いつ・誰が・何をしたか）の記録
- 新規登録時のメールアドレス確認、ログイン状態の自動延長（リフレッシュトークン）
- 使われなくなったアップロード画像の自動削除、画像の縮小・撮影位置情報の除去
- 学内サーバー以外への公開（HTTPS・本番用の設定）
