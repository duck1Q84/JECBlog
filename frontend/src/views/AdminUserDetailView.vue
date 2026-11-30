<script setup>
import { ref, watch, nextTick, onBeforeUnmount } from 'vue'
import { useRoute, RouterLink } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { getAdminUser, updateUserRole, updateUserStatus } from '../api/adminUsers'
import { errorMessage } from '../api/client'
import '../assets/admin-users.css'
const route=useRoute(), auth=useAuthStore(), user=ref(null), loading=ref(false), busy=ref(false), error=ref(''), success=ref(''), action=ref(null), dialog=ref(null), avatarFailed=ref(false)
let generation=0
const date=v=>new Date(v+'Z').toLocaleString('ja-JP',{timeZone:'Asia/Tokyo'})
const safeImage=v=>{try {const u=new URL(v);return ['https:','http:'].includes(u.protocol)&&!u.username&&!u.password?u.href:null}catch{return null}}
async function load(){const n=++generation;loading.value=true;error.value='';user.value=null;avatarFailed.value=false;try{const data=await getAdminUser(route.params.id);if(n===generation)user.value=data}catch(e){if(n===generation)error.value=errorMessage(e)}finally{if(n===generation)loading.value=false}}
async function ask(kind){action.value=kind;success.value='';await nextTick();dialog.value.showModal()}
function cancel(){if(!busy.value){dialog.value.close();action.value=null}}
async function save(){if(busy.value)return;busy.value=true;error.value='';const id=user.value.id; const n=generation;try{const data=action.value==='role'?await updateUserRole(id,user.value.role==='ADMIN'?'USER':'ADMIN'):await updateUserStatus(id,!user.value.enabled);if(n===generation&&String(route.params.id)===String(id)){user.value=data;success.value='変更を保存しました。対象ユーザーは再ログインが必要です。'}dialog.value?.close();action.value=null}catch(e){if(n===generation){error.value=errorMessage(e);dialog.value?.close();action.value=null}}finally{busy.value=false}}
watch(()=>route.params.id,()=>{dialog.value?.close();action.value=null;success.value='';load()},{immediate:true})
onBeforeUnmount(()=>{generation++})
</script>
<template>
<div class="admin-users"><RouterLink to="/admin/users" class="user-detail-link">ユーザー一覧に戻る</RouterLink><h1>ユーザー詳細</h1>
<p v-if="loading" role="status">ユーザーを読み込み中…</p><p v-if="error" role="alert" class="panel">{{ error }}</p><p v-if="success" role="status" class="panel">{{ success }}</p>
<button v-if="!loading&&!user" @click="load">再試行</button>
<template v-if="user"><section class="panel user-profile"><img v-if="safeImage(user.avatarUrl)&&!avatarFailed" :src="safeImage(user.avatarUrl)" alt="アバター" @error="avatarFailed=true"><div v-else class="user-avatar-placeholder" aria-label="アバター未設定">{{ user.displayName.slice(0,1) }}</div><h2>{{ user.displayName }}</h2><p>{{ user.email }}</p><p class="user-bio">{{ user.bio||'自己紹介はまだありません。' }}</p><dl><dt>登録日時</dt><dd>{{ date(user.createdAt) }} JST</dd><dt>ロール</dt><dd>{{ user.role }}</dd><dt>アカウント状態</dt><dd>{{ user.enabled?'有効':'無効' }}</dd><dt>投稿数</dt><dd>{{ user.articleCount }} 件（公開・下書き）</dd></dl></section>
<section class="panel user-actions"><h2>権限・アカウント状態</h2><p>変更すると対象ユーザーの既存のログインは無効になります。投稿やコメントは削除されません。</p><p v-if="user.id===auth.user?.id">自分自身の降格・無効化はできません。</p><div><button :disabled="busy||user.id===auth.user?.id" @click="ask('role')">{{ user.role==='ADMIN'?'一般ユーザーに変更':'管理者に変更' }}</button><button :disabled="busy||user.id===auth.user?.id" @click="ask('status')">{{ user.enabled?'アカウントを無効にする':'アカウントを有効にする' }}</button></div></section></template>
<dialog ref="dialog" class="admin-confirm" aria-labelledby="confirm-title" @cancel="busy?$event.preventDefault():cancel()"><h2 id="confirm-title">変更内容の確認</h2><p v-if="user">{{ user.displayName }} の{{ action==='role'?'ロール':'アカウント状態' }}を {{ action==='role'?(user.role==='ADMIN'?'USER':'ADMIN'):(user.enabled?'無効':'有効') }} に変更します。</p><p>既存のログインは無効になります。管理者への変更はサイト管理権限を付与します。対象を確認してください。</p><div class="user-actions"><button :disabled="busy" autofocus @click="cancel">キャンセル</button><button :disabled="busy" @click="save">{{ busy?'変更中…':'確認して変更する' }}</button></div></dialog>
</div>
</template>
