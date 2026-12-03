<script setup>
import { onMounted, ref } from 'vue'
import { RouterLink, RouterView, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { errorMessage } from '../api/client'
import UiIcon from '../components/UiIcon.vue'
const auth = useAuthStore(), router = useRouter()
const checking = ref(true), allowed = ref(false), denied = ref(false), error = ref(''), menuOpen = ref(false)
async function check() {
  checking.value = true; allowed.value = false; denied.value = false; error.value = ''
  try { const user = await auth.loadProfile(); allowed.value = user.role === 'ADMIN'; denied.value = !allowed.value }
  catch (e) { if(e.response?.status === 403) denied.value = true; else if(e.response?.status !== 401) error.value = errorMessage(e) }
  finally { checking.value = false }
}
function logout() { auth.clear(); router.replace('/') }
onMounted(check)
</script>
<template>
  <main v-if="!allowed" class="ui-page admin-access">
    <RouterLink to="/">JECBlog</RouterLink>
    <p v-if="checking" role="status">管理者権限を確認しています…</p>
    <section v-else-if="denied" class="panel"><h1>403 アクセス権限がありません</h1><p>このページは管理者専用です。</p><RouterLink to="/">ブログに戻る</RouterLink></section>
    <section v-else-if="error" class="panel"><p role="alert">{{ error }}</p><button @click="check">再試行</button></section>
  </main>
  <div v-else class="admin-shell">
    <aside class="admin-sidebar">
      <div class="admin-brand-row"><RouterLink class="admin-logo" to="/"><UiIcon name="book"/>JECBlog</RouterLink><button class="menu-toggle" :aria-expanded="menuOpen" aria-controls="admin-navigation" @click="menuOpen = !menuOpen">{{ menuOpen ? 'メニューを閉じる' : 'メニュー' }}</button></div>
      <p class="admin-label">管理者コンソール</p>
      <nav id="admin-navigation" class="admin-navigation" :class="{ open: menuOpen }" aria-label="管理メニュー">
        <RouterLink class="dashboard-link" to="/admin" @click="menuOpen = false"><UiIcon name="chart"/>ダッシュボード</RouterLink>
        <RouterLink class="users-link" to="/admin/users" @click="menuOpen = false">ユーザー管理</RouterLink>
        <RouterLink class="articles-link" to="/admin/articles" @click="menuOpen = false">記事管理</RouterLink>
        <RouterLink class="comments-link" to="/admin/comments" @click="menuOpen = false">コメント管理</RouterLink>
        <RouterLink class="categories-link" to="/admin/categories" @click="menuOpen = false">カテゴリ管理</RouterLink>
        <RouterLink class="tags-link" to="/admin/tags" @click="menuOpen = false">タグ管理</RouterLink>
        <div class="admin-nav-footer"><RouterLink to="/">ブログに戻る</RouterLink><button @click="logout"><UiIcon name="logout"/>ログアウト</button></div>
      </nav>
    </aside>
    <main class="admin-content ui-page"><RouterView/></main>
  </div>
</template>
<style scoped>
.admin-shell{display:grid;grid-template-columns:252px minmax(0,1fr);min-height:100vh;background:var(--ui-bg);color:var(--ui-text)}
.admin-sidebar{position:sticky;top:0;align-self:start;height:100vh;box-sizing:border-box;overflow-y:auto;padding:28px 20px;background:white;border-right:1px solid var(--ui-border)}
.admin-logo{display:flex;align-items:center;gap:10px;color:#0e1833;font-size:27px;font-weight:750;letter-spacing:-.6px;text-decoration:none}.admin-logo .ui-icon{color:#0861ff;fill:#0861ff;stroke:white;stroke-width:.8;width:38px;height:34px}
.admin-label{font-size:12px;color:var(--ui-muted);margin:14px 10px 28px}.admin-navigation{display:flex;flex-direction:column;align-items:stretch;gap:8px;padding:0;border:0;background:none}
.admin-navigation a,.admin-navigation button{display:flex;align-items:center;gap:10px;justify-content:space-between;text-decoration:none;border:0;border-radius:10px;padding:12px;color:var(--ui-text);font-size:14px;background:none;margin:0;text-align:left;min-height:44px;font-weight:600}
.admin-navigation .dashboard-link{justify-content:flex-start}.admin-navigation .dashboard-link.router-link-exact-active,.admin-navigation .users-link.router-link-active,.admin-navigation .articles-link.router-link-active,.admin-navigation .comments-link.router-link-active,.admin-navigation .categories-link.router-link-active,.admin-navigation .tags-link.router-link-active{background:#eaf2ff;color:var(--ui-primary);justify-content:flex-start}.admin-navigation button:disabled{opacity:1;color:#8793a5;cursor:not-allowed}.admin-navigation small{font-size:10px;background:#f2f5f9;padding:2px 6px;border-radius:5px;white-space:nowrap}
.admin-nav-footer{display:grid;gap:8px;border-top:1px solid var(--ui-border);margin-top:28px;padding-top:16px}.admin-nav-footer button{justify-content:flex-start}
.admin-navigation a:hover,.admin-nav-footer button:hover{background:#edf4ff}.admin-shell :is(a,button):focus-visible{outline:3px solid #99c0ff;outline-offset:2px}
.admin-content.ui-page{width:100%;max-width:1280px;margin:0 auto;padding:40px 32px 64px;min-width:0}.menu-toggle{display:none}.admin-access{max-width:800px}
@media(max-width:900px){.admin-shell{grid-template-columns:1fr}.admin-sidebar{position:static;height:auto;padding:16px 20px;border-right:0;border-bottom:1px solid var(--ui-border)}.admin-brand-row{display:flex;align-items:center;justify-content:space-between;gap:12px}.menu-toggle{display:block;background:white;border:1px solid var(--ui-border);border-radius:9px;min-height:42px;color:var(--ui-text);font-size:12px}.admin-label{margin:8px 0 0}.admin-navigation{display:none;margin-top:16px}.admin-navigation.open{display:flex}.admin-content.ui-page{padding:28px 20px 48px}}
@media(max-width:480px){.admin-content.ui-page{padding:24px 16px}.admin-logo{font-size:24px}.admin-sidebar{padding:16px}}
</style>
