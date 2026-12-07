<script>
// Memory only: recover an expired session edit after the same user logs in again.
const recoveries = new Map()
</script>
<script setup>
import { jstDateTime } from '../dateFormat'
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRoute, useRouter, RouterLink, onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { getArticle, createArticle, updateArticle } from '../api/article'
import { getCategories, getEditorTags } from '../api/classification'
import { errorMessage } from '../api/client'
import { useAuthStore } from '../stores/auth'
import MarkdownContent from '../components/MarkdownContent.vue'
import ArticleThumbnail from '../components/ArticleThumbnail.vue'
import TagPicker from '../components/TagPicker.vue'
import UiIcon from '../components/UiIcon.vue'
import { isSafeImageUrl } from '../imageUrl'
import ImageUploadButton from '../components/ImageUploadButton.vue'
import ArticleLike from '../components/ArticleLike.vue'
import ArticleComments from '../components/ArticleComments.vue'
import ArticleDeleteButton from '../components/ArticleDeleteButton.vue'
const route = useRoute(), router = useRouter(), auth = useAuthStore()
const editing = computed(() => Boolean(route.meta.edit || route.meta.create))
const article = ref(null), categories = ref([]), tags = ref([])
const loading = ref(true), saving = ref(false), imageUploading = ref(false), error = ref(''), ready = ref(false), preview = ref(false), notice = ref('')
const form = reactive({ title: '', content: '', categoryId: null, tagIds: [], status: 'DRAFT', coverImageUrl: '' })
const classificationsLoading = ref(false), classificationsError = ref(''), classificationsReady = ref(false)
const imageInvalid = computed(() => !isSafeImageUrl(form.coverImageUrl.trim()))
const snapshot = () => JSON.stringify(form)
const original = ref(''), dirty = computed(() => ready.value && editing.value && snapshot() !== original.value)
const tagCreating = ref(false)
function learnTags(values) { tags.value = [...new Map([...tags.value, ...values].map(t => [t.id, t])).values()] }
let generation = 0, editorUserId = null
function mayLeave(to) {
  if (to.name === 'login' && !auth.isAuthenticated) {
    if (dirty.value && editorUserId !== null) recoveries.set(editorUserId + route.path, { form: { ...form, tagIds: [...form.tagIds] }, tags: [...tags.value] })
    return true
  }
  if (saving.value || tagCreating.value || imageUploading.value) return false
  return !dirty.value || window.confirm('未保存の変更があります。保存せずに移動しますか？')
}
onBeforeRouteLeave(mayLeave)
onBeforeRouteUpdate(mayLeave)
function beforeUnload(event) { if (dirty.value || saving.value || tagCreating.value || imageUploading.value) { event.preventDefault(); event.returnValue = '' } }
window.addEventListener('beforeunload', beforeUnload)
onBeforeUnmount(() => { generation++; window.removeEventListener('beforeunload', beforeUnload) })
async function load() {
  const current = ++generation
  loading.value = true; error.value = ''; article.value = null; ready.value = false; preview.value = false
  try {
    if (editing.value) { await auth.loadProfile(); editorUserId = auth.user.id }
    // Owner actions on the detail page need the current user even if comments fail to load.
    else if (auth.isAuthenticated && !auth.user) auth.loadProfile().catch(() => {})
    const value = route.meta.create ? null : await getArticle(route.params.id)
    if (current !== generation) return
    if (route.meta.edit && String(value.author.id) !== String(auth.user.id)) {
      error.value = 'この記事を編集する権限がありません（403）。'; return
    }
    article.value = value
    tags.value = value?.tags ?? []
    Object.assign(form, { title: value?.title ?? '', content: value?.content ?? '',
      categoryId: value?.category?.id ?? null, tagIds: value?.tags.map(t => t.id) ?? [], status: value?.status ?? 'DRAFT', coverImageUrl: value?.coverImageUrl ?? '' })
    original.value = snapshot(); ready.value = true
    if (editing.value) await loadClassifications(current)
    const recoveryKey = editorUserId + route.path
    if (editing.value && recoveries.has(recoveryKey)) { const recovery = recoveries.get(recoveryKey); Object.assign(form, recovery.form); learnTags(recovery.tags); recoveries.delete(recoveryKey) }
  } catch (e) { if (current === generation) error.value = errorMessage(e) }
  finally { if (current === generation) loading.value = false }
}
async function loadClassifications(current = generation) {
  classificationsLoading.value = true; classificationsError.value = ''; classificationsReady.value = false
  try {
    const [categoryData, tagData] = await Promise.all([getCategories(), getEditorTags()])
    if (current !== generation) return
    if (!Array.isArray(categoryData) || !Array.isArray(tagData)) throw new Error('Invalid classification response')
    categories.value = categoryData; learnTags(tagData); classificationsReady.value = true
  } catch { if (current === generation) classificationsError.value = 'カテゴリ・タグの取得に失敗しました。再試行してください。' }
  finally { if (current === generation) classificationsLoading.value = false }
}
async function save(status) {
  if (saving.value || tagCreating.value || imageUploading.value || !ready.value || !classificationsReady.value || classificationsLoading.value) return
  error.value = ''
  if (!form.title.trim() || form.title.trim().length > 50 || !form.content.trim() || form.content.length > 100000) {
    error.value = 'タイトル（1〜50文字）と本文（1〜100000文字）を入力してください。'; return
  }
  if (imageInvalid.value) { error.value = '画像URLが正しくありません。画像をアップロードするか、1000文字以内の有効なHTTP/HTTPSアドレスを入力してください。'; return }
  const tagIds = [...new Set(form.tagIds)]
  if (tagIds.length > 20 || tagIds.some(id => !tags.value.some(t => t.id === id)) ||
      (form.categoryId !== null && !categories.value.some(c => c.id === form.categoryId))) {
    error.value = '有効なカテゴリとタグ（最大20件）を選択してください。'; return
  }
  saving.value = true
  try {
    const data = { title: form.title.trim(), content: form.content, categoryId: form.categoryId, tagIds, status, coverImageUrl: form.coverImageUrl.trim() || null }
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
        <header class="editor-heading">
          <div><h1><UiIcon name="pencil"/>{{ route.meta.create ? '記事を作成' : '記事を編集' }}</h1><p>学んだことや技術の知見を、あなたの言葉で共有しましょう。</p></div>
          <span class="edit-indicator">{{ dirty ? '未保存の変更あり' : '編集中' }}</span>
        </header>
        <form class="editor-form" novalidate @submit.prevent="save(form.status)">
          <fieldset class="editor-layout" :disabled="saving">
            <div class="editor-main">
              <section class="editor-card" aria-labelledby="article-basics">
                <div class="section-heading"><h2 id="article-basics"><UiIcon name="file"/>記事の基本情報</h2></div>
                <label class="title-field"><span class="field-label">タイトル <span class="required-mark">必須</span></span><input v-model="form.title" data-testid="title" maxlength="50" required placeholder="伝えたい内容がわかるタイトルを入力"></label>
                <p class="field-count">{{ form.title.length }} / 50文字</p>
                <p v-if="classificationsLoading" role="status" class="inline-notice">カテゴリ・タグを読み込み中…</p>
                <p v-if="classificationsError" role="alert" class="inline-notice">{{ classificationsError }} <button type="button" @click="loadClassifications()">再試行</button></p>
                <div class="classification-fields">
                  <div class="category-field">
                    <label for="article-category" class="field-label">カテゴリ <span class="optional-mark">任意</span></label>
                    <select id="article-category" v-model="form.categoryId" data-testid="category" :disabled="!classificationsReady || classificationsLoading"><option :value="null">カテゴリなし</option><option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option></select>
                    <p class="field-hint">記事のテーマに合うカテゴリを選択してください。</p>
                    <p v-if="classificationsReady && !categories.length" class="empty-categories field-hint">カテゴリはまだ登録されていません。カテゴリなしで保存できます。</p>
                  </div>
                  <TagPicker v-model="form.tagIds" :tags="tags" :disabled="!classificationsReady || classificationsLoading || saving" @learn="learnTags" @busy="tagCreating = $event"/>
                </div>
              </section>
              <section class="editor-card body-card" aria-labelledby="article-body">
                <div class="section-heading"><h2 id="article-body"><UiIcon name="file"/>本文 <span class="required-mark">必須</span></h2><span class="field-hint">Markdown形式</span></div>
                <div class="editor-toolbar">
                  <div class="editor-tabs" aria-label="本文の表示切り替え"><button type="button" :aria-pressed="!preview" @click="preview = false"><UiIcon name="file"/>入力</button><button type="button" :aria-pressed="preview" @click="preview = true"><UiIcon name="eye"/>プレビュー</button></div>
                  <span class="field-hint">{{ form.content.length.toLocaleString('ja-JP') }}文字</span>
                </div>
                <div v-if="preview" class="preview" data-testid="preview"><MarkdownContent :content="form.content"/><p v-if="!form.content" class="preview-empty">本文を入力すると、ここにプレビューが表示されます。</p></div>
                <textarea v-else v-model="form.content" data-testid="content" aria-label="Markdown 本文" maxlength="100000" rows="20" required placeholder="## はじめに&#10;&#10;記事の内容をMarkdownで書いてみましょう。"></textarea>
                <p class="field-hint body-note">公開前にプレビューで見出しやコードの表示を確認できます。</p>
              </section>
              <section class="editor-card" aria-labelledby="article-cover">
                <div class="section-heading"><h2 id="article-cover"><UiIcon name="image"/>サムネイル画像 <span class="optional-mark">任意</span></h2></div>
                <div class="cover-layout">
                  <div><ImageUploadButton :disabled="saving" @uploaded="form.coverImageUrl = $event" @busy="imageUploading = $event"/>
                    <label class="field-label">画像URL<input v-model="form.coverImageUrl" data-testid="cover-url" type="text" inputmode="url" maxlength="1000" placeholder="https://example.com/image.jpg"></label>
                    <p class="field-hint">画像をアップロードするか、HTTP / HTTPSの画像URLを指定できます。</p>
                    <p v-if="imageInvalid" role="alert">有効な画像URLを入力してください。</p>
                    <button class="quiet-button" type="button" @click="form.coverImageUrl = ''">画像をクリア</button>
                  </div>
                  <div class="cover-preview"><ArticleThumbnail :url="form.coverImageUrl.trim()"/></div>
                </div>
              </section>
            </div>
            <aside class="editor-sidebar" aria-label="記事の保存と編集ガイド">
              <section class="editor-card publish-card">
                <h2><UiIcon name="send"/>保存・公開</h2>
                <p class="field-hint">下書きは自分だけが閲覧できます。準備ができたら公開しましょう。</p>
                <label v-if="route.meta.edit" class="field-label">保存する状態<select v-model="form.status" data-testid="status"><option value="DRAFT">下書き</option><option value="PUBLISHED">公開</option></select></label>
                <p class="save-state" role="status">{{ saving ? '保存中…' : dirty ? '変更はまだ保存されていません。' : '編集内容を確認して保存してください。' }}</p>
                <p v-if="error" class="action-error">{{ error }}</p>
                <div class="editor-actions">
                  <button class="secondary-button" type="button" data-testid="draft" :disabled="!classificationsReady || classificationsLoading || tagCreating || imageUploading" @click="save('DRAFT')"><UiIcon name="save"/>下書き保存</button>
                  <button class="primary-button" type="button" data-testid="publish" :disabled="!classificationsReady || classificationsLoading || tagCreating || imageUploading" @click="save('PUBLISHED')"><UiIcon name="send"/>公開する</button>
                  <button v-if="route.meta.edit" class="secondary-button" type="submit" :disabled="!classificationsReady || classificationsLoading || tagCreating || imageUploading">変更を保存</button>
                  <button class="quiet-button cancel-button" type="button" @click="router.push(route.meta.create ? '/mypage' : '/articles/' + article.id)">キャンセル</button>
                </div>
              </section>
              <section class="editor-card input-status" aria-labelledby="input-status-heading">
                <h2 id="input-status-heading"><UiIcon name="chart"/>入力状況</h2>
                <dl><div><dt>タイトル</dt><dd>{{ form.title.length }} / 50文字</dd></div><div><dt>本文</dt><dd>{{ form.content.length.toLocaleString('ja-JP') }}文字</dd></div><div><dt>タグ</dt><dd>{{ form.tagIds.length }} / 20件</dd></div></dl>
              </section>
              <section class="editor-card markdown-help" aria-labelledby="markdown-help-heading">
                <h2 id="markdown-help-heading"><UiIcon name="book"/>Markdownの書き方</h2>
                <dl><div><dt>見出し</dt><dd><code>## 見出し</code></dd></div><div><dt>太字</dt><dd><code>**太字**</code></dd></div><div><dt>リスト</dt><dd><code>- 項目</code></dd></div><div><dt>リンク</dt><dd><code>[名前](URL)</code></dd></div></dl>
                <p class="field-hint">コードは3つのバッククォートで囲みます。</p><pre>```java
// コード
```</pre>
                <p class="field-hint">表は | 列 | 列 | と区切り行で記述します。HTML・スクリプト・本文への画像埋め込みは無効です。</p>
              </section>
            </aside>
          </fieldset>
        </form>
      </template>
      <article v-else-if="article" class="article-detail">
        <h1>{{ article.title }}</h1><p>{{ article.author.displayName }} · <time :datetime="article.createdAt">{{ jstDateTime(article.createdAt) }}</time><template v-if="article.updatedAt && jstDateTime(article.updatedAt) !== jstDateTime(article.createdAt)">（更新：<time :datetime="article.updatedAt">{{ jstDateTime(article.updatedAt) }}</time>）</template> · {{ article.status === 'DRAFT' ? '下書き' : '公開' }}</p>
        <p class="detail-taxonomy"><span v-if="article.category" class="category-badge">{{ article.category.name }}</span> <span v-for="tag in article.tags" :key="tag.id"> #{{ tag.name }}</span></p>
        <ArticleThumbnail :url="article.coverImageUrl || ''"/>
        <MarkdownContent :content="article.content"/>
        <ArticleLike :key="'likes-' + article.id" :article-id="article.id"/>
        <p><a href="#article-comments">コメント ↓</a></p>
        <ArticleComments :key="'comments-' + article.id" :article-id="article.id"/>
        <div v-if="String(article.author.id) === String(auth.user?.id)" class="detail-owner-actions">
          <RouterLink class="detail-edit-link" :to="'/articles/' + article.id + '/edit'">記事を編集</RouterLink>
          <ArticleDeleteButton :article-id="article.id" :title="article.title" @deleted="router.replace({ name: 'mypage', query: { deleted: '1' } })"/>
        </div>
      </article>
    </template>
  </main>
</template>
<style scoped>
.article-page { max-width:1320px; margin:24px auto; }
.editor-page { max-width:1400px; padding:0 24px 48px; color:#101a34; position:relative; isolation:isolate; }
.editor-page::before { content:""; position:fixed; inset:0; z-index:-1; pointer-events:none; background:linear-gradient(125deg,#f4f9ff,#f8fbff 55%,#edf5ff); }
.editor-heading { display:flex; align-items:center; justify-content:space-between; gap:20px; margin-bottom:24px; }
.editor-heading h1 { display:flex; align-items:center; gap:16px; margin:0 0 8px; font-size:34px; letter-spacing:-.035em; line-height:1.4; }
.editor-heading p { margin:0; color:#263553; font-size:16px; line-height:1.8; }
.edit-indicator { flex-shrink:0; background:#eef4ff; color:#315fa6; border:1px solid #d8e5fa; border-radius:20px; padding:6px 12px; font-size:12px; }
.editor-layout { display:grid; grid-template-columns:minmax(0,2.37fr) minmax(320px,1fr); gap:20px; margin:0; min-width:0; }
.editor-main { display:grid; gap:20px; min-width:0; }
.editor-card { padding:24px 28px; background:#fff; border:1px solid #d1def2; border-radius:20px; box-shadow:0 3px 9px #254f8510; min-width:0; }
.editor-card h2 { display:flex; align-items:center; gap:10px; margin:0; font-size:20px; font-weight:700; }
.section-heading { display:flex; align-items:center; justify-content:space-between; gap:12px; margin-bottom:20px; }
.field-label { font-size:16px; font-weight:650; margin:0; }
.title-field { margin:0; }.title-field input { font-size:18px; padding:14px; }
.required-mark,.optional-mark { display:inline-block; font-size:12px; font-weight:500; vertical-align:middle; padding:2px 6px; border-radius:4px; margin-left:5px; }
.required-mark { color:#a61d42; background:#ffe5ec; }.optional-mark { color:#64748b; background:#f1f5f9; }
.editor-form input,.editor-form select,.editor-form textarea { border:1px solid #cbd5e1; border-radius:8px; background:#fff; color:#24334a; }
.editor-form input::placeholder,.editor-form textarea::placeholder { color:#8693a6; }
.editor-form input:focus-visible,.editor-form select:focus-visible,.editor-form textarea:focus-visible,.editor-form button:focus-visible { outline:3px solid #93b9fa; outline-offset:2px; }
.field-hint { color:#52617d; font-size:13px; font-weight:400; line-height:1.75; }
.field-count { text-align:right; font-size:13px; color:#52617d; margin:6px 0 14px; }
.classification-fields { display:grid; grid-template-columns:minmax(0,1fr) minmax(0,1fr); gap:24px; align-items:start; border-top:1px solid #edf1f6; padding-top:16px; }
.category-field { min-width:0; }.category-field select { margin-top:12px; min-height:44px; }
.category-field .field-hint { margin-top:10px; }
.editor-sidebar { position:sticky; top:20px; align-self:start; display:grid; gap:16px; min-width:0; }
.editor-sidebar .editor-card { padding:22px 24px; }
.editor-sidebar h2 { font-size:20px; }
.publish-card { border-top:3px solid #0861ff; }
.publish-card .field-hint { margin:12px 0 16px; }
.save-state { margin:16px 0; font-size:12px; color:#64748b; line-height:1.7; }
.action-error { font-size:12px; color:#b91c1c; overflow-wrap:anywhere; }
.editor-actions { display:grid; grid-template-columns:1fr 1fr; gap:10px; }
.editor-form button { border:1px solid #cbd5e1; border-radius:8px; color:#334155; background:white; font-size:15px; font-weight:600; min-height:44px; transition:background .15s,border-color .15s; }
.editor-form button:not(:disabled):hover { background:#f1f5f9; border-color:#94a3b8; }
.editor-form .primary-button { background:#0861ff; color:white; border-color:#0861ff; }
.editor-form .primary-button:not(:disabled):hover { background:#1d4ed8; border-color:#1d4ed8; }
.editor-form .secondary-button { background:white; color:#152342; border-color:#4c8aff; }
.editor-form .quiet-button { border-color:transparent; background:transparent; color:#64748b; }
.editor-actions .cancel-button:last-child:nth-child(3) { grid-column:1/-1; }
.input-status dl,.markdown-help dl { margin:16px 0 0; }
.input-status dl>div,.markdown-help dl>div { display:flex; align-items:baseline; justify-content:space-between; gap:12px; margin:0; padding:7px 0; border-bottom:1px solid #e3eaf6; font-size:14px; }
.input-status dt,.markdown-help dt { color:#24334a; }.input-status dd,.markdown-help dd { margin:0; }
.input-status dd { font-variant-numeric:tabular-nums; font-weight:600; }
.markdown-help code { color:#3a5276; }.markdown-help pre { background:#f4f7fb; border:1px solid #e8edf5; border-radius:8px; padding:12px; font-size:12px; line-height:1.6; overflow:auto; }
.editor-toolbar { display:flex; align-items:center; justify-content:space-between; gap:12px; margin-bottom:14px; }
.editor-tabs { display:flex; background:#f1f5f9; border-radius:9px; padding:4px; gap:4px; }
.editor-tabs button { background:transparent; border-color:transparent; min-height:34px; padding:5px 16px; white-space:nowrap; }
.editor-toolbar { flex-wrap:wrap; }
.editor-tabs button[aria-pressed=true] { background:#f3f7ff; border-color:transparent; border-bottom-color:#0861ff; color:#0861ff; box-shadow:none; }
.editor-form textarea,.preview { min-height:360px; padding:20px; margin:0; border:1px solid #d5deea; border-radius:10px; box-sizing:border-box; background:white; line-height:1.85; overflow-wrap:anywhere; }
.editor-form textarea { resize:vertical; font-family:ui-monospace,monospace; font-size:15px; }
.preview-empty { color:#8491a4; font-size:14px; }.body-note { margin:12px 0 0; }
.cover-layout { display:grid; grid-template-columns:minmax(0,1fr) 180px; gap:24px; align-items:start; }
.cover-preview { min-width:0; }.cover-layout .field-label { font-size:13px; }.cover-layout .quiet-button { padding-left:0; }
.inline-notice { font-size:13px; line-height:1.8; }
.success { padding:12px; background:#e5f5eb; color:#215834; }
.article-detail { min-width:0; background:white; padding:24px; border-radius:16px; }
.editor-heading h1>.ui-icon,.editor-card h2>.ui-icon { color:#0861ff; }
.editor-card h2>.ui-icon { width:23px; height:23px; }
.editor-form .editor-actions button,.editor-tabs button { display:inline-flex; align-items:center; justify-content:center; gap:9px; }
.editor-tabs button { border-radius:5px; border-bottom-width:2px; }
.input-status dl>div:last-child,.markdown-help dl>div:last-child { border-bottom:0; }
@media(max-width:1020px) {
  .editor-layout { grid-template-columns:minmax(0,1fr) 260px; gap:18px; }.editor-card { padding:20px; }
  .classification-fields { gap:16px; }.section-heading>.field-hint { display:none; }
}
@media(max-width:820px) {
  .editor-page { padding:0 18px 160px; }.editor-layout { grid-template-columns:1fr; }
  .editor-sidebar { position:static; }.editor-heading { align-items:flex-start; }.editor-heading h1 { font-size:25px; }
  .edit-indicator { font-size:12px; padding:5px 8px; }.editor-heading p { font-size:13px; }
  .editor-actions { position:fixed; bottom:0; left:0; right:0; z-index:20; background:#fffffff5; backdrop-filter:blur(10px); border-top:1px solid #dbe4f0; box-shadow:0 -4px 16px #24334a08; padding:12px 18px calc(12px + env(safe-area-inset-bottom)); gap:8px; }
  .editor-actions button { min-height:44px; }.editor-actions .cancel-button:last-child:nth-child(3) { min-height:32px; }
  .editor-form input,.editor-form select,.editor-form textarea { scroll-margin-bottom:160px; }
}
@media(max-width:540px) {
  .classification-fields,.cover-layout { grid-template-columns:1fr; }.classification-fields { gap:24px; }
  .editor-card { padding:18px; border-radius:12px; }.editor-heading { flex-wrap:wrap; gap:12px; margin-bottom:20px; }
  .cover-preview { max-width:260px; }.editor-form textarea,.preview { padding:14px; min-height:360px; }
  .editor-toolbar { gap:8px; }.editor-tabs button { padding:5px 12px; }.editor-toolbar>.field-hint { font-size:12px; }
}
</style>
