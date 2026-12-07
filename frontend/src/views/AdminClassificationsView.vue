<script setup>
// Shared list page for /admin/categories and /admin/tags; route meta.classification selects the kind.
import { ref, computed, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter, RouterLink } from 'vue-router'
import { getAdminClassifications } from '../api/adminClassifications'
import { errorMessage } from '../api/client'
import { classificationKinds } from '../adminClassification'
import '../assets/admin-users.css'

const route = useRoute(), router = useRouter()
const kind = computed(() => route.meta.classification)
const label = computed(() => classificationKinds[kind.value] ?? classificationKinds.category)
const result = ref(null), loading = ref(false), error = ref(''), notice = ref(''), q = ref('')
let generation = 0
const date = v => new Date(v + 'Z').toLocaleString('ja-JP', { timeZone: 'Asia/Tokyo' })

// A one-time message passed through history state (e.g. after deleting a tag).
function takeNotice() {
  const message = window.history.state?.notice
  if (message) window.history.replaceState({ ...window.history.state, notice: null }, '')
  return message || ''
}

async function load() {
  const n = ++generation
  loading.value = true; error.value = ''; result.value = null; q.value = String(route.query.q || '')
  try {
    const r = await getAdminClassifications(kind.value, { q: q.value || undefined, page: route.query.page || 0, size: 20 })
    if (n === generation) result.value = r
  } catch (e) { if (n === generation) error.value = errorMessage(e) }
  finally { if (n === generation) loading.value = false }
}
function search() { notice.value = ''; router.push({ query: q.value.trim() ? { q: q.value.trim() } : {} }) }
function page(n) { router.push({ query: { ...route.query, page: n } }) }
watch(() => route.fullPath, () => { if (!kind.value) return; notice.value = takeNotice(); load() }, { immediate: true })
onBeforeUnmount(() => { generation++ })
</script>

<template>
  <div class="admin-users admin-classifications">
    <h1>{{ label.title }}</h1>
    <p class="muted">{{ kind === 'tag'
      ? 'タグの名前と slug を管理します。不適切なタグは削除でき、削除すると記事から外れます。'
      : 'カテゴリの名前・slug・説明を管理します。カテゴリを削除すると、その記事は「その他」カテゴリに移動します。' }}</p>
    <p v-if="notice" role="status" class="panel">{{ notice }}</p>
    <form class="admin-filter panel" @submit.prevent="search">
      <label>名前・slug<input name="q" v-model="q" maxlength="200" placeholder="キーワードを入力"></label>
      <button>検索</button>
      <button type="button" @click="q = ''; search()">解除</button>
      <RouterLink class="user-detail-link new-link" :to="label.path + '/new'">新規作成</RouterLink>
    </form>
    <p v-if="loading" role="status">{{ label.noun }}を読み込み中…</p>
    <div v-else-if="error" class="panel"><p role="alert">{{ error }}</p><button @click="load">再試行</button></div>
    <section v-else-if="result" class="panel">
      <p>{{ result.totalElements }} 件の{{ label.noun }}</p>
      <p v-if="!result.content.length">該当する{{ label.noun }}はありません。</p>
      <ul v-else class="admin-user-list">
        <li v-for="item in result.content" :key="item.id">
          <div class="user-overview">
            <h2>{{ item.name }} <span v-if="item.fallback" class="fallback-badge">記事の移動先</span></h2>
            <p class="slug">slug：{{ item.slug }}</p>
            <p v-if="kind === 'category' && item.description" class="muted description">{{ item.description }}</p>
            <p class="muted">記事数：{{ item.articleCount }} 件 ・ 更新：{{ date(item.updatedAt) }} JST</p>
          </div>
          <RouterLink :to="label.path + '/' + item.id" class="user-detail-link">編集</RouterLink>
        </li>
      </ul>
      <nav v-if="result.totalPages > 1" class="user-pagination" :aria-label="label.noun + '一覧のページ'">
        <button :disabled="result.number === 0" @click="page(result.number - 1)">前へ</button>
        <span>{{ result.number + 1 }} / {{ result.totalPages }}</span>
        <button :disabled="result.number + 1 >= result.totalPages" @click="page(result.number + 1)">次へ</button>
      </nav>
    </section>
  </div>
</template>

<style scoped>
.admin-classifications .admin-filter label { flex: 3 }
.fallback-badge { display: inline-block; margin-left: 8px; padding: 2px 10px; border-radius: 999px; background: #eaf4ff; color: #1957ae; font-size: 12px; font-weight: 600; vertical-align: middle }
.admin-classifications .new-link { margin-left: auto; background: var(--ui-primary); color: white; border-color: var(--ui-primary) }
.admin-classifications .new-link:hover { background: #0a4fc4 }
.user-overview h2, .slug { overflow-wrap: anywhere }
.description { display: -webkit-box; -webkit-line-clamp: 2; line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden }
@media (max-width: 600px) { .admin-classifications .new-link { grid-column: 1 / -1; margin-left: 0 } }
</style>
