<script setup>
import { ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from './stores/auth'
import { changeTopQuery } from './topPageState'
const auth = useAuthStore(), router = useRouter(), route = useRoute()
const keyword = ref(''), notice = ref('')
watch(() => route.query.q, q => { keyword.value = String(Array.isArray(q) ? q[0] : q ?? '') }, { immediate: true })
function search() {
  router.push({ path: '/', query: changeTopQuery(route.path === '/' ? route.query : {}, { q: keyword.value.trim() }) })
}
function logout() { auth.clear(); router.push('/') }
</script>
<template>
  <header class="site-header">
    <RouterLink class="logo" to="/">JECBlog</RouterLink>
    <form class="header-search" role="search" @submit.prevent="search">
      <input v-model="keyword" type="search" maxlength="200" aria-label="記事タイトル・本文を検索" placeholder="記事タイトル・本文を検索...">
      <button type="submit">検索</button>
    </form>
    <nav class="header-links" aria-label="メインナビゲーション">
      <template v-if="auth.isAuthenticated">
        <button type="button" @click="logout">ログアウト</button>
        <RouterLink to="/mypage">マイページ</RouterLink>
        <button type="button" @click="notice = '記事作成画面は準備中です。'">記事を書く</button>
      </template>
      <template v-else>
        <RouterLink to="/login">ログイン</RouterLink>
        <button type="button" @click="notice = '新規登録画面は準備中です。'">新規登録</button>
      </template>
    </nav>
  </header>
  <div v-if="notice" class="header-notice" role="status">{{ notice }} <button @click="notice = ''" aria-label="お知らせを閉じる">×</button></div>
  <RouterView />
</template>
<style scoped>
.site-header { display:flex; align-items:center; gap:24px; padding:12px 22px; background:#f4f7fb; border:1px solid #aab4c2; border-radius:10px; }
.logo { font-size:26px; font-weight:750; text-decoration:none; color:#263443; margin-right:auto; }
.header-search { display:flex; flex:0 1 490px; gap:6px; }
.header-search input { margin:0; min-width:0; background:white; border:1px solid #aab4c2; border-radius:6px; }
.header-search button { flex-shrink:0; white-space:nowrap; border:1px solid #85a7df; border-radius:6px; background:#edf4ff; }
.header-links { display:flex; gap:18px; padding:0; border:0; background:transparent; margin-left:auto; }
.header-links a,.header-links button { text-decoration:none; color:#263443; white-space:nowrap; border:1px solid #aab4c2; border-radius:6px; background:white; padding:9px 20px; margin:0; }
.header-notice { padding:10px 22px; background:#edf4ff; }
@media(max-width:900px) { .site-header { flex-wrap:wrap; gap:12px; } .header-search { order:3; flex-basis:100%; } .header-links { gap:8px; flex-wrap:wrap; } .header-links a,.header-links button { padding:8px; font-size:14px; } }
</style>
