<script setup>
import { RouterLink, RouterView, useRouter } from 'vue-router'
import { useAuthStore } from './stores/auth'
const auth = useAuthStore()
const router = useRouter()
function logout() { auth.clear(); router.push('/login') }
</script>
<template>
  <nav aria-label="主导航">
    <RouterLink to="/">JECBlog</RouterLink>
    <RouterLink to="/mypage">MyPage</RouterLink>
    <button v-if="auth.isAuthenticated" type="button" @click="logout">退出登录</button>
    <RouterLink v-else to="/login">登录</RouterLink>
  </nav>
  <RouterView />
</template>
