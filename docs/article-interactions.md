# 記事詳細：いいね・コメント・返信

## 実装とAPI

既存MyArticleViewの詳細表示のみ拡張。MarkdownContentの安全な描画を維持。
ArticleLike / ArticleCommentsは共通Axios、Pinia Auth Store、Vue Routerを使用する。

追加API：GET /api/articles/{articleId}/likes/me

- JWT必須。200の本文は {"liked":true} または {"liked":false}。
- userIdパラメーターは使用しない。存在しない記事・他人の草稿は404、Guestは401。
- 既存テーブルとLikeRepositoryの複合キー検索を利用。Entity・DDL・DB設定変更なし。

既存のcount、POST/DELETE likes、GET/POST comments、DELETE commentsを再利用。
点赞の更新後はcount/meを再取得し、失敗時は表示を推測で変更せず再読み込みを案内する。
コメントは本文1〜2000文字。返信時のみ親IDを指定し、userIdを送信しない。
本人だけ削除ボタンを表示し、後端も権限を検証する。軟削除後も返信を残す。
コメントはVueのテキスト補間で描画し、HTMLを実行しない。

返信の表示は親→子の反復走査。重複IDは1件にまとめ、存在しない親・自己参照・循環も取りこぼさず表示。
深さ4段階でインデントを止め、親コメント番号を表示する。

## 検証結果

- backend .\mvnw.cmd -B -ntp test：123件成功（既存121＋likes/me関連2件）、失敗・エラー・スキップ0。
- frontend npm.cmd run build：成功。
- node --test src/commentThreads.test.js：3件成功（削除親、孤児・循環・重複、10000階層）。
- node tests/article-interactions.browser.mjs：成功。
- 既存article-editor / register / top-pageブラウザーテスト：成功。
- git diff --check：成功。

ブラウザー自動テストはEdgeと模擬API。SQL Server実機での今回のUI検証は未実施。
学校DBへ直接SQL・DDL・データ削除を実行していない。H2テストは隔離されたテストスキーマのみ。

## 実ブラウザー確認手順

1. 既存のSOTSU / 25jn01_G08環境で後端を起動。接続設定やvalidateを変更しない。frontendでnpm.cmd run dev。
2. Guestで公開記事詳細を開く。Markdown、いいね数、コメントを確認。いいねボタンを押すとログイン案内が出る。投稿欄・削除ボタンはない。
3. Aliceでログインし同じ記事へ。いいね→数増加、再読み込み→いいね済み維持、取消→数減少を確認。
4. Aliceで親コメントを投稿。Bobでそのコメントへ返信し、parentCommentId付きのPOSTが送られることを開発ツールで確認する。
5. BobにはAliceの削除ボタンがなく、Aliceには自分の削除ボタンがあることを確認。
6. Aliceで親を削除し、「このコメントは削除されました。」が1回だけ表示されること、作者・返信／削除ボタンがないこと、時刻とBobの返信が残ることを確認。未削除の子返信への返信は引き続き可能。
7. 不存在記事、GuestまたはBobからAliceのDRAFTは404となり、互动UIが表示されないことを確認。
8. 開発ツールで通信失敗を再現し、いいねの状態が誤って変わらないこと、コメント入力が残ること、再読み込みで復旧することを確認。
9. 連続クリック、空白コメント、2000文字上限、コメント0件、スマートフォン幅を確認。

今回対象外：Admin、独立Ranking、Bookmark、通知、コメントへのいいね。新しい記事詳細ページは作成していない。
## 削除済みコメントの操作制限

削除済み親への新しい返信と本人による再削除は404 COMMENT_NOT_FOUND。既存の他人コメント削除403は維持。APIの削除済み本文は従来どおり[deleted]、UIはhiddenを見て指定の日本語文言だけを表示する。選択中の返信先が再取得時に削除済みなら選択を解除する。
