<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter, RouterLink } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { errorMessage } from '../api/client'
const auth = useAuthStore(), route = useRoute(), router = useRouter()
const form = reactive({ email: '', password: '' })
const busy = ref(false), error = ref('')
async function submit() {
  if (busy.value) return
  busy.value = true; error.value = ''
  try {
    await auth.login(form)
    form.password = ''
    const target = route.query.redirect
    await router.replace(typeof target === 'string' && target.startsWith('/') && !target.startsWith('//') ? target : '/mypage')
  } catch (e) { error.value = errorMessage(e) }
  finally { busy.value = false }
}
</script>
<template>
  <main class="ui-page ui-auth login-page"><h1>ログイン</h1><p>登録済みのアカウントでログインしてください。</p>
    <p v-if="route.query.registered === '1'" role="status">登録が完了しました。メールアドレスとパスワードでログインしてください。</p>
    <p v-if="route.query.reset === '1'" role="status">パスワードを再設定しました。新しいパスワードでログインしてください。</p>
    <p v-if="error" role="alert">{{ error }}</p>
    <form @submit.prevent="submit">
      <label>メールアドレス<input v-model="form.email" type="email" autocomplete="username" required maxlength="254"></label>
      <label>パスワード<input v-model="form.password" type="password" autocomplete="current-password" required></label>
      <button :disabled="busy">{{ busy ? 'ログイン中…' : 'ログイン' }}</button>
    </form>
    <p class="forgot-link"><RouterLink :to="{ name: 'password-forgot' }">パスワードをお忘れの方はこちら</RouterLink></p>
    <p><RouterLink :to="{ name: 'register', query: route.query.redirect ? { redirect: route.query.redirect } : {} }">新規登録はこちら</RouterLink></p>
  </main>
</template>
