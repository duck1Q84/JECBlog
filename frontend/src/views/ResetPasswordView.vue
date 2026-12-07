<script setup>
import { onMounted, reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { verifyPasswordReset, confirmPasswordReset } from '../api/auth'
import { errorMessage } from '../api/client'
import { passwordError } from '../passwordRules'
import { useAuthStore } from '../stores/auth'
const route = useRoute(), router = useRouter(), auth = useAuthStore()
const form = reactive({ password: '', confirmation: '' })
// checking → ready | invalid | failed (network or server error; can retry)
const state = ref('checking'), busy = ref(false), showPassword = ref(false), error = ref('')
let token = ''
const invalid = e => e.response?.data?.code === 'RESET_TOKEN_INVALID'
async function check() {
  state.value = 'checking'; error.value = ''
  if (!token) { state.value = 'invalid'; return }
  try { await verifyPasswordReset(token); state.value = 'ready' }
  catch (e) { state.value = invalid(e) || e.response?.status === 400 ? 'invalid' : 'failed'; error.value = errorMessage(e) }
}
async function submit() {
  if (busy.value) return
  error.value = passwordError(form.password, form.confirmation)
  if (error.value) return
  busy.value = true
  try {
    await confirmPasswordReset(token, form.password)
    form.password = ''; form.confirmation = ''
    // Every existing session was revoked by the server; drop this browser's one too.
    auth.clear()
    await router.replace({ name: 'login', query: { reset: '1' } })
  } catch (e) {
    if (invalid(e)) state.value = 'invalid'
    error.value = errorMessage(e)
  } finally { busy.value = false }
}
onMounted(async () => {
  token = typeof route.query.token === 'string' ? route.query.token : ''
  // Keep the token in memory only: remove it from the address bar and browser history.
  if ('token' in route.query) await router.replace({ name: 'password-reset' })
  await check()
})
</script>
<template>
  <main class="ui-page ui-auth reset-page"><h1>新しいパスワードの設定</h1>
    <p v-if="state === 'checking'" role="status">リンクを確認しています…</p>
    <template v-else-if="state === 'invalid'">
      <p role="alert">このリンクは無効か、有効期限が切れています。リンクは30分間・1回のみ有効です。新しいメールを送信してください。</p>
      <p><RouterLink :to="{ name: 'password-forgot' }">再設定メールを送信する</RouterLink></p>
    </template>
    <template v-else-if="state === 'failed'">
      <p role="alert">{{ error }}</p>
      <button type="button" @click="check">再試行</button>
    </template>
    <template v-else>
      <p>新しいパスワードを入力してください。設定後は、ログイン中のすべての端末からログアウトされます。</p>
      <p v-if="error" role="alert">{{ error }}</p>
      <form novalidate :aria-busy="busy" @submit.prevent="submit">
        <fieldset :disabled="busy">
          <label>新しいパスワード<input v-model="form.password" data-testid="reset-password" :type="showPassword ? 'text' : 'password'" autocomplete="new-password" minlength="8" maxlength="72" required aria-describedby="reset-password-help"></label>
          <p id="reset-password-help" class="help">8〜72文字、UTF-8で72バイト以内（日本語などは複数バイトになります）。</p>
          <label>新しいパスワード（確認）<input v-model="form.confirmation" data-testid="reset-confirmation" :type="showPassword ? 'text' : 'password'" autocomplete="new-password" maxlength="72" required></label>
          <button class="visibility" type="button" :aria-pressed="showPassword" @click="showPassword = !showPassword">{{ showPassword ? 'パスワードを隠す' : 'パスワードを表示' }}</button>
          <button class="register-submit" type="submit" data-testid="reset-submit">{{ busy ? '設定中…' : 'パスワードを設定' }}</button>
        </fieldset>
      </form>
    </template>
    <p><RouterLink :to="{ name: 'login' }">ログイン画面に戻る</RouterLink></p>
  </main>
</template>
