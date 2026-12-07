import axios from 'axios'

// One shared instance. Authentication handlers are installed after Pinia and router exist.
// /auth/* (login, register, password reset) never sends a token: a stale one must not block them.
const client = axios.create({ baseURL: '/api', timeout: 10000 })
export function configureAuthentication(auth, onUnauthorized) {
  client.interceptors.request.use(config => {
    if (auth.token && !config.url?.startsWith('/auth/')) config.headers.Authorization = 'Bearer ' + auth.token
    return config
  })
  client.interceptors.response.use(response => response, error => {
    if (error.response?.status === 401 && error.config?.url !== '/auth/login') {
      auth.clear()
      onUnauthorized()
    }
    return Promise.reject(error)
  })
}
const messages = {
  ARTICLE_ADMIN_DELETED: 'この記事は管理者により削除されています。再公開や再削除はできません。',
  USER_NOT_FOUND: 'ユーザーが見つかりません。', SELF_ADMIN_CHANGE: '自分自身の管理者権限の解除・アカウント無効化はできません。',
  LAST_ACTIVE_ADMIN: '最後の有効な管理者を変更することはできません。', UPDATE_CONFLICT: '他の操作と競合しました。再読み込みして確認してください。',
  ARTICLE_NOT_FOUND: '記事が見つかりません。', COMMENT_NOT_FOUND: 'コメントが見つからないか、削除されています。',
  CATEGORY_NOT_FOUND: '選択したカテゴリが見つかりません。', TAG_NOT_FOUND: '選択したタグが見つかりません。',
  CATEGORY_NAME_EXISTS: 'このカテゴリ名は既に使われています。', CATEGORY_SLUG_EXISTS: 'この slug は既に使われています。',
  TAG_NAME_EXISTS: 'このタグ名は既に使われています。', TAG_SLUG_EXISTS: 'この slug は既に使われています。',
  CATEGORY_PROTECTED: '「その他」カテゴリは削除済みカテゴリの記事の移動先のため、削除や名前の変更はできません。',
  FALLBACK_SLUG_TAKEN: '「その他」カテゴリを自動作成できません。slug「other」を別のカテゴリが使っています。先に「その他」カテゴリを作成するか、その slug を変更してください。',
  IMAGE_REQUIRED: '画像ファイルを選択してください。', IMAGE_TOO_LARGE: '画像は2MB以下にしてください。',
  IMAGE_TYPE_UNSUPPORTED: 'JPEG・PNG・GIF・WebP形式の画像を選択してください。',
  IMAGE_QUOTA_EXCEEDED: '画像のアップロードは24時間で30枚までです。時間をおいて再試行してください。',
  IMAGE_NOT_FOUND: '画像が見つかりません。',
  RESET_TOKEN_INVALID: 'このリンクは無効か、有効期限が切れています。もう一度再設定メールを送信してください。',
  FORBIDDEN: 'この操作を行う権限がありません。', UNAUTHORIZED: 'ログインが必要です。もう一度ログインしてください。',
  INVALID_CREDENTIALS: 'メールアドレスまたはパスワードが正しくありません。',
  EMAIL_ALREADY_EXISTS: 'このメールアドレスは既に登録されています。',
  INVALID_REQUEST: '入力内容を確認してください。', VALIDATION_ERROR: '入力内容を確認してください。',
  INTERNAL_ERROR: '処理に失敗しました。時間をおいて再試行してください。', REQUEST_ERROR: 'リクエストを処理できませんでした。',
}
export function errorMessage(error) {
  if (!error.response) return 'サーバーに接続できません。通信環境を確認して再試行してください。'
  const { status, data } = error.response
  if (messages[data?.code]) return messages[data.code]
  if (status === 401) return messages.UNAUTHORIZED
  if (status === 403) return messages.FORBIDDEN
  if (status === 404) return '対象のデータが見つかりません。'
  if (status === 413) return messages.IMAGE_TOO_LARGE
  if (status === 400 || status === 422) return messages.INVALID_REQUEST
  if (status === 409) return 'データが競合しています。内容を確認してください。'
  return messages.INTERNAL_ERROR
}
export default client
