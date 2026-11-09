# 記事作成・編集ページの検証

## 実装

- /articles/new：ログイン必須。既存MyArticleViewを作成・編集・詳細で共用。
- /articles/:id/edit：本人のみ編集。サーバー側の所有者検証も従来どおり。
- Category / TagはGET /api/categories、GET /api/tagsから取得。カテゴリは既存DTOに合わせ任意、タグは最大50件・重複除外。
- POST /api/articlesとPUT /api/articles/{id}を共通Axios経由で呼ぶ。authorId/userIdは送らない。
- 下書き保存もタイトル1〜200文字、空白のみでない本文・最大100000文字を検証。
- 入力・プレビュー切替。詳細と同じMarkdownContentを使用。
- markdown-it（HTML無効）→highlight.js→DOMPurifyで表示。危険なリンク、スクリプト、画像埋込みを許可しない。
- 未保存時はページ移動・再読み込みに警告。401後の入力はメモリ内で同じユーザーの再ログイン後に復元（ページ全体の再読み込み・タブ終了では消える）。
- 保存中はフォーム無効化。失敗時は入力保持。成功後は詳細へ遷移し、保存結果を表示。
- Wireframeの左側編集＋右側Markdownヘルプを採用。タグはスクロール可能なチェックボックス、スマートフォンでは縦配置。

## 自動検証（2026-11-09）

```powershell
cd backend
.\mvnw.cmd -B -ntp test
cd ..\frontend
$env:PATH = 'Z:\tools\nodejs;' + $env:PATH
npm.cmd run build
node --test src/topPageState.test.js
node tests/article-editor.browser.mjs
node tests/top-page.browser.mjs
```

後端121件成功。build成功。URL状態5件成功。記事編集とTOPのブラウザーテスト成功。
ブラウザーテストはローカルEdgeと模擬APIのみ。学校DBへデータを書き込まない。
記事テストは分類取得、必須入力、Markdown表・リスト・コード強調・XSS、草稿、公開・編集、他人編集拒否、Guest公開閲覧／草稿拒否、保存失敗、離脱警告、401復帰、モバイル幅を検証する。
画面キャプチャはbackend/target/article-editor-browser（Git対象外）。

## 実APIの手動確認

1. 正しい既存DB環境変数とJWT_SECRETでバックエンドを起動する。DDL設定validateを変更しない。
2. frontendでnpm.cmd run dev。未ログインで /articles/new を開き、ログインへ遷移してログイン後に戻ることを確認。
3. タイトル、カテゴリ、複数タグ、Markdownを入力。カテゴリ・タグが空の場合は既存データを確認する（このタスクでは分類作成API・DB投入は行わない）。
4. 見出し、リスト、表、httpsリンク、言語付きコードブロックをプレビュー。HTML/scriptやjavascriptリンクが実行されないことを確認。
5. 下書き保存。詳細に保存成功が表示され、MyPageにDRAFTがあることを確認。別の未ログインブラウザーでは同じURLが404になることを確認。
6. /articles/{id}/editで本文・カテゴリ・タグを変更し公開。保存後の詳細がMarkdown表示され、Guestで読めることを確認。
7. 編集画面で状態をDRAFTにして「変更を保存」。再びGuestから閲覧できないことを確認。
8. 別ユーザーで他人の公開記事編集URLを開き、編集フォームが出ないことを確認。APIへ直接PUTしても403になる（既存後端テストあり）。
9. 空白だけのタイトル・本文で保存できないこと、未保存で移動すると警告されることを確認。
10. 開発ツールで通信を一時停止して保存し、エラー後も入力が残ることを確認。通信復帰後再送。

## 制限・残課題

実SQL ServerでのブラウザーE2Eは未実施。画像アップロード、Like / Comment UI、Admin、独立Rankingは対象外。
npm auditは既存依存のfollow-redirects、source-map-js、Viteに計3件のhighを報告。新規Markdown依存には報告なし。本タスクでは無関係な依存更新を行っていない。

参考：
- https://github.com/markdown-it/markdown-it/blob/master/docs/usage.md
- https://github.com/cure53/DOMPurify