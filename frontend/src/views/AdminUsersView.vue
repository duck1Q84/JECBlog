<script setup>
import { ref, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter, RouterLink } from 'vue-router'
import { getAdminUsers } from '../api/adminUsers'
import { errorMessage } from '../api/client'
import '../assets/admin-users.css'
const route=useRoute(), router=useRouter(), q=ref(''), role=ref(''), enabled=ref(''), result=ref(null), loading=ref(false), error=ref('')
let generation=0
const date=v=>new Date(v+'Z').toLocaleString('ja-JP',{timeZone:'Asia/Tokyo'})
async function load() {
  const current=++generation; loading.value=true; error.value=''; result.value=null
  q.value=String(route.query.q||''); role.value=String(route.query.role||''); enabled.value=String(route.query.enabled||'')
  try { const data=await getAdminUsers({ q:q.value||undefined,role:role.value||undefined,enabled:enabled.value||undefined,page:route.query.page||0,size:10 }); if(current===generation)result.value=data }
  catch(e){if(current===generation)error.value=errorMessage(e)} finally{if(current===generation)loading.value=false}
}
function search(){router.push({query:{...(q.value.trim()?{q:q.value.trim()}:{}),...(role.value?{role:role.value}:{}),...(enabled.value?{enabled:enabled.value}:{})}})}
function page(n){router.push({query:{...route.query,page:n}})}
watch(()=>route.fullPath,load,{immediate:true})
onBeforeUnmount(()=>{generation++})
</script>
<template>
  <div class="admin-users"><h1>ユーザー管理</h1><p class="muted">登録ユーザーを検索し、権限とアカウント状態を確認できます。</p>
    <form class="admin-filter panel" @submit.prevent="search">
      <label>表示名・メールアドレス<input v-model="q" maxlength="100" placeholder="キーワードを入力" name="q"></label>
      <label>ロール<select v-model="role" name="role"><option value="">すべて</option><option>USER</option><option>ADMIN</option></select></label>
      <label>アカウント状態<select v-model="enabled" name="enabled"><option value="">すべて</option><option value="true">有効</option><option value="false">無効</option></select></label>
      <button type="submit">検索</button><button type="button" @click="q='';role='';enabled='';search()">解除</button>
    </form>
    <p v-if="loading" role="status">ユーザーを読み込み中…</p>
    <div v-else-if="error" class="panel"><p role="alert">{{ error }}</p><button @click="load">再試行</button></div>
    <section v-else-if="result" class="panel"><p>{{ result.totalElements }} 人のユーザー</p>
      <p v-if="!result.content.length">該当するユーザーはいません。</p>
      <ul v-else class="admin-user-list"><li v-for="user in result.content" :key="user.id"><div class="user-overview"><h2>{{ user.displayName }}</h2><p>{{ user.email }}</p><div class="user-badges"><span>{{ user.role }}</span><span :class="{inactive:!user.enabled}">{{ user.enabled?'有効':'無効' }}</span></div><p class="muted">登録：{{ date(user.createdAt) }} JST ・ 投稿：{{ user.articleCount }} 件</p></div><RouterLink :to="'/admin/users/'+user.id" class="user-detail-link">詳細を見る</RouterLink></li></ul>
      <nav v-if="result.totalPages>1" class="user-pagination" aria-label="ユーザー一覧のページ"><button :disabled="result.number===0" @click="page(result.number-1)">前へ</button><span>{{ result.number+1 }} / {{ result.totalPages }}</span><button :disabled="result.number+1>=result.totalPages" @click="page(result.number+1)">次へ</button></nav>
    </section>
  </div>
</template>
