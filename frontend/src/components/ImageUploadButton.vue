<script setup>
import { ref } from 'vue'
import UiIcon from './UiIcon.vue'
import { uploadImage } from '../api/image'
import { errorMessage } from '../api/client'
import { IMAGE_ACCEPT, imageFileError } from '../imageUpload'
defineProps({ disabled: Boolean })
const emit = defineEmits(['uploaded', 'busy'])
const input = ref(null), uploading = ref(false), error = ref('')
async function choose(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return
  error.value = imageFileError(file)
  if (error.value) return
  uploading.value = true
  emit('busy', true)
  try { emit('uploaded', (await uploadImage(file)).url) }
  catch (e) { error.value = errorMessage(e) }
  finally { uploading.value = false; emit('busy', false) }
}
</script>
<template>
  <div class="image-upload">
    <input ref="input" class="file-input" type="file" :accept="IMAGE_ACCEPT" data-testid="image-file" tabindex="-1" aria-hidden="true" @change="choose">
    <button class="upload-button" type="button" data-testid="image-upload" :disabled="disabled || uploading" @click="input.click()"><UiIcon name="image"/>{{ uploading ? 'アップロード中…' : '画像をアップロード' }}</button>
    <span class="upload-hint">JPEG・PNG・GIF・WebP、2MBまで</span>
    <p v-if="error" class="upload-error" role="alert">{{ error }}</p>
  </div>
</template>
<style scoped>
.image-upload { display:flex; flex-wrap:wrap; align-items:center; gap:6px 12px; margin:12px 0; }
.file-input { position:absolute; width:1px; height:1px; opacity:0; pointer-events:none; }
.upload-button { display:inline-flex; align-items:center; gap:6px; min-height:40px; padding:8px 14px; border:1px solid #4c8aff; border-radius:10px; background:white; color:#1d4ed8; font-weight:700; font-size:14px; cursor:pointer; }
.upload-button:not(:disabled):hover { background:#eff6ff; }
.upload-button:disabled { opacity:.6; cursor:default; }
.upload-hint { color:#64748b; font-size:12px; }
.upload-error { flex-basis:100%; margin:0; color:#b42318; font-size:13px; }
</style>
