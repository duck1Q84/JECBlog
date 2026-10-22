# REST Client の認証情報

パスワードは .http に直接書かず、VS Code を起動する環境から渡す。

| ファイル | 必要な環境変数 |
| --- | --- |
| 単一アカウント | JECBLOG_PASSWORD |
| Alice / Bob | JECBLOG_ALICEPASSWORD / JECBLOG_BOBPASSWORD |
| api-test.http のメール | JECBLOG_EMAIL |

その他のメール変数には既存のテスト用アカウントを設定する。個人情報を含む編集はコミットしない。

```powershell
$credential = Get-Credential -Message 'Single test account'
$env:JECBLOG_EMAIL = $credential.UserName
$env:JECBLOG_PASSWORD = $credential.GetNetworkCredential().Password
$aliceCredential = Get-Credential -Message 'Alice test account'
$env:JECBLOG_ALICEPASSWORD = $aliceCredential.GetNetworkCredential().Password
$bobCredential = Get-Credential -Message 'Bob test account'
$env:JECBLOG_BOBPASSWORD = $bobCredential.GetNetworkCredential().Password
code .
```

既に VS Code が起動中の場合は、環境変数を継承するよう終了・再起動する。REST Client の {{$processEnv ...}} を利用する。
Token は各ファイルの命名 login 応答から自動参照する。上から順に実行し、期限切れ時は再ログインする。

api-test.http の固定JWTと各 .http の固定パスワードを除去した。過去のGit履歴からは削除していない。
以前のパスワードが使用中なら変更する。JWT有効性は今回検証していない。
署名鍵の変更は全既存Tokenを無効化するため、自動では行わない。
