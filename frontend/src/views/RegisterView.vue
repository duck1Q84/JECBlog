<script setup>
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { register } from '../api/auth'
import { errorMessage } from '../api/client'
const router = useRouter(), route = useRoute()
const form = reactive({ displayName: '', email: '', password: '', confirmation: '' })
const busy = ref(false), showPassword = ref(false), error = ref('')
const redirectQuery = computed(() => {
  const target = route.query.redirect
  return typeof target === 'string' && target.startsWith('/') && !target.startsWith('//') ? { redirect: target } : {}
})
async function submit(event) {
  if (busy.value) return
  error.value = ''
  const displayName = form.displayName.trim(), email = form.email.trim()
  if (!displayName || displayName.length > 100) {
    error.value = '表示名は1〜100文字で入力してください。'; return
  }
  const emailInput = event.target.elements.namedItem('email')
  if (!email || email.length > 254 || !emailInput.validity.valid) {
    error.value = '有効なメールアドレスを入力してください（254文字以内）。'; return
  }
  if (!form.password.trim() || form.password.length < 8 || form.password.length > 72 || new TextEncoder().encode(form.password).length > 72) {
    error.value = 'パスワードは8〜72文字、UTF-8で72バイト以内にしてください。'; return
  }
  if (form.password !== form.confirmation) {
    error.value = 'パスワードと確認用パスワードが一致しません。'; return
  }
  busy.value = true
  try {
    await register({ displayName, email, password: form.password })
    form.password = ''; form.confirmation = ''
    await router.replace({ name: 'login', query: { ...redirectQuery.value, registered: '1' } })
  } catch (e) {
    error.value = e.response?.status === 409 ? 'このメールアドレスは既に登録されています。別のアドレスを使用するか、ログインしてください。' : errorMessage(e)
  } finally { busy.value = false }
}
</script>
<template>
  <main class="registration-page ui-page ui-auth">
    <section class="registration-card" aria-labelledby="register-heading">
      <h1 id="register-heading">新規登録</h1>
      <p class="help">アカウントを作成して、技術の知見を共有しましょう。</p>
      <p v-if="error" role="alert">{{ error }}</p>
      <form novalidate @submit.prevent="submit" :aria-busy="busy">
        <fieldset :disabled="busy">
          <label for="display-name">表示名<input id="display-name" v-model="form.displayName" name="displayName" autocomplete="nickname" maxlength="100" required placeholder="表示名を入力"></label>
          <label for="register-email">メールアドレス<input id="register-email" v-model.trim="form.email" name="email" type="email" autocomplete="username" maxlength="254" required placeholder="メールアドレスを入力"></label>
          <label for="register-password">パスワード<input id="register-password" v-model="form.password" name="password" :type="showPassword ? 'text' : 'password'" autocomplete="new-password" minlength="8" maxlength="72" required aria-describedby="password-help"></label>
          <p id="password-help" class="help">8〜72文字、UTF-8で72バイト以内（日本語などは複数バイトになります）。</p>
          <label for="password-confirmation">パスワード確認<input id="password-confirmation" v-model="form.confirmation" name="confirmation" :type="showPassword ? 'text' : 'password'" autocomplete="new-password" maxlength="72" required></label>
          <button class="visibility" type="button" :aria-pressed="showPassword" @click="showPassword = !showPassword">{{ showPassword ? 'パスワードを隠す' : 'パスワードを表示' }}</button>
          <button class="register-submit" type="submit">{{ busy ? '登録中…' : '新規登録' }}</button>
        </fieldset>
      </form>
      <p class="login-link"><RouterLink :to="{ name: 'login', query: redirectQuery }">ログインはこちら</RouterLink></p>
    </section>
  </main>
</template>
<style scoped>
.registration-page { max-width:590px; margin:48px auto; padding:0 20px; }
.registration-card { background:white; border:1px solid #aab9ce; border-radius:48px; padding:32px 48px; }
h1,.login-link { text-align:center; }h1 { margin:0 0 32px; }
label { margin:24px 0 12px; font-weight:600; }input { border:1px solid #aab9ce; border-radius:6px; font-weight:400; }
.help { color:#536277; font-size:13px; }.visibility { font-size:14px; background:white; }
button { border:1px solid #8baade; border-radius:6px; color:#263443; }.register-submit { width:100%; margin-top:24px; background:#edf4ff; }
.login-link { margin-top:24px; }[role=alert] { overflow-wrap:anywhere; }
@media(max-width:600px) { .registration-page { margin:24px auto; }.registration-card { padding:28px 20px; border-radius:28px; } }
</style>