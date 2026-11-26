<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import UiIcon from './UiIcon.vue'
import { searchTags, createTag } from '../api/classification'
import { errorMessage } from '../api/client'
import { useAuthStore } from '../stores/auth'
const props = defineProps({ modelValue: { type: Array, required: true }, tags: { type: Array, required: true }, disabled: Boolean })
const emit = defineEmits(['update:modelValue', 'learn', 'busy'])
const auth = useAuthStore()
const query = ref(''), results = ref([]), loading = ref(false), creating = ref(false), error = ref(''), notice = ref('')
const normalize = value => value.normalize('NFKC').replace(/\s+/gu, ' ').trim().toLowerCase()
const selected = computed(() => props.modelValue.map(id => props.tags.find(t => t.id === id) ?? { id, name: 'タグ #' + id }))
const exact = computed(() => [...props.tags, ...results.value].find(t => normalize(t.name) === normalize(query.value)))
const full = computed(() => props.modelValue.length >= 20)
let timer, controller, generation = 0, alive = true
watch(() => props.tags, value => { if (!query.value.trim()) results.value = value.slice(0, 20) }, { immediate: true })
watch(query, () => {
  clearTimeout(timer); controller?.abort(); ++generation
  error.value = ''; notice.value = ''; results.value = []; loading.value = true
  timer = setTimeout(search, 300)
})
async function search() {
  const current = ++generation
  controller?.abort(); controller = new AbortController()
  loading.value = true; error.value = ''
  try {
    const data = await searchTags(query.value, controller.signal)
    if (!alive || current !== generation) return
    results.value = data; emit('learn', data)
  } catch (e) { if (alive && current === generation && e.code !== 'ERR_CANCELED') error.value = errorMessage(e) }
  finally { if (alive && current === generation) loading.value = false }
}
function select(tag) {
  if (props.disabled || creating.value || props.modelValue.includes(tag.id) || full.value) return
  emit('learn', [tag]); emit('update:modelValue', [...props.modelValue, tag.id])
  notice.value = 'タグを選択しました。'
}
function remove(id) { emit('update:modelValue', props.modelValue.filter(value => value !== id)) }
async function add() {
  if (props.disabled || creating.value || full.value || !query.value.trim()) return
  if (!auth.isAuthenticated) { error.value = 'タグの作成にはログインが必要です。'; return }
  if (exact.value) { select(exact.value); return }
  creating.value = true; emit('busy', true); error.value = ''; notice.value = ''
  try {
    const tag = await createTag(query.value)
    if (!alive) return
    emit('learn', [tag])
    if (!props.modelValue.includes(tag.id)) emit('update:modelValue', [...props.modelValue, tag.id])
    query.value = ''; await nextTick(); notice.value = 'タグを追加しました。既存のタグは再利用されます。'
  } catch (e) { if (alive) error.value = errorMessage(e) }
  finally { creating.value = false; emit('busy', false) }
}
onBeforeUnmount(() => { alive = false; ++generation; clearTimeout(timer); controller?.abort() })
</script>
<template>
  <fieldset class="tag-picker" :disabled="disabled || creating">
    <legend>タグ <span class="optional-mark">任意</span></legend>
    <div class="tag-surface">
    <div class="selected-area">
      <p class="tag-section-label">選択中のタグ <span>（{{ modelValue.length }}/20）</span></p>
      <div class="selected-tags" aria-label="選択中のタグ">
        <button v-for="tag in selected" :key="tag.id" type="button" :data-tag-remove="tag.id" :aria-label="tag.name + 'を解除'" @click="remove(tag.id)"><span>{{ tag.name }}</span><span aria-hidden="true" class="chip-remove">×</span></button>
        <span v-if="!selected.length" class="selection-empty">タグを選んで記事を見つけやすくしましょう。</span>
      </div>
    </div>
    <p v-if="full" class="tag-limit" role="status">20件まで選択できます。追加するにはタグを解除してください。</p>
    <label class="tag-search-label"><span class="sr-only">タグを検索・追加</span><UiIcon name="search"/><input v-model="query" data-testid="tag-search" maxlength="100" placeholder="タグを検索、または新しく追加" @keydown.enter.prevent="add"></label>
    <p v-if="loading" class="tag-feedback" role="status">タグを検索中…</p>
    <p v-if="creating" class="tag-feedback" role="status">タグを追加中…</p>
    <p v-if="error" class="tag-error" role="alert">{{ error }} <button type="button" @click="search">再検索</button></p>
    <p v-if="notice" class="tag-success" role="status">{{ notice }}</p>
    <p class="tag-section-label candidate-label">候補のタグ</p>
    <div class="tag-options" aria-label="タグの検索結果">
      <button v-for="tag in results" :key="tag.id" type="button" :data-tag-option="tag.id" :class="{ chosen: modelValue.includes(tag.id) }" :disabled="full || modelValue.includes(tag.id)" @click="select(tag)"><span aria-hidden="true">{{ modelValue.includes(tag.id) ? '✓' : '+' }}</span> {{ tag.name }}<span v-if="modelValue.includes(tag.id)" class="sr-only">（選択済み）</span></button>
    </div>
    <p v-if="!loading && !error && !results.length" class="empty-tags">該当するタグはありません。新しいタグを追加できます。</p>
    <button v-if="query.trim() && !exact && !loading && !error" class="create-tag" type="button" data-testid="tag-create" :disabled="full || !auth.isAuthenticated" @click="add"><span class="new-tag-name">「{{ query.trim() }}」</span><span>＋ 新しいタグとして追加</span></button>
    </div>
    <p class="tag-hint">候補は最大20件。同じタグは自動的に再利用されます。</p>
  </fieldset>
</template>
<style scoped>
.tag-picker { min-width:0; margin:0; padding:0; border:0; }
legend { padding:0; margin-bottom:12px; color:#24334a; font-size:16px; font-weight:650; }
.optional-mark { display:inline-block; color:#64748b; background:#f1f5f9; padding:2px 6px; font-size:12px; font-weight:400; border-radius:4px; vertical-align:middle; margin-left:5px; }
.tag-surface { border:1px solid #e0e9f8; border-radius:10px; background:linear-gradient(#f3f8ff,white 70%); padding:11px; }
.selected-area { margin:0 0 12px; padding:0 0 10px; border-bottom:1px solid #e4ecf8; }
.tag-section-label { color:#475569; font-weight:600; font-size:12px; margin:0 0 8px; }.tag-section-label>span { font-weight:400; color:#64748b; }
.selected-tags,.tag-options { display:flex; flex-wrap:wrap; gap:6px; min-width:0; }
.selected-tags { max-height:156px; overflow:auto; }
.selected-tags button { display:inline-flex; align-items:center; gap:8px; border-radius:12px; border-color:#8eb6ff; background:linear-gradient(white,#e8f3ff); color:#142345; box-shadow:0 2px 4px #2d73e515; text-align:left; }
.selected-tags button>span:first-child { min-width:0; overflow-wrap:anywhere; }
.chip-remove { font-size:16px; line-height:1; color:#527ab3; flex-shrink:0; }
.selection-empty { font-size:12px; color:#64748b; line-height:1.7; }
.tag-search-label { display:flex; align-items:center; position:relative; margin:0; font-size:12px; color:#475569; font-weight:500; }
input { width:100%; min-height:40px; box-sizing:border-box; padding:9px 10px 9px 36px; margin:0; border:1px solid #cbd5e1; border-radius:8px; font:inherit; font-size:14px; color:#24334a; background:white; }
input::placeholder { color:#8693a6; }
input:focus-visible,button:focus-visible { outline:3px solid #93b9fa; outline-offset:2px; }
.tag-search-label>.ui-icon { position:absolute; left:11px; color:#536481; width:17px; height:17px; pointer-events:none; }
.candidate-label { margin-top:12px; }
.tag-options { max-height:150px; overflow:auto; padding:2px; }
button { padding:5px 11px; border:1px solid #dae2ec; border-radius:11px; background:white; color:#182440; font:inherit; font-size:13px; line-height:1.5; overflow-wrap:anywhere; max-width:100%; transition:background .15s,border-color .15s; }
button:not(:disabled):hover { border-color:#93b4ed; background:#edf4ff; color:#1d4ed8; }
button:disabled { opacity:.55; }.tag-options button.chosen { opacity:1; background:#f1f5f9; color:#64748b; border-color:#e2e8f0; }
.create-tag { display:flex; flex-direction:column; align-items:flex-start; width:100%; text-align:left; gap:4px; margin-top:12px; padding:12px; border:1px dashed #95b8f3; color:#2563eb; background:#f4f8ff; font-weight:600; }
.new-tag-name { color:#334155; font-weight:500; }
.tag-hint,.empty-tags,.tag-feedback { font-size:12px; color:#64748b; line-height:1.7; margin:9px 0 0; }
.tag-success { color:#23714d; font-size:12px; line-height:1.7; margin:9px 0 0; }
.tag-error,.tag-limit { font-size:12px; line-height:1.7; color:#b91c1c; margin:10px 0; }
.sr-only { position:absolute; width:1px; height:1px; padding:0; margin:-1px; overflow:hidden; clip:rect(0,0,0,0); white-space:nowrap; border:0; }
</style>
