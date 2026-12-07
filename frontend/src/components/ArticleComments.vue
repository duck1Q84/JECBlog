<script setup>
import { jstDateTime } from '../dateFormat'
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { getComments, postComment, deleteComment } from '../api/comment'
import { errorMessage } from '../api/client'
import { commentThreads } from '../commentThreads'
const props = defineProps({ articleId: { type: [Number, String], required: true } })
const auth = useAuthStore(), route = useRoute()
const comments = ref([]), loading = ref(false), busy = ref(false), error = ref(''), notice = ref(''), content = ref(''), parent = ref(null), input = ref(null), loaded = ref(false)
const rows = computed(() => commentThreads(comments.value))
const login = computed(() => ({ name: 'login', query: { redirect: route.fullPath } }))
const owns = comment => auth.isAuthenticated && !comment.hidden && !comment.adminHidden && auth.user && String(auth.user.id) === String(comment.author?.id)
let generation = 0
onBeforeUnmount(() => generation++)
async function refresh(current = generation) {
  const data = await getComments(props.articleId)
  if (current === generation) {
    comments.value = data; loaded.value = true
    if (parent.value && !data.some(c => c.id === parent.value.id && !c.hidden && !c.adminHidden)) parent.value = null
  }
}
async function load() {
  const current = ++generation
  loading.value = true; error.value = ''; loaded.value = false
  try {
    await refresh(current)
    if (auth.isAuthenticated && !auth.user) await auth.loadProfile()
  } catch (e) { if (current === generation) error.value = errorMessage(e) }
  finally { if (current === generation) loading.value = false }
}
async function reply(comment) {
  if (busy.value || comment.hidden || comment.adminHidden) return
  parent.value = comment
  await nextTick(); input.value?.focus()
}
async function submit() {
  if (!auth.isAuthenticated || busy.value || loading.value) return
  const text = content.value.trim()
  if (!text || text.length > 2000) { error.value = 'コメントは1〜2000文字で入力してください。'; return }
  const current = generation
  busy.value = true; error.value = ''; notice.value = ''
  try {
    await postComment(props.articleId, { content: text, parentCommentId: parent.value?.id ?? null })
    if (current !== generation) return
    content.value = ''; parent.value = null; notice.value = 'コメントを投稿しました。'
    await refresh(current)
  } catch (e) { if (current === generation) error.value = errorMessage(e) }
  finally { if (current === generation) busy.value = false }
}
async function remove(comment) {
  if (!owns(comment) || busy.value || !window.confirm('このコメントを削除しますか？返信は残ります。')) return
  const current = generation
  busy.value = true; error.value = ''; notice.value = ''
  try {
    await deleteComment(comment.id)
    if (current !== generation) return
    notice.value = 'コメントを削除しました。'
    await refresh(current)
  } catch (e) { if (current === generation) error.value = errorMessage(e) }
  finally { if (current === generation) busy.value = false }
}
watch(() => [props.articleId, auth.token], () => { comments.value = []; content.value = ''; parent.value = null; notice.value = ''; busy.value = false; load() }, { immediate: true })
</script>
<template>
  <section id="article-comments" class="article-comments" aria-labelledby="comments-heading">
    <h2 id="comments-heading">コメント・返信</h2>
    <p v-if="loading" role="status">コメントを読み込み中…</p>
    <p v-if="error" role="alert">{{ error }} <button :disabled="busy || loading" @click="load">再読み込み</button></p>
    <p v-if="notice" role="status">{{ notice }}</p>
    <p v-if="loaded && !loading && !rows.length" class="empty-comments">まだコメントはありません。</p>
    <ol class="comment-list">
      <li v-for="row in rows" :key="row.comment.id" :data-comment-id="row.comment.id" :class="{ 'is-hidden': row.comment.hidden || row.comment.adminHidden, 'is-reply': row.depth > 0 }" :style="{ marginLeft: Math.min(row.depth, 4) * 12 + 'px' }">
        <p class="comment-meta"><strong v-if="!row.comment.hidden && !row.comment.adminHidden">{{ row.comment.author?.displayName ?? '不明なユーザー' }}</strong> <time :datetime="row.comment.createdAt">{{ jstDateTime(row.comment.createdAt) }}</time></p>
        <small v-if="row.comment.parentCommentId != null">↳ コメント #{{ row.comment.parentCommentId }} への返信</small>
        <p class="comment-body">{{ row.comment.hidden ? 'このコメントは削除されました。' : row.comment.adminHidden ? 'このコメントは管理者により非表示にされています。' : row.comment.content }}</p>
        <div v-if="auth.isAuthenticated && !row.comment.hidden && !row.comment.adminHidden" class="comment-actions">
          <button :disabled="busy || loading" @click="reply(row.comment)">返信</button>
          <button v-if="owns(row.comment)" class="delete-comment" :disabled="busy || loading" @click="remove(row.comment)">削除</button>
        </div>
      </li>
    </ol>
    <form v-if="auth.isAuthenticated" @submit.prevent="submit">
      <fieldset :disabled="busy || loading">
        <p v-if="parent">コメント #{{ parent.id }} に返信 <button type="button" @click="parent = null">返信をキャンセル</button></p>
        <label for="comment-input">{{ parent ? '返信内容' : 'コメントを書く' }}</label>
        <textarea id="comment-input" ref="input" v-model="content" maxlength="2000" rows="4" required></textarea>
        <button type="submit">{{ busy ? '処理中…' : '投稿' }}</button>
      </fieldset>
    </form>
    <p v-else>コメント・返信するには <RouterLink :to="login">ログイン</RouterLink> してください。</p>
  </section>
</template>
<style scoped>
.article-comments { margin-top:24px; border-top:1px solid #dbe3ee; padding-top:16px; }.comment-list { list-style:none; padding:0; }
.comment-list li { padding:16px; margin-bottom:12px; border:1px solid #c3d0e1; border-radius:12px; background:#f8fafc; overflow-wrap:anywhere; }
.comment-meta { display:flex; flex-wrap:wrap; gap:12px; }.comment-meta time,small { color:#536277; font-size:13px; }.comment-body { white-space:pre-wrap; overflow-wrap:anywhere; }
.comment-actions { display:flex; gap:8px; }button { background:#edf4ff; border:1px solid #8baade; border-radius:6px; color:#263443; }textarea { border:1px solid #aab9ce; border-radius:8px; margin-bottom:12px; }
</style>