<script setup>
import { ref, watch, onBeforeUnmount, onMounted } from 'vue'
import { useRoute,useRouter,RouterLink } from 'vue-router'
import { getAdminArticles, getAdminArticleCategories } from '../api/adminArticles'
import { errorMessage } from '../api/client'
import '../assets/admin-users.css'
const route=useRoute(),router=useRouter(),result=ref(null),loading=ref(false),error=ref(''),categories=ref([]),categoryError=ref('')
const q=ref(''),status=ref(''),categoryId=ref(''),sort=ref('newest');let generation=0
const date=v=>new Date(v+'Z').toLocaleString('ja-JP',{timeZone:'Asia/Tokyo'})
async function load(){const n=++generation;loading.value=true;error.value='';result.value=null;q.value=String(route.query.q||'');status.value=String(route.query.status||'');categoryId.value=String(route.query.categoryId||'');sort.value=String(route.query.sort||'newest');try{const r=await getAdminArticles({q:q.value||undefined,status:status.value||undefined,categoryId:categoryId.value||undefined,sort:sort.value,page:route.query.page||0,size:10});if(n===generation)result.value=r}catch(e){if(n===generation)error.value=errorMessage(e)}finally{if(n===generation)loading.value=false}}
async function loadCategories(){categoryError.value='';try{categories.value=await getAdminArticleCategories()}catch(e){categoryError.value=errorMessage(e)}}
function search(){router.push({query:{...(q.value.trim()?{q:q.value.trim()}:{}),...(status.value?{status:status.value}:{}),...(categoryId.value?{categoryId:categoryId.value}:{}),sort:sort.value}})}
function page(n){router.push({query:{...route.query,page:n}})}
watch(()=>route.fullPath,load,{immediate:true});onMounted(loadCategories);onBeforeUnmount(()=>{generation++})
</script>
<template><div class="admin-users"><h1>記事管理</h1><p class="muted">すべての投稿者の記事を確認し、公開状態を管理できます。管理者による削除済み記事は一覧に含みません。</p>
<form class="admin-filter panel" @submit.prevent="search"><label>タイトル・投稿者<input name="q" v-model="q" maxlength="200" placeholder="キーワードを入力"></label><label>公開状態<select name="status" v-model="status"><option value="">すべて</option><option value="PUBLISHED">公開中</option><option value="DRAFT">下書き</option></select></label><label>カテゴリ<select name="categoryId" v-model="categoryId"><option value="">すべて</option><option v-for="c in categories" :value="String(c.id)" :key="c.id">{{c.name}}</option></select></label><label>並び順<select name="sort" v-model="sort"><option value="newest">新しい順</option><option value="oldest">古い順</option><option value="updated">更新順</option></select></label><button>検索</button><button type="button" @click="q='';status='';categoryId='';sort='newest';search()">解除</button></form>
<p v-if="categoryError" role="alert">カテゴリ：{{categoryError}} <button @click="loadCategories">再試行</button></p>
<p v-if="loading" role="status">記事を読み込み中…</p><div v-else-if="error" class="panel"><p role="alert">{{error}}</p><button @click="load">再試行</button></div>
<section v-else-if="result" class="panel"><p>{{result.totalElements}} 件の記事</p><p v-if="!result.content.length">該当する記事はありません。</p><ul v-else class="admin-user-list"><li v-for="a in result.content" :key="a.id"><div class="user-overview"><h2>{{a.title}}</h2><p>投稿者：{{a.author.displayName}} ・ {{a.category?.name||'カテゴリなし'}}</p><div class="user-badges"><span>{{a.status==='PUBLISHED'?'公開中':'下書き'}}</span></div><p class="muted">作成：{{date(a.createdAt)}} JST<br>更新：{{date(a.updatedAt)}} JST</p></div><RouterLink :to="'/admin/articles/'+a.id" class="user-detail-link">詳細・管理</RouterLink></li></ul><nav v-if="result.totalPages>1" class="user-pagination" aria-label="記事一覧のページ"><button :disabled="result.number===0" @click="page(result.number-1)">前へ</button><span>{{result.number+1}} / {{result.totalPages}}</span><button :disabled="result.number+1>=result.totalPages" @click="page(result.number+1)">次へ</button></nav></section></div></template>

<style scoped>.user-overview h2{overflow-wrap:anywhere}</style>
