<script setup>
import {ref,watch,onBeforeUnmount} from 'vue'
import {useRoute,useRouter,RouterLink} from 'vue-router'
import {getAdminComments} from '../api/adminComments'
import {errorMessage} from '../api/client'
import '../assets/admin-users.css'
const route=useRoute(),router=useRouter(),result=ref(null),loading=ref(false),error=ref('')
const q=ref(''),author=ref(''),article=ref(''),status=ref('');let generation=0
const labels={VISIBLE:'表示中',HIDDEN:'非表示',DELETED:'削除済み'}
const date=v=>new Date(v+'Z').toLocaleString('ja-JP',{timeZone:'Asia/Tokyo'})
async function load(){const n=++generation;loading.value=true;error.value='';result.value=null;q.value=String(route.query.q||'');author.value=String(route.query.author||'');article.value=String(route.query.article||'');status.value=String(route.query.status||'');try{const r=await getAdminComments({q:q.value||undefined,author:author.value||undefined,article:article.value||undefined,status:status.value||undefined,page:route.query.page||0,size:10});if(n===generation)result.value=r}catch(e){if(n===generation)error.value=errorMessage(e)}finally{if(n===generation)loading.value=false}}
function search(){const query={};for(const [k,v] of Object.entries({q:q.value,author:author.value,article:article.value,status:status.value}))if(v.trim())query[k]=v.trim();router.push({query})}
function page(n){router.push({query:{...route.query,page:n}})}
watch(()=>route.fullPath,load,{immediate:true});onBeforeUnmount(()=>generation++)
</script>
<template><div class="admin-users admin-comments"><h1>コメント管理</h1><p class="muted">返信・非表示・削除済みの記録を含め、コメントを確認できます。</p>
<form class="admin-filter panel" @submit.prevent="search"><label>コメント本文<input name="q" v-model="q" maxlength="200"></label><label>投稿者<input name="author" v-model="author" maxlength="200"></label><label>記事タイトル<input name="article" v-model="article" maxlength="200"></label><label>状態<select name="status" v-model="status"><option value="">すべて</option><option v-for="(label,key) in labels" :key="key" :value="key">{{label}}</option></select></label><button>検索</button><button type="button" @click="q='';author='';article='';status='';search()">解除</button></form>
<p v-if="loading" role="status">コメントを読み込み中…</p><section v-else-if="error" class="panel"><p role="alert">{{error}}</p><button @click="load">再試行</button></section>
<section v-else-if="result" class="panel"><p>{{result.totalElements}} 件のコメント（保持記録）・新しい順</p><p v-if="!result.content.length">該当するコメントはありません。</p><ul v-else class="admin-user-list"><li v-for="c in result.content" :key="c.id"><div class="user-overview"><h2>{{c.content.length>120?c.content.slice(0,120)+'…':c.content}}</h2><p>投稿者：{{c.author.displayName}}</p><p>記事：{{c.articleTitle}} <strong v-if="c.articleDeleted">（記事削除済み）</strong></p><div class="user-badges"><span :class="{inactive:c.status!=='VISIBLE'}">{{labels[c.status]}}</span><span>{{c.parentCommentId?'返信 #'+c.parentCommentId:'親コメント'}}</span></div><p class="muted">{{date(c.createdAt)}} JST</p></div><RouterLink :to="'/admin/comments/'+c.id" class="user-detail-link">詳細・管理</RouterLink></li></ul><nav v-if="result.totalPages>1" class="user-pagination" aria-label="コメント一覧のページ"><button :disabled="result.number===0" @click="page(result.number-1)">前へ</button><span>{{result.number+1}} / {{result.totalPages}}</span><button :disabled="result.number+1>=result.totalPages" @click="page(result.number+1)">次へ</button></nav></section></div></template>
<style scoped>.user-overview h2,.user-overview p{overflow-wrap:anywhere}.user-badges{flex-wrap:wrap}</style>
