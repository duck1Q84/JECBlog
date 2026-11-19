<script>
// Memory only: recover an expired session edit after the same user logs in again.
const recoveries = new Map()
</script>
<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRoute, useRouter, RouterLink, onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { getArticle, createArticle, updateArticle } from '../api/article'
import { getCategories, getTags } from '../api/classification'
import { errorMessage } from '../api/client'
import { useAuthStore } from '../stores/auth'
import MarkdownContent from '../components/MarkdownContent.vue'
const route = useRoute(), router = useRouter(), auth = useAuthStore()
const editing = computed(() => Boolean(route.meta.edit || route.meta.create))
const article = ref(null), categories = ref([]), tags = ref([])
const loading = ref(true), saving = ref(false), error = ref(''), ready = ref(false), preview = ref(false), notice = ref('')
const form = reactive({ title: '', content: '', categoryId: null, tagIds: [], status: 'DRAFT' })
const snapshot = () => JSON.stringify(form)
const original = ref(''), dirty = computed(() => ready.value && editing.value && snapshot() !== original.value)
let generation = 0, editorUserId = null
function mayLeave(to) {
  if (to.name === 'login' && !auth.isAuthenticated) {
    if (dirty.value && editorUserId !== null) recoveries.set(editorUserId + route.path, { ...form, tagIds: [...form.tagIds] })
    return true
  }
  if (saving.value) return false
  return !dirty.value || window.confirm('未保存の変更があります。保存せずに移動しますか？')
}
onBeforeRouteLeave(mayLeave)
onBeforeRouteUpdate(mayLeave)
function beforeUnload(event) { if (dirty.value || saving.value) { event.preventDefault(); event.returnValue = '' } }
window.addEventListener('beforeunload', beforeUnload)
onBeforeUnmount(() => { generation++; window.removeEventListener('beforeunload', beforeUnload) })
async function load() {
  const current = ++generation
  loading.value = true; error.value = ''; article.value = null; ready.value = false; preview.value = false
  try {
    if (editing.value) { await auth.loadProfile(); editorUserId = auth.user.id }
    const value = route.meta.create ? null : await getArticle(route.params.id)
    if (current !== generation) return
    if (route.meta.edit && String(value.author.id) !== String(auth.user.id)) {
      error.value = 'この記事を編集する権限がありません（403）。'; return
    }
    if (editing.value) {
      const [loadedCategories, loadedTags] = await Promise.all([getCategories(), getTags()])
      if (current !== generation) return
      categories.value = loadedCategories; tags.value = loadedTags
    }
    article.value = value
    Object.assign(form, { title: value?.title ?? '', content: value?.content ?? '',
      categoryId: value?.category?.id ?? null, tagIds: value?.tags.map(t => t.id) ?? [], status: value?.status ?? 'DRAFT' })
    original.value = snapshot(); ready.value = true
    const recoveryKey = editorUserId + route.path
    if (editing.value && recoveries.has(recoveryKey)) { Object.assign(form, recoveries.get(recoveryKey)); recoveries.delete(recoveryKey) }
  } catch (e) { if (current === generation) error.value = errorMessage(e) }
  finally { if (current === generation) loading.value = false }
}
async function save(status) {
  if (saving.value || !ready.value) return
  error.value = ''
  if (!form.title.trim() || form.title.trim().length > 200 || !form.content.trim() || form.content.length > 100000) {
    error.value = 'タイトル（1〜200文字）と本文（1〜100000文字）を入力してください。'; return
  }
  const tagIds = [...new Set(form.tagIds)]
  if (tagIds.length > 50 || tagIds.some(id => !tags.value.some(t => t.id === id)) ||
      (form.categoryId !== null && !categories.value.some(c => c.id === form.categoryId))) {
    error.value = '有効なカテゴリとタグ（最大50件）を選択してください。'; return
  }
  saving.value = true
  try {
    const data = { title: form.title.trim(), content: form.content, categoryId: form.categoryId, tagIds, status }
    const result = route.meta.create ? await createArticle(data) : await updateArticle(article.value.id, data)
    original.value = snapshot()
    notice.value = status === 'DRAFT' ? '下書きを保存しました。マイページから確認できます。' : '記事を公開しました。'
    saving.value = false
    await router.push({ name: 'article-view', params: { id: result.id } })
  } catch (e) { error.value = errorMessage(e) }
  finally { saving.value = false }
}
watch(() => route.fullPath, load, { immediate: true })
</script>
<template>
  <main class="article-page" :class="{ 'editor-page': editing, 'ui-page': !editing, 'detail-page': !editing }">
    <RouterLink class="back-link" to="/">記事一覧に戻る</RouterLink>
    <p v-if="notice" role="status" class="success">{{ notice }}</p>
    <p v-if="loading" role="status">読み込み中…</p>
    <p v-if="error" role="alert">{{ error }} <button v-if="!ready && !loading" @click="load">再試行</button></p>
    <template v-if="ready && !loading">
      <template v-if="editing">
        <h1>{{ route.meta.create ? '記事作成ページ' : '記事編集ページ' }}</h1>
        <div class="editor-layout">
          <form novalidate @submit.prevent="save(form.status)">
            <fieldset :disabled="saving">
              <label>タイトル<input v-model="form.title" data-testid="title" maxlength="200" required placeholder="記事のタイトルを入力"></label>
              <div class="classification-fields">
                <label>カテゴリ<select v-model="form.categoryId" data-testid="category"><option :value="null">カテゴリなし（任意）</option><option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option></select></label>
                <fieldset class="tag-picker"><legend>タグ（最大50件）</legend><div class="tag-options"><label v-for="tag in tags" :key="tag.id"><input v-model="form.tagIds" type="checkbox" :value="tag.id">{{ tag.name }}</label><p v-if="!tags.length">タグがありません</p></div></fieldset>
              </div>
              <h2>本文（Markdown形式）</h2>
              <div class="editor-tabs"><button type="button" :aria-pressed="!preview" @click="preview = false">入力</button><button type="button" :aria-pressed="preview" @click="preview = true">プレビュー</button></div>
              <div v-if="preview" class="preview" data-testid="preview"><MarkdownContent :content="form.content"/><p v-if="!form.content">本文を入力するとプレビューが表示されます。</p></div>
              <textarea v-else v-model="form.content" data-testid="content" aria-label="Markdown 本文" maxlength="100000" rows="20" required></textarea>
              <label v-if="route.meta.edit">状態<select v-model="form.status" data-testid="status"><option value="DRAFT">下書き</option><option value="PUBLISHED">公開</option></select></label>
              <p v-if="saving" role="status">保存中…</p>
              <div class="editor-actions">
                <button type="button" @click="router.push(route.meta.create ? '/mypage' : '/articles/' + article.id)">キャンセル</button>
                <button type="button" data-testid="draft" @click="save('DRAFT')">下書き保存</button>
                <button type="button" data-testid="publish" @click="save('PUBLISHED')">公開する</button>
                <button v-if="route.meta.edit" type="submit">変更を保存</button>
              </div>
            </fieldset>
          </form>
          <aside class="markdown-help"><h2>Markdownの書き方</h2><p># 見出し</p><p>**太字**</p><p>- リスト</p><p>[リンク](https://example.com)</p><pre>```java
// コード
```</pre><p>表は | 列 | 列 | と区切り行で記述します。</p><p>HTML・スクリプト・画像の埋め込みは無効です。</p></aside>
        </div>
      </template>
      <article v-else-if="article" class="article-detail">
        <h1>{{ article.title }}</h1><p>{{ article.author.displayName }} · {{ article.createdAt }} · {{ article.status === 'DRAFT' ? '下書き' : '公開' }}</p>
        <p class="detail-taxonomy"><span v-if="article.category" class="category-badge">{{ article.category.name }}</span> <span v-for="tag in article.tags" :key="tag.id"> #{{ tag.name }}</span></p>
        <MarkdownContent :content="article.content"/>
        <RouterLink class="detail-edit-link" v-if="String(article.author.id) === String(auth.user?.id)" :to="'/articles/' + article.id + '/edit'">記事を編集</RouterLink>
      </article>
    </template>
  </main>
</template>
<style scoped>
.article-page { max-width:1320px; margin:24px auto; }
.editor-layout { display:grid; grid-template-columns:minmax(0, 2.4fr) minmax(240px, 1fr); gap:28px; }
.editor-layout form,.article-detail { min-width:0; }
.classification-fields { display:grid; grid-template-columns:1fr 1fr; gap:24px; align-items:start; }
input,select,textarea { border:1px solid #aab9ce; border-radius:6px; background:white; }
textarea,.preview { min-height:350px; border:1px solid #aab9ce; border-radius:24px; padding:20px; background:white; }
.tag-picker { margin-top:16px; }.tag-options { max-height:140px; overflow:auto; border:1px solid #aab9ce; border-radius:6px; padding:8px; background:white; }
.tag-options label { display:flex; align-items:center; gap:8px; margin:4px; }.tag-options input { width:auto; margin:0; }
h2 { font-size:18px; }.editor-tabs,.editor-actions { display:flex; gap:8px; flex-wrap:wrap; }.editor-actions { justify-content:flex-end; margin:20px 0; }
button { border:1px solid #8baade; border-radius:6px; background:#edf4ff; color:#263443; }button[aria-pressed=true] { background:#cfe0ff; }
.markdown-help { align-self:start; padding:24px; border:1px solid #aab9ce; border-radius:38px; background:#f7f9fc; margin-top:16px; overflow-wrap:anywhere; }.markdown-help p { margin:28px 0; }
.success { padding:12px; background:#e5f5eb; color:#215834; }.article-detail { background:white; padding:24px; border-radius:16px; }
@media(max-width:760px) { .editor-layout,.classification-fields { grid-template-columns:1fr; }.article-page { padding:0 16px; }.markdown-help { margin-top:0; } }
</style>