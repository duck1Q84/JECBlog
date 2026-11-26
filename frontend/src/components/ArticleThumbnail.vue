<script setup>
import { computed, ref, watch } from 'vue'
import { isSafeImageUrl } from '../imageUrl'
const props = defineProps({ url: { type: String, default: '' } })
const failed = ref(false)
const safe = computed(() => props.url && isSafeImageUrl(props.url))
watch(() => props.url, () => { failed.value = false })
</script>
<template>
  <div class="article-thumbnail">
    <img v-if="safe && !failed" :src="url" alt="サムネイル画像" referrerpolicy="no-referrer" @error="failed = true">
    <span v-else class="image-placeholder">{{ failed ? '画像を読み込めませんでした' : '画像なし' }}</span>
  </div>
</template>
<style scoped>
.article-thumbnail { width:100%; aspect-ratio:16/9; display:grid; place-items:center; background:#f0f2f5; border-radius:12px; overflow:hidden; min-width:0; }
img { width:100%; height:100%; object-fit:cover; }.image-placeholder { padding:12px; text-align:center; color:#536277; font-size:13px; }
</style>
