<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { getLikeCount, getMyLike, likeArticle, unlikeArticle } from '../api/like'
import { errorMessage } from '../api/client'
const props = defineProps({ articleId: { type: [Number, String], required: true } })
const auth = useAuthStore(), route = useRoute()
const count = ref(null), liked = ref(false), busy = ref(false), ready = ref(false), error = ref(''), prompt = ref(false)
const login = computed(() => ({ name: 'login', query: { redirect: route.fullPath } }))
let generation = 0
onBeforeUnmount(() => generation++)
async function load() {
  const current = ++generation
  busy.value = true; ready.value = false; error.value = ''; prompt.value = false
  try {
    const [total, mine] = await Promise.all([getLikeCount(props.articleId), auth.isAuthenticated ? getMyLike(props.articleId) : Promise.resolve({ liked: false })])
    if (current !== generation) return
    count.value = total.count; liked.value = mine.liked; ready.value = true
  } catch (e) { if (current === generation) error.value = errorMessage(e) }
  finally { if (current === generation) busy.value = false }
}
async function toggle() {
  if (!auth.isAuthenticated) { prompt.value = true; return }
  if (busy.value || !ready.value) return
  const current = generation, id = props.articleId
  busy.value = true; error.value = ''
  try {
    await (liked.value ? unlikeArticle(id) : likeArticle(id))
    const [total, mine] = await Promise.all([getLikeCount(id), getMyLike(id)])
    if (current === generation) { count.value = total.count; liked.value = mine.liked }
  } catch (e) {
    if (current === generation) { error.value = errorMessage(e); ready.value = false }
  } finally { if (current === generation) busy.value = false }
}
watch(() => [props.articleId, auth.token], load, { immediate: true })
</script>
<template>
  <section class="article-likes" aria-label="いいね">
    <button type="button" :aria-pressed="liked" :disabled="busy || (auth.isAuthenticated && !ready)" @click="toggle">{{ liked ? '♥ いいね済み（取り消す）' : '♡ いいね' }}</button>
    <span class="like-count">{{ count === null ? '—' : count }} 件</span>
    <span v-if="busy" role="status">読み込み中…</span>
    <p v-if="prompt">いいねするには <RouterLink :to="login">ログイン</RouterLink> してください。</p>
    <p v-if="error" role="alert">{{ error }} <button :disabled="busy" @click="load">再読み込み</button></p>
  </section>
</template>
<style scoped>
.article-likes { margin-top:24px; border-top:1px solid #dbe3ee; padding-top:20px; }.like-count { margin:0 12px; }
button { background:#edf4ff; border:1px solid #8baade; border-radius:6px; color:#263443; }button[aria-pressed=true] { background:#cfe0ff; }
</style>