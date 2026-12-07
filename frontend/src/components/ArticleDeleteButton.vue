<script setup>
import { nextTick, ref } from 'vue'
import { deleteArticle } from '../api/article'
import { errorMessage } from '../api/client'
const props = defineProps({ articleId: { type: [Number, String], required: true }, title: { type: String, required: true } })
const emit = defineEmits(['deleted'])
const dialog = ref(null), busy = ref(false), error = ref('')
async function ask() { error.value = ''; await nextTick(); dialog.value.showModal() }
function cancel() { if (!busy.value) dialog.value.close() }
async function confirm() {
  if (busy.value) return
  busy.value = true; error.value = ''
  try {
    await deleteArticle(props.articleId)
    dialog.value.close()
    emit('deleted')
  } catch (e) { error.value = errorMessage(e) }
  finally { busy.value = false }
}
</script>
<template>
  <button class="article-delete-button" type="button" data-testid="article-delete" @click="ask">記事を削除</button>
  <dialog ref="dialog" class="article-delete-dialog" aria-labelledby="article-delete-title" @cancel="busy ? $event.preventDefault() : null">
    <h2 id="article-delete-title">記事を削除しますか？</h2>
    <p class="delete-target">{{ title }}</p>
    <p>この記事に付いたコメント・返信といいねもすべて削除されます。<strong>削除すると元に戻せません。</strong></p>
    <p v-if="error" role="alert">{{ error }}</p>
    <div class="delete-actions">
      <button type="button" autofocus :disabled="busy" @click="cancel">キャンセル</button>
      <button type="button" class="danger" data-testid="article-delete-confirm" :disabled="busy" @click="confirm">{{ busy ? '削除中…' : '削除する' }}</button>
    </div>
  </dialog>
</template>
<style scoped>
.article-delete-button { display:inline-flex; align-items:center; justify-content:center; min-height:42px; padding:9px 16px; border:1px solid #f1b8c4; border-radius:10px; background:white; color:#b42340; font-size:14px; font-weight:600; cursor:pointer; }
.article-delete-button:hover { background:#fff1f4; }
.article-delete-dialog { width:min(480px, calc(100% - 32px)); box-sizing:border-box; border:1px solid #d8e2f0; border-radius:18px; padding:26px; color:#15233b; }
.article-delete-dialog::backdrop { background:#15233b80; }
.article-delete-dialog h2 { margin:0 0 12px; font-size:20px; }
.article-delete-dialog p { line-height:1.8; overflow-wrap:anywhere; }
.delete-target { font-weight:700; background:#f5f8fc; border-radius:10px; padding:10px 12px; }
.delete-actions { display:flex; justify-content:flex-end; flex-wrap:wrap; gap:10px; margin-top:20px; }
.delete-actions button { min-height:42px; padding:8px 16px; border:1px solid #d8e2f0; border-radius:10px; background:white; color:#15233b; font-weight:600; cursor:pointer; }
.delete-actions button:disabled { opacity:.6; cursor:default; }
.delete-actions .danger { background:#b42340; border-color:#b42340; color:white; }
.delete-actions .danger:hover:not(:disabled) { background:#93162f; }
[role=alert] { color:#b42340; }
</style>
