<script setup>
import { ref } from 'vue'
import { RouterLink } from 'vue-router'
import { requestPasswordReset } from '../api/auth'
import { errorMessage } from '../api/client'
const email = ref(''), busy = ref(false), sent = ref(''), error = ref('')
async function submit(event) {
  if (busy.value) return
  error.value = ''
  const value = email.value.trim()
  if (!value || value.length > 254 || !event.target.elements.namedItem('email').validity.valid) {
    error.value = '有効なメールアドレスを入力してください（254文字以内）。'; return
  }
  busy.value = true
  try {
    await requestPasswordReset(value)
    // The server answers the same way for unregistered addresses, so this message never confirms an account.
    sent.value = value
  } catch (e) { error.value = errorMessage(e) }
  finally { busy.value = false }
}
</script>
<template>
  <main class="ui-page ui-auth forgot-page"><h1>パスワード再設定</h1>
    <template v-if="!sent">
      <p>登録済みのメールアドレスを入力してください。パスワード再設定用のリンクをお送りします。</p>
      <p v-if="error" role="alert">{{ error }}</p>
      <form novalidate :aria-busy="busy" @submit.prevent="submit">
        <label>メールアドレス<input v-model="email" name="email" data-testid="reset-email" type="email" autocomplete="username" required maxlength="254"></label>
        <button :disabled="busy">{{ busy ? '送信中…' : '再設定メールを送信' }}</button>
      </form>
    </template>
    <p v-else class="reset-sent" role="status">
      {{ sent }} が登録されている場合、パスワード再設定用のリンクを送信しました。メールに記載のリンクから30分以内に手続きしてください。<br>
      メールが届かない場合は、迷惑メールフォルダを確認するか、しばらくしてから再度お試しください。
    </p>
    <p><RouterLink :to="{ name: 'login' }">ログイン画面に戻る</RouterLink></p>
  </main>
</template>
