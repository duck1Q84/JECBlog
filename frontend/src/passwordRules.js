// Same rules as the backend: 8-72 characters, at most 72 UTF-8 bytes (BCrypt limit), not only spaces.
export function passwordError(password, confirmation) {
  if (!password.trim() || password.length < 8 || password.length > 72 || new TextEncoder().encode(password).length > 72) {
    return 'パスワードは8〜72文字、UTF-8で72バイト以内にしてください。'
  }
  if (password !== confirmation) return 'パスワードと確認用パスワードが一致しません。'
  return ''
}
