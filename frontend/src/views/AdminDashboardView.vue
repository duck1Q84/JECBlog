<script setup>
import { onMounted, onBeforeUnmount, ref } from 'vue'
import { getDashboard } from '../api/admin'
import { errorMessage } from '../api/client'
const data = ref(null), loading = ref(true), error = ref(''), denied = ref(false)
let generation = 0
const cards = [['totalUsers','総ユーザー数'],['totalArticles','総記事数'],['publishedArticles','公開記事数'],['draftArticles','下書き記事数'],['totalComments','総コメント数'],['totalCategories','総カテゴリ数'],['totalTags','総タグ数']]
const time = value => new Date(value + 'Z').toLocaleString('ja-JP', { timeZone:'Asia/Tokyo' })
async function load() {
  const current = ++generation; loading.value = true; error.value = ''; denied.value = false; data.value = null
  try { const result = await getDashboard(); if(current === generation) data.value = result }
  catch (e) { if(current === generation) { denied.value = e.response?.status === 403; error.value = errorMessage(e) } }
  finally { if(current === generation) loading.value = false }
}
onMounted(load)
onBeforeUnmount(() => { generation++ })
</script>
<template>
  <header class="dashboard-heading"><span class="section-label">管理概要</span><h1>管理者ダッシュボード</h1><p>サイト全体の状況を確認できます。</p></header>
  <p v-if="loading" role="status">統計データを読み込み中…</p>
  <section v-else-if="denied" class="panel" role="alert"><h2>403 アクセス権限がありません</h2><p>管理者権限を確認してください。</p></section>
  <section v-else-if="error" class="panel"><p role="alert">{{ error }}</p><button @click="load">再試行</button></section>
  <template v-else-if="data">
    <section class="dashboard-stats" aria-label="サイト統計"><article v-for="[key,label] in cards" :key="key" class="stat-card" :data-stat="key"><h2>{{ label }}</h2><p>{{ data[key].toLocaleString('ja-JP') }}<span>{{ key === 'totalUsers' ? '人' : '件' }}</span></p></article></section>
    <p class="dashboard-note">コメント数には返信・削除済みの記録を含みます。記事数には下書きを含みます。</p>
    <div class="dashboard-overviews">
      <section class="overview-card"><h2>最近の投稿記事</h2><p class="overview-caption">最新5件・作成日時順</p><p v-if="!data.recentArticles.length" class="empty-state">記事はまだありません。</p>
        <ol v-else class="recent-articles"><li v-for="article in data.recentArticles" :key="article.id"><div class="recent-title"><h3>{{ article.title }}</h3><span class="status-badge" :class="{ draft: article.status === 'DRAFT' }">{{ article.status === 'DRAFT' ? '下書き' : '公開中' }}</span></div><p>{{ article.authorDisplayName }}</p><time :datetime="article.createdAt + 'Z'">{{ time(article.createdAt) }} JST</time></li></ol>
      </section>
      <section class="overview-card"><h2>最近登録したユーザー</h2><p class="overview-caption">最新5件・登録日時順</p><p v-if="!data.recentUsers.length" class="empty-state">ユーザーはまだいません。</p>
        <ol v-else class="recent-users"><li v-for="user in data.recentUsers" :key="user.id"><div class="recent-title"><h3>{{ user.displayName }}</h3><span class="role-badge">{{ user.role === 'ADMIN' ? '管理者' : 'ユーザー' }}</span></div><time :datetime="user.createdAt + 'Z'">{{ time(user.createdAt) }} JST</time></li></ol>
      </section>
    </div>
  </template>
</template>
<style scoped>
.dashboard-heading{margin-bottom:28px}.section-label{color:var(--ui-primary);font-size:11px;font-weight:750;letter-spacing:.16em}.dashboard-heading h1{margin:8px 0;font-size:clamp(24px,2.6vw,32px)}.dashboard-heading p,.dashboard-note,.overview-caption{color:var(--ui-muted);font-size:13px}.dashboard-heading p{margin:0}
.dashboard-stats{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:16px}.stat-card,.overview-card{background:white;border:1px solid var(--ui-border);border-radius:var(--ui-radius);box-shadow:var(--ui-shadow);padding:22px;min-width:0}.stat-card{border-top:3px solid #b4ceff}.stat-card h2{font-size:13px;color:var(--ui-muted);margin:0;font-weight:600}.stat-card p{font-size:32px;font-weight:750;line-height:1.3;margin:14px 0 0;font-variant-numeric:tabular-nums}.stat-card span{font-size:12px;font-weight:400;margin-left:8px;color:var(--ui-muted)}.dashboard-note{margin:16px 0 28px;line-height:1.8}
.dashboard-overviews{display:grid;grid-template-columns:minmax(0,1.3fr) minmax(0,1fr);gap:24px}.overview-card h2{margin:0;font-size:19px}.overview-caption{margin:4px 0 18px}.overview-card ol{list-style:none;padding:0;margin:0}.overview-card li{padding:18px 0;border-top:1px solid #e8eef7}.recent-title{display:flex;align-items:flex-start;gap:12px;justify-content:space-between}.recent-title h3{font-size:15px;margin:0;overflow-wrap:anywhere}.recent-title span{white-space:nowrap;flex-shrink:0;font-size:11px}.overview-card li p{font-size:13px;color:var(--ui-muted);margin:8px 0 2px}.overview-card time{color:var(--ui-muted);font-size:11px}.role-badge{background:#edf4ff;color:var(--ui-primary);border-radius:999px;padding:3px 10px}.overview-card .empty-state{font-size:14px}
@media(max-width:1150px){.dashboard-stats{grid-template-columns:repeat(2,minmax(0,1fr))}.dashboard-overviews{grid-template-columns:1fr}}
@media(max-width:480px){.dashboard-stats{gap:12px}.stat-card{padding:16px 12px}.stat-card h2{font-size:12px}.stat-card p{font-size:28px}.overview-card{padding:20px 16px}.recent-title{flex-wrap:wrap;gap:6px}}
</style>
