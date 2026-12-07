# 画像アップロード（プロフィール画像・記事サムネイル）

対象：10.32.97.1\SOTSU / 25jn01_G08 / dbo。**DB移行が必要**：[015_add_images.sql](sql/015_add_images.sql) を SSMS で人工確認のうえ手動実行してから新しい backend を起動する（ddl-auto=validate のため、表がないと起動に失敗する）。

## 仕様（利用者確認済み）

| 項目 | 内容 |
| --- | --- |
| 保存先 | データベース（新表 `jecblog_images`、`varbinary(max)`）。同じ DB を使う全 PC で同じ画像が見える |
| 形式 | JPEG / PNG / GIF / WebP。**ファイル先頭のシグネチャで判定**し、送信側の Content-Type・ファイル名は信用しない。SVG・HTML 等は 415 |
| サイズ | 1枚 2MB まで（超過は 413） |
| 上限 | 1ユーザーにつき直近24時間で30枚まで（超過は 429）。DB 肥大化対策 |
| 利用先 | プロフィール画像（avatarUrl）・記事サムネイル（coverImageUrl）。従来の HTTP/HTTPS 画像 URL 入力もそのまま使える |
| 公開範囲 | 画像 URL を知っていれば誰でも表示可（アバター・サムネイルは公開情報のため）。URL は推測できない32桁の乱数 |

## API

`POST /api/images`（ログイン必須、`multipart/form-data`、パート名 `file`）

- 201：`{ url: "/api/images/{token}", contentType, size }`、Location ヘッダー付き。`url` をそのまま avatarUrl / coverImageUrl に保存する。
- 400 `IMAGE_REQUIRED`（ファイルなし・空）、413 `IMAGE_TOO_LARGE`、415 `IMAGE_TYPE_UNSUPPORTED`、429 `IMAGE_QUOTA_EXCEEDED`、401（未ログイン）。

`GET /api/images/{token}`（Guest 可）

- 200：画像本体。`Content-Type` は保存時に判定した型、`X-Content-Type-Options: nosniff`、`Content-Security-Policy: default-src 'none'; sandbox`、`Cache-Control: max-age=31536000, public, immutable`（同じ token の内容は変わらない）。
- 404 `IMAGE_NOT_FOUND`（存在しない・形式不正な token）。

avatarUrl / coverImageUrl の検証（`ImageUrls`）：絶対 HTTP/HTTPS URL（認証情報なし）または `/api/images/` ＋ 小文字16進32桁のみ許可。他の相対パス・`//host`・`javascript:` 等は 400。

## 画面

- プロフィール編集・記事編集（サムネイル画像）に「画像をアップロード」ボタン。選択した時点で形式・2MB を事前確認し、アップロード成功で URL 欄に `/api/images/…` が入りプレビューされる。保存ボタンを押すまでプロフィール・記事は変わらない。
- アップロード中は保存ボタンを無効化。失敗時は入力内容を保持し、日本語のエラーを表示する。
- URL 欄は相対パスを受け付けるため `type="text" inputmode="url"` に変更。

## 既知の制限

- 差し替え・クリアした古い画像や、アップロード後に保存しなかった画像は DB に残る（自動削除なし）。24時間30枚の上限で増加量を抑えている。
- 画像の縮小・EXIF 除去は行わない（アップロードしたバイト列をそのまま保存・配信）。スマートフォン写真は位置情報を含む場合がある。
- ユーザー削除 API はないが、ユーザー行が削除された場合は FK の ON DELETE CASCADE で画像も削除される。

## 自動検証

- backend：`ImageIntegrationTests`（4形式の保存と配信ヘッダー、送信 Content-Type の無視、未ログイン 401、非画像・空・パートなし・2MB 境界、不正 token 404、24時間上限とユーザー別、avatar/cover への保存と不正パス拒否）。SQL Server 方言で `data` 列が `varbinary(max)` になることを Hibernate メタデータで確認済み。
- frontend：`imageUrl.test.js`（アップロードパスの許可・不正パス拒否、ファイル事前確認、413 の表示）、`tests/article-editor.browser.mjs`（非画像の事前拒否、サーバー拒否時に URL 不変、成功→プレビュー→公開保存→詳細表示）、`tests/site-ui.browser.mjs`（アバターのアップロード→保存→マイページ表示）。
