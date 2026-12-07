<script setup>
// Shared create/edit form for categories and tags (the wireframe uses one form for both).
import { ref, reactive, computed, watch, nextTick, onBeforeUnmount } from 'vue'
import { useRoute, useRouter, RouterLink } from 'vue-router'
import { getAdminClassification, createAdminClassification, updateAdminClassification, deleteAdminClassification } from '../api/adminClassifications'
import { errorMessage } from '../api/client'
import { classificationKinds, suggestSlug, validateClassification, classificationBody, conflictField, deleteDescription, deleteNotice, FALLBACK_CATEGORY } from '../adminClassification'
import '../assets/admin-users.css'

const route = useRoute(), router = useRouter()
const kind = computed(() => route.meta.classification)
const label = computed(() => classificationKinds[kind.value] ?? classificationKinds.category)
const isNew = computed(() => !route.params.id)
const item = ref(null), form = reactive({ name: '', slug: '', description: '' }), errors = ref({})
const loading = ref(false), busy = ref(false), error = ref(''), success = ref(''), dialog = ref(null)
let generation = 0, slugTouched = false
const date = v => new Date(v + 'Z').toLocaleString('ja-JP', { timeZone: 'Asia/Tokyo' })
const slugChanged = computed(() => item.value && form.slug.trim() !== item.value.slug)
// The その他 category receives articles of deleted categories: no delete, no rename.
const isFallback = computed(() => kind.value === 'category' && !!item.value?.fallback)

function fill(data) {
  item.value = data
  form.name = data?.name ?? ''; form.slug = data?.slug ?? ''; form.description = data?.description ?? ''
}
function takeNotice() {
  const message = window.history.state?.notice
  if (message) window.history.replaceState({ ...window.history.state, notice: null }, '')
  return message || ''
}
async function load() {
  const n = ++generation
  errors.value = {}; error.value = ''; success.value = takeNotice(); slugTouched = false; fill(null)
  if (isNew.value) return
  loading.value = true
  try {
    const data = await getAdminClassification(kind.value, route.params.id)
    if (n === generation) fill(data)
  } catch (e) { if (n === generation) error.value = errorMessage(e) }
  finally { if (n === generation) loading.value = false }
}

// While creating, keep suggesting a slug from the name until the slug is edited by hand.
watch(() => form.name, name => { if (isNew.value && !slugTouched) form.slug = suggestSlug(name) })

async function focusFirstError() {
  await nextTick()
  document.querySelector('.classification-form [aria-invalid="true"]')?.focus()
}
async function save() {
  if (busy.value) return
  success.value = ''; error.value = ''
  errors.value = validateClassification(kind.value, form)
  if (Object.keys(errors.value).length) return focusFirstError()
  busy.value = true
  const n = generation, body = classificationBody(kind.value, form)
  try {
    if (isNew.value) {
      const created = await createAdminClassification(kind.value, body)
      if (n === generation) router.replace({ path: label.value.path + '/' + created.id, state: { notice: label.value.noun + 'を作成しました。' } })
    } else {
      const updated = await updateAdminClassification(kind.value, item.value.id, body)
      if (n === generation) { fill(updated); success.value = '変更を保存しました。' }
    }
  } catch (e) {
    if (n !== generation) return
    const field = e.response?.status === 409 && conflictField(e.response.data?.code)
    if (field) { errors.value = { [field[0]]: field[1] }; focusFirstError() } else error.value = errorMessage(e)
  } finally { busy.value = false }
}

async function askDelete() { await nextTick(); dialog.value.showModal() }
function cancelDelete() { if (!busy.value) dialog.value.close() }
async function confirmDelete() {
  if (busy.value) return
  busy.value = true; error.value = ''; success.value = ''
  const n = generation, target = item.value
  try {
    await deleteAdminClassification(kind.value, target.id)
    dialog.value?.close()
    if (n === generation) router.replace({ path: label.value.path, state: { notice: deleteNotice(kind.value, target) } })
  } catch (e) {
    dialog.value?.close()
    if (n === generation) error.value = errorMessage(e)
  } finally { busy.value = false }
}

watch(() => route.fullPath, () => { if (!kind.value) return; dialog.value?.close(); load() }, { immediate: true })
onBeforeUnmount(() => { generation++ })
</script>

<template>
  <div class="admin-users admin-classification-detail">
    <RouterLink :to="label.path" class="user-detail-link">{{ label.noun }}一覧に戻る</RouterLink>
    <h1>{{ isNew ? label.noun + 'の新規作成' : label.noun + 'の編集' }}</h1>
    <p v-if="loading" role="status">{{ label.noun }}を読み込み中…</p>
    <p v-if="error" role="alert" class="panel">{{ error }}</p>
    <p v-if="success" role="status" class="panel">{{ success }}</p>
    <button v-if="!loading && !isNew && !item" @click="load">再試行</button>

    <form v-if="isNew || item" class="panel classification-form" novalidate @submit.prevent="save">
      <h2>{{ label.noun }}情報</h2>
      <div class="field">
        <label for="classification-name">{{ label.noun }}名 <span aria-hidden="true">*</span></label>
        <div>
          <input id="classification-name" name="name" v-model="form.name" maxlength="100" required :readonly="isFallback"
            :aria-invalid="!!errors.name" aria-describedby="classification-name-hint classification-name-error">
          <p v-if="isFallback" id="classification-name-hint" class="muted fallback-note">このカテゴリは削除されたカテゴリの記事の移動先です。名前の変更と削除はできません（slug・説明は変更できます）。</p>
          <p v-if="errors.name" id="classification-name-error" class="field-error">{{ errors.name }}</p>
        </div>
      </div>
      <div class="field">
        <label for="classification-slug">slug <span aria-hidden="true">*</span></label>
        <div>
          <input id="classification-slug" name="slug" v-model="form.slug" maxlength="100" required autocapitalize="off" spellcheck="false"
            :aria-invalid="!!errors.slug" aria-describedby="classification-slug-hint classification-slug-error" @input="slugTouched = true">
          <p id="classification-slug-hint" class="muted">URL に使用する識別子（英小文字・数字・ハイフン）</p>
          <p v-if="slugChanged" class="field-warning">slug を変更すると、この{{ label.noun }}で絞り込んだ既存の URL は使えなくなります。</p>
          <p v-if="errors.slug" id="classification-slug-error" class="field-error">{{ errors.slug }}</p>
        </div>
      </div>
      <div v-if="kind === 'category'" class="field">
        <label for="classification-description">説明</label>
        <div>
          <textarea id="classification-description" name="description" v-model="form.description" maxlength="1000" rows="4"
            :aria-invalid="!!errors.description" aria-describedby="classification-description-count classification-description-error"></textarea>
          <p id="classification-description-count" class="muted">{{ form.description.length }} / 1000</p>
          <p v-if="errors.description" id="classification-description-error" class="field-error">{{ errors.description }}</p>
        </div>
      </div>
      <dl v-if="item" class="classification-meta">
        <dt>記事数</dt><dd>{{ item.articleCount }} 件（公開・下書き、参照のみ）</dd>
        <dt>作成</dt><dd>{{ date(item.createdAt) }} JST</dd>
        <dt>更新</dt><dd>{{ date(item.updatedAt) }} JST</dd>
      </dl>
      <div class="form-actions">
        <RouterLink :to="label.path" class="user-detail-link">キャンセル</RouterLink>
        <button class="primary" :disabled="busy">{{ busy ? '保存中…' : isNew ? '作成する' : '変更を保存' }}</button>
      </div>
    </form>

    <section v-if="item && !isFallback" class="panel user-actions delete-section">
      <h2>{{ label.noun }}の削除</h2>
      <p v-if="kind === 'tag'">規約に反するタグなどを削除します。記事本体は削除されず、各記事からこのタグが外れます。</p>
      <p v-else>このカテゴリの記事は削除されず、「{{ FALLBACK_CATEGORY }}」カテゴリに移動します。</p>
      <div><button class="admin-danger" :disabled="busy" @click="askDelete">{{ label.noun }}を削除する</button></div>
    </section>

    <dialog v-if="item && !isFallback" ref="dialog" class="admin-confirm" aria-labelledby="classification-delete-title" @cancel="busy ? $event.preventDefault() : cancelDelete()">
      <h2 id="classification-delete-title">{{ label.noun }}を削除しますか？</h2>
      <p>{{ kind === 'tag' ? '#' : '' }}{{ item?.name }}</p>
      <p>{{ deleteDescription(kind, item) }}</p>
      <div class="user-actions">
        <button autofocus :disabled="busy" @click="cancelDelete">キャンセル</button>
        <button class="admin-danger" :disabled="busy" @click="confirmDelete">{{ busy ? '削除中…' : '削除する' }}</button>
      </div>
    </dialog>
  </div>
</template>

<style scoped>
.admin-classification-detail .panel { margin-top: 20px; min-width: 0 }
.classification-form h2 { font-size: 19px; margin: 0 0 20px }
.field { display: grid; grid-template-columns: 160px minmax(0, 1fr); gap: 8px 20px; margin-bottom: 20px }
.field label { font-weight: 650; font-size: 14px; padding-top: 11px }
.field input, .field textarea { box-sizing: border-box; width: 100%; min-height: 44px; border: 1px solid var(--ui-border); border-radius: 9px; padding: 10px; background: white; color: var(--ui-text); font: inherit }
.field textarea { resize: vertical }
.field [aria-invalid="true"] { border-color: #b42336 }
.field p { margin: 6px 0 0; font-size: 12px }
.field-error { color: #b42336 }
.field-warning { color: #8a5a00 }
.field input[readonly] { background: var(--ui-bg); color: var(--ui-muted) }
.classification-meta { display: grid; grid-template-columns: 160px 1fr; gap: 10px 20px; font-size: 14px }
.classification-meta dt { font-weight: 650 }
.classification-meta dd { margin: 0 }
.form-actions { display: flex; justify-content: flex-end; gap: 12px; margin-top: 24px }
.admin-users .primary { background: var(--ui-primary); color: white; border-color: var(--ui-primary) }
.admin-users .primary:hover:not(:disabled) { background: #0a4fc4 }
.admin-users .admin-danger { background: #b42336; color: white; border-color: #b42336 }
.admin-users .admin-danger:hover:not(:disabled) { background: #941e2e }
.admin-users :is(input, textarea):focus-visible { outline: 3px solid #9ac3ff; outline-offset: 2px }
@media (max-width: 600px) {
  .field, .classification-meta { grid-template-columns: 1fr }
  .field label { padding-top: 0 }
  .form-actions { flex-direction: column-reverse }
}
</style>
