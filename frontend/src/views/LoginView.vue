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
  <main><h1>登录</h1><p>使用已注册的账号进入 MyPage。</p>
    <p v-if="route.query.registered === '1'" role="status">登録が完了しました。メールアドレスとパスワードでログインしてください。</p>
    <p v-if="error" role="alert">{{ error }}</p>
    <form @submit.prevent="submit">
      <label>邮箱<input v-model="form.email" type="email" autocomplete="username" required maxlength="254"></label>
      <label>密码<input v-model="form.password" type="password" autocomplete="current-password" required></label>
      <button :disabled="busy">{{ busy ? '登录中…' : '登录' }}</button>
    </form>
    <p><RouterLink :to="{ name: 'register', query: route.query.redirect ? { redirect: route.query.redirect } : {} }">新規登録はこちら</RouterLink></p>
  </main>
</template>
