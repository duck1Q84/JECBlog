<script setup>
import { computed, onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import ArticleThumbnail from '../components/ArticleThumbnail.vue'
import { searchPublicArticles } from '../api/article'
import { getCategories, getTags } from '../api/classification'
import { readTopQuery, changeTopQuery } from '../topPageState'
import { jstDate } from '../dateFormat'
import { plainExcerpt } from '../markdownText'
const route = useRoute(), router = useRouter()
const state = computed(() => readTopQuery(route.query))
const categories = ref([]), tags = ref([]), facetsLoading = ref(true), facetsError = ref('')
const result = ref(null), loading = ref(true), error = ref('')
const tagPanel = ref(null), tagSearch = ref('')
let requestId = 0
const visibleTags = computed(() => tags.value.filter(t => t.name.toLocaleLowerCase().includes(tagSearch.value.trim().toLocaleLowerCase())))
const categoryName = computed(() => categories.value.find(c => c.slug === state.value.category)?.name ?? state.value.category)
const tagName = slug => tags.value.find(t => t.slug === slug)?.name ?? slug
function change(changes) { router.push({ path: '/', query: changeTopQuery(route.query, changes) }) }
function toggleTag(slug) {
  const selected = state.value.tags
  change({ tags: selected.includes(slug) ? selected.filter(t => t !== slug) : [...selected, slug] })
}
function clear() { change({ q: '', category: '', tags: [], sort: 'newest' }) }
function openTags() { tagSearch.value = ''; tagPanel.value.showModal() }
async function loadFacets() {
  facetsLoading.value = true; facetsError.value = ''
  const responses = await Promise.allSettled([getCategories(), getTags()])
  if (responses[0].status === 'fulfilled') categories.value = responses[0].value
  if (responses[1].status === 'fulfilled') tags.value = responses[1].value
  if (responses.some(r => r.status === 'rejected')) facetsError.value = 'カテゴリ・タグを取得できませんでした。'
  facetsLoading.value = false
}
async function loadArticles() {
  const id = ++requestId
  loading.value = true; error.value = ''; result.value = null
  try {
    const data = await searchPublicArticles(state.value)
    if (id === requestId) result.value = data
  } catch {
    if (id === requestId) error.value = '記事を取得できませんでした。通信状態と検索条件を確認してください。'
  } finally { if (id === requestId) loading.value = false }
}
const date = jstDate
watch(() => route.fullPath, loadArticles, { immediate: true })
onMounted(loadFacets)
onBeforeUnmount(() => { requestId++ })
</script>
<template>
  <main class="top-page ui-page">
    <div class="top-layout">
      <aside class="filter-sidebar" aria-label="記事の絞り込み">
        <h2>カテゴリで絞り込む</h2>
        <p v-if="facetsLoading" role="status">読み込み中…</p>
        <div v-if="facetsError" role="alert">{{ facetsError }} <button @click="loadFacets">再試行</button></div>
        <div class="category-list">
          <label v-for="category in categories" :key="category.id" :class="{ selected: state.category === category.slug }">
            <input type="checkbox" :checked="state.category === category.slug" @change="change({ category: state.category === category.slug ? '' : category.slug })">
            {{ category.name }}
          </label>
          <p v-if="!facetsLoading && !facetsError && !categories.length" class="muted">カテゴリはまだありません</p>
        </div>
        <hr>
        <h2>タグで絞り込む</h2>
        <div class="quick-tags">
          <button v-for="tag in tags.slice(0, 6)" :key="tag.id" class="tag-button" :aria-pressed="state.tags.includes(tag.slug)" @click="toggleTag(tag.slug)">#{{ tag.name }}</button>
        </div>
        <p v-if="!facetsLoading && !facetsError && !tags.length" class="muted">タグはまだありません</p>
        <button class="all-tags" @click="openTags">すべてのタグ ▼</button>
      </aside>
      <section class="article-results" aria-labelledby="article-list-title" :aria-busy="loading">
        <h2 id="article-list-title">記事一覧</h2>
        <div class="filter-summary">
          <div class="selected-filters">
            <span>選択中：</span>
            <span v-if="!state.q && !state.category && !state.tags.length">なし</span>
            <button v-if="state.q" @click="change({ q: '' })" :aria-label="'検索語 ' + state.q + ' を解除'">{{ state.q }} ×</button>
            <button v-if="state.category" @click="change({ category: '' })" :aria-label="categoryName + ' を解除'">{{ categoryName }} ×</button>
            <button v-for="slug in state.tags" :key="slug" @click="toggleTag(slug)" :aria-label="tagName(slug) + ' を解除'">#{{ tagName(slug) }} ×</button>
          </div>
          <button class="reset-filters" @click="clear">絞り込み解除</button>
        </div>
        <div class="sort-row">
          <fieldset class="sort-options"><legend>並び順：</legend>
            <label><input type="radio" name="sort" value="newest" :checked="state.sort === 'newest'" @change="change({ sort: 'newest' })">新着順</label>
            <label title="直近30日：閲覧×1 ＋ いいね×3 ＋ コメント×5。同点は新着順"><input type="radio" name="sort" value="popular" :checked="state.sort === 'popular'" @change="change({ sort: 'popular' })">人気順</label>
          </fieldset>
          <span v-if="result">検索結果：{{ result.totalElements }}件</span>
        </div>
        <p v-if="loading" role="status">記事を読み込み中…</p>
        <div v-else-if="error" role="alert">{{ error }} <button @click="loadArticles">再試行</button></div>
        <template v-else-if="result">
          <p v-if="!result.content.length" class="empty-state">該当する記事はありません</p>
          <article v-for="article in result.content" :key="article.id" class="article-card">
            <RouterLink :to="'/articles/' + article.id" class="thumbnail" tabindex="-1" aria-hidden="true"><ArticleThumbnail :url="article.coverImageUrl || ''"/></RouterLink>
            <div class="card-body">
              <h3><RouterLink :to="'/articles/' + article.id">{{ article.title }}</RouterLink></h3>
              <p class="metadata">カテゴリ：{{ article.category?.name ?? '未分類' }} | 投稿者：{{ article.author.displayName }} | 作成日：<time :datetime="article.createdAt">{{ date(article.createdAt) }}</time></p>
              <p v-if="article.content" class="article-excerpt">{{ plainExcerpt(article.content, 180) }}</p>
              <div class="card-tags"><button v-for="tag in article.tags" :key="tag.id" :aria-pressed="state.tags.includes(tag.slug)" @click="toggleTag(tag.slug)">#{{ tag.name }}</button></div>
            </div>
          </article>
          <nav v-if="result.totalPages > 1 || state.page > 0" class="pagination" aria-label="ページ切り替え">
            <button :disabled="state.page === 0" @click="change({ page: state.page - 1 })">前へ</button>
            <span>{{ state.page + 1 }} / {{ Math.max(1, result.totalPages) }}</span>
            <button :disabled="state.page + 1 >= result.totalPages" @click="change({ page: state.page + 1 })">次へ</button>
          </nav>
        </template>
      </section>
    </div>
    <dialog ref="tagPanel" class="tag-dialog" aria-labelledby="all-tags-title">
      <div class="dialog-heading"><h2 id="all-tags-title">すべてのタグ</h2><button aria-label="タグパネルを閉じる" @click="tagPanel.close()">×</button></div>
      <input v-model="tagSearch" type="search" placeholder="タグを検索..." aria-label="タグを検索" autofocus>
      <div class="all-tag-grid">
        <button v-for="tag in visibleTags" :key="tag.id" class="tag-button" :aria-pressed="state.tags.includes(tag.slug)" @click="toggleTag(tag.slug)">#{{ tag.name }}</button>
        <p v-if="!visibleTags.length">該当するタグはありません</p>
      </div>
      <p class="muted">※ 選択後、トップの記事一覧をそのまま絞り込む（複数タグはすべて一致）</p>
    </dialog>
  </main>
</template>
<style scoped>
.top-page { max-width:1340px; margin:20px auto; padding:0 14px; color:#263443; }
h1 { font-size:27px; margin:16px 0 8px; } h2 { font-size:20px; margin:0 0 14px; }
.intro,.muted { color:#69798a; font-size:14px; } .intro { margin-bottom:28px; }
.top-layout { display:grid; grid-template-columns: minmax(240px,325px) minmax(0,1fr); gap:26px; align-items:start; }
.filter-sidebar { background:#f8fafc; border:1px solid #aab4c2; border-radius:46px; padding:22px 20px 40px; }
.category-list label { display:flex; align-items:center; gap:12px; font-size:15px; margin:0; padding:11px 0; cursor:pointer; }
.category-list input { width:23px; height:23px; margin:0; accent-color:#2563eb; }
hr { border:0; border-top:1px solid #ccd6e3; margin:22px 0 16px; }
.quick-tags { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:6px 9px; }
button { border:1px solid #85a7df; border-radius:6px; background:#edf4ff; color:#263443; }
.tag-button { padding:10px 8px; overflow-wrap:anywhere; font-size:14px; }
button[aria-pressed="true"] { background:#dbeafe; color:#1747a4; border-color:#2563eb; font-weight:650; }
.all-tags { width:100%; margin-top:10px; }
.article-results { min-width:0; padding:22px 20px; background:#f8faff; border:1px solid #aab4c2; border-radius:70px; }
.article-results > h2 { margin-left:20px; }
.filter-summary { display:flex; align-items:center; justify-content:space-between; gap:12px; }
.selected-filters { display:flex; align-items:center; flex-wrap:wrap; gap:6px; font-size:14px; }
.selected-filters button { padding:4px 7px; }
.reset-filters { flex-shrink:0; }
.sort-row { display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:12px; margin:14px 4px 18px; font-size:14px; }
.sort-options { display:flex; gap:12px; margin:0; }
.sort-options legend { float:left; margin-right:8px; }
.sort-options label { display:flex; align-items:center; margin:0; gap:4px; }
.sort-options input { width:auto; margin:0; }
.article-card { display:flex; gap:16px; padding:12px; border:1px solid #aab4c2; border-radius:20px; margin:0 0 30px; background:white; }
.thumbnail { display:grid; place-items:center; width:175px; min-height:92px; flex-shrink:0; background:#f0f2f5; border:1px solid #aab4c2; border-radius:14px; color:#263443; text-decoration:none; }
.card-body { min-width:0; } h3 { font-size:17px; margin:0 0 10px; overflow-wrap:anywhere; }
h3 a { text-decoration:none; color:inherit; } h3 a:hover { color:#1d4ed8; text-decoration:underline; }
.metadata { font-size:13px; margin:8px 0; overflow-wrap:anywhere; }
.card-tags { display:flex; flex-wrap:wrap; gap:5px; }
.card-tags button { border:0; background:transparent; padding:0 3px; font-size:13px; }
.pagination { justify-content:center; background:transparent; border:0; flex-wrap:wrap; padding:8px; gap:14px; }
.pagination button { margin:0; } .empty-state { text-align:center; padding:60px 10px; }
.tag-dialog { width:min(650px,calc(100vw - 64px)); border:1px solid #8193ac; border-radius:46px; padding:26px 32px; color:#263443; max-height:80vh; }
.tag-dialog::backdrop { background:rgb(38 52 67 / 22%); }
.dialog-heading { display:flex; justify-content:space-between; align-items:center; }
.tag-dialog input { border:1px solid #aab4c2; border-radius:6px; margin:16px 0 20px; }
.all-tag-grid { display:grid; grid-template-columns:repeat(4,minmax(0,1fr)); gap:14px; max-height:340px; overflow-y:auto; padding:0 4px 4px 0; }
.tag-dialog .muted { margin:28px 0 0; }
@media(max-width:900px) { .top-layout { grid-template-columns:240px minmax(0,1fr); gap:16px; } .article-results { border-radius:32px; } .thumbnail { width:100px; } }
@media(max-width:650px) { .top-layout { grid-template-columns:1fr; } .filter-sidebar { border-radius:24px; padding:20px; } .category-list { display:grid; grid-template-columns:1fr 1fr; gap:0 8px; } .article-results { padding:20px 12px; } .article-card { gap:10px; margin-bottom:16px; } .thumbnail { width:72px; font-size:11px; } .filter-summary { align-items:flex-start; flex-direction:column; } .all-tag-grid { grid-template-columns:repeat(2,minmax(0,1fr)); } .tag-dialog { padding:20px; border-radius:24px; } h1 { font-size:24px; } }
</style>
