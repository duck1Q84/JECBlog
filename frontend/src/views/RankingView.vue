<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import ArticleThumbnail from '../components/ArticleThumbnail.vue'
import { getArticleRanking } from '../api/article'
import { errorMessage } from '../api/client'
import { rankingPeriods, readRankingPeriod, rankingQuery, jstDate, plainExcerpt } from '../ranking'
const route = useRoute()
const period = computed(() => readRankingPeriod(route.query))
const periodInfo = computed(() => rankingPeriods.find(p => p.value === period.value))
const result = ref(null), loading = ref(true), error = ref('')
let requestId = 0
async function load() {
  const id = ++requestId
  loading.value = true; error.value = ''; result.value = null
  try {
    const data = await getArticleRanking(period.value)
    if (id === requestId) result.value = data
  } catch (e) {
    if (id === requestId) error.value = 'ランキングを取得できませんでした。' + errorMessage(e)
  } finally { if (id === requestId) loading.value = false }
}
watch(period, load, { immediate: true })
onBeforeUnmount(() => { requestId++ })
</script>
<template>
  <main class="ui-page ranking-page">
    <header class="ranking-heading">
      <h1>人気記事ランキング</h1>
      <p class="muted">閲覧 ×1 ＋ いいね ×3 ＋ コメント ×5 のスコアで上位10件を表示します。表示のたびに最新の値で集計し、同点の場合は新しい記事が上位です。</p>
    </header>
    <nav class="period-tabs" aria-label="集計期間">
      <RouterLink v-for="p in rankingPeriods" :key="p.value" :to="{ path: '/ranking', query: rankingQuery(p.value) }"
        :aria-current="p.value === period ? 'page' : undefined" :data-period="p.value">{{ p.label }}</RouterLink>
    </nav>
    <section class="ranking-results" :aria-busy="loading" aria-labelledby="ranking-title">
      <h2 id="ranking-title">{{ periodInfo.label }}ランキング <span class="muted">（{{ periodInfo.description }}）</span></h2>
      <p v-if="loading" role="status">ランキングを読み込み中…</p>
      <div v-else-if="error" role="alert">{{ error }} <button @click="load">再試行</button></div>
      <template v-else-if="result">
        <div v-if="!result.items.length" class="empty-state">
          <p>この期間に閲覧・いいね・コメントされた記事はまだありません。</p>
          <RouterLink to="/">記事一覧を見る</RouterLink>
        </div>
        <ol v-else class="ranking-list">
          <li v-for="item in result.items" :key="item.article.id" class="ranking-item" :class="'rank-' + item.rank">
            <span class="rank-badge" :aria-label="item.rank + '位'">{{ item.rank }}</span>
            <RouterLink :to="'/articles/' + item.article.id" class="ranking-thumbnail" tabindex="-1" aria-hidden="true"><ArticleThumbnail :url="item.article.coverImageUrl || ''"/></RouterLink>
            <div class="ranking-body">
              <h3><RouterLink :to="'/articles/' + item.article.id">{{ item.article.title }}</RouterLink></h3>
              <p class="metadata">カテゴリ：{{ item.article.category?.name ?? '未分類' }} | 投稿者：{{ item.article.author.displayName }} | 作成日：<time :datetime="item.article.createdAt">{{ jstDate(item.article.createdAt) }}</time></p>
              <p v-if="item.article.content" class="excerpt">{{ plainExcerpt(item.article.content) }}</p>
              <div v-if="item.article.tags.length" class="ranking-tags">
                <RouterLink v-for="tag in item.article.tags" :key="tag.id" :to="{ path: '/', query: { tag: tag.slug } }">#{{ tag.name }}</RouterLink>
              </div>
              <dl class="ranking-stats">
                <div class="score"><dt>スコア</dt><dd>{{ item.score }}</dd></div>
                <div><dt>閲覧</dt><dd>{{ item.viewCount }}</dd></div>
                <div><dt>いいね</dt><dd>{{ item.likeCount }}</dd></div>
                <div><dt>コメント</dt><dd>{{ item.commentCount }}</dd></div>
              </dl>
            </div>
          </li>
        </ol>
      </template>
    </section>
  </main>
</template>
<style scoped>
main.ui-page.ranking-page { max-width:1000px; }
.ranking-heading p { margin:0 0 20px; }
.period-tabs { display:flex; gap:8px; margin-bottom:20px; padding:0; border:0; background:none; }
.period-tabs a { display:inline-flex; align-items:center; justify-content:center; min-width:96px; min-height:42px; padding:8px 18px; border:1px solid var(--ui-border); border-radius:10px; background:#fff; color:var(--ui-text); font-weight:650; text-decoration:none; }
.period-tabs a:hover { background:#edf4ff; border-color:#91b7ff; }
.period-tabs a[aria-current=page] { background:var(--ui-primary); border-color:var(--ui-primary); color:#fff; }
.ranking-results { padding:24px; border:1px solid var(--ui-border); border-radius:var(--ui-radius); background:var(--ui-surface); box-shadow:var(--ui-shadow); min-width:0; }
.ranking-results > h2 { margin:0 0 16px; font-size:20px; }
.ranking-results > h2 .muted { font-weight:500; }
.ranking-list { list-style:none; margin:0; padding:0; display:grid; gap:14px; }
.ranking-item { display:flex; gap:16px; align-items:flex-start; padding:16px; border:1px solid var(--ui-border); border-radius:14px; background:#fff; min-width:0; }
.rank-badge { flex-shrink:0; display:grid; place-items:center; width:44px; height:44px; border-radius:50%; background:#eef2f7; color:#334155; font-size:18px; font-weight:800; }
.rank-1 .rank-badge { background:#f5c542; color:#4a3500; }
.rank-2 .rank-badge { background:#cfd8e3; color:#253246; }
.rank-3 .rank-badge { background:#e2a46b; color:#41220a; }
.ranking-thumbnail { width:150px; flex-shrink:0; border-radius:12px; overflow:hidden; text-decoration:none; }
.ranking-body { min-width:0; flex:1; }
.ranking-body h3 { margin:0 0 6px; font-size:17px; overflow-wrap:anywhere; }
.ranking-body h3 a { color:inherit; text-decoration:none; }
.ranking-body h3 a:hover { color:var(--ui-primary); text-decoration:underline; }
.metadata { margin:0 0 6px; font-size:13px; color:var(--ui-muted); }
.excerpt { margin:0 0 8px; font-size:14px; color:#334155; }
.ranking-tags { display:flex; flex-wrap:wrap; gap:6px; margin-bottom:8px; font-size:13px; }
.ranking-tags a { display:inline-flex; align-items:center; min-height:32px; padding:0 10px; border-radius:999px; background:#f3f7ff; text-decoration:none; overflow-wrap:anywhere; }
.ranking-stats { display:flex; flex-wrap:wrap; gap:6px; margin:0; }
.ranking-stats div { display:flex; gap:6px; align-items:baseline; padding:3px 10px; border-radius:999px; background:var(--ui-bg); font-size:13px; }
.ranking-stats dt { color:var(--ui-muted); }
.ranking-stats dd { margin:0; font-weight:700; }
.ranking-stats .score { background:#eaf2ff; color:#0755db; }
.ranking-stats .score dt { color:#0755db; }
.empty-state { text-align:center; padding:48px 12px; }
@media(max-width:700px) {
  .ranking-results { padding:16px 12px; }
  .ranking-item { gap:10px; padding:12px; }
  .ranking-thumbnail { width:84px; }
  .rank-badge { width:34px; height:34px; font-size:15px; }
  .period-tabs a { flex:1; min-width:0; padding:8px; }
}
@media(max-width:420px) { .ranking-thumbnail { display:none; } }
</style>
