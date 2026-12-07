<script setup>
import { ref, watch } from 'vue'
import UiIcon from './components/UiIcon.vue'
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
  <header v-if="!route.meta.adminLayout" class="site-header">
    <div class="header-inner">
    <RouterLink class="logo" to="/"><UiIcon name="book"/><span>JECBlog</span></RouterLink>
    <form class="header-search" role="search" @submit.prevent="search">
      <button type="submit" aria-label="記事を検索"><UiIcon name="search"/></button>
      <input v-model="keyword" type="search" maxlength="200" aria-label="記事タイトル・本文を検索" placeholder="記事タイトル・本文を検索...">
    </form>
    <nav class="header-links" aria-label="メインナビゲーション">
      <RouterLink class="ranking-link" to="/ranking"><UiIcon name="chart"/>ランキング</RouterLink>
      <template v-if="auth.isAuthenticated">
        <RouterLink class="write-link" to="/articles/new"><UiIcon name="pencil"/>記事を書く</RouterLink>
        <RouterLink to="/mypage"><UiIcon name="user"/>マイページ</RouterLink>
        <button type="button" @click="logout"><UiIcon name="logout"/>ログアウト</button>
      </template>
      <template v-else>
        <RouterLink to="/login">ログイン</RouterLink>
        <RouterLink class="write-link" to="/register">新規登録</RouterLink>
      </template>
    </nav>
    </div>
  </header>
  <div v-if="notice" class="header-notice" role="status">{{ notice }} <button @click="notice = ''" aria-label="お知らせを閉じる">×</button></div>
  <RouterView />
</template>
<style scoped>
.site-header { position:relative; z-index:1; background:#fff; border-bottom:1px solid #d7e3f4; box-shadow:0 2px 9px #1b4b8610; color:#0e1833; }
.header-inner { box-sizing:border-box; max-width:1440px; margin:0 auto; padding:10px 24px; min-height:66px; display:flex; align-items:center; gap:32px; }
.logo { display:inline-flex; align-items:center; gap:10px; flex-shrink:0; font-size:27px; font-weight:750; letter-spacing:-.6px; text-decoration:none; color:#0e1833; }
.logo .ui-icon { color:#0861ff; fill:#0861ff; stroke:white; stroke-width:.8; width:38px; height:34px; }
.header-search { display:flex; align-items:center; flex:0 1 450px; min-width:160px; margin-left:48px; height:42px; border:1px solid #cbdaf0; border-radius:8px; background:#f7faff; overflow:hidden; }
.header-search:focus-within { border-color:#246bff; box-shadow:0 0 0 3px #e5eeff; }
.header-search input { margin:0; padding:9px 12px 9px 0; min-width:0; border:0; outline:0; background:transparent; color:#152342; font-size:14px; }
.header-search input::placeholder { color:#657590; }
.header-search button { display:grid; place-items:center; align-self:stretch; padding:0 13px; border:0; background:transparent; color:#101d39; }
.header-links { display:flex; align-items:center; gap:14px; padding:0; border:0; background:transparent; margin-left:auto; }
.header-links a,.header-links button { display:inline-flex; align-items:center; justify-content:center; gap:9px; min-height:42px; box-sizing:border-box; text-decoration:none; color:#101a34; white-space:nowrap; border:1px solid #c4d3eb; border-radius:8px; background:white; padding:8px 17px; margin:0; font-size:15px; font-weight:650; transition:background .15s,border-color .15s; }
.header-links a:hover,.header-links button:hover { background:#f1f6ff; border-color:#7da9f9; }
.header-links .ranking-link.router-link-active { background:#eaf2ff; border-color:#7da9f9; color:#0755db; }
.header-links .write-link { background:#0861ff; border-color:#0861ff; color:white; box-shadow:0 2px 4px #0861ff18; }
.header-links .write-link:hover { background:#004de0; border-color:#004de0; }
.site-header a:focus-visible,.site-header button:focus-visible { outline:3px solid #93b9fa; outline-offset:3px; }
.header-notice { padding:10px 24px; background:#edf4ff; }
@media(max-width:1180px) { .header-inner { gap:20px; }.header-search { margin-left:0; }.header-links { gap:8px; }.header-links a,.header-links button { padding:8px 12px; font-size:14px; } }
@media(max-width:980px) { .header-inner { flex-wrap:wrap; gap:14px; }.header-search { order:3; flex-basis:100%; }.header-links { margin-left:auto; } }
@media(max-width:600px) {
  .header-inner { padding:12px 18px; gap:12px; }.logo { font-size:25px; }
  .header-links { width:100%; order:3; gap:8px; }.header-links a,.header-links button { flex:1; padding:8px 6px; font-size:12px; gap:5px; }
  .header-search { order:2; min-width:0; }.header-links .ui-icon { width:16px; height:16px; }
}
/* Narrow phones (320–420px): the signed-in header has 4 buttons whose labels must not wrap.
   Equal columns with the icon above the label keep them inside the screen instead of widening the page. */
@media(max-width:420px) {
  .header-links { display:grid; grid-auto-flow:column; grid-auto-columns:minmax(0,1fr); gap:6px; }
  .header-links a,.header-links button { flex-direction:column; gap:2px; min-width:0; min-height:50px; padding:6px 2px; font-size:12px; }
}
</style>
