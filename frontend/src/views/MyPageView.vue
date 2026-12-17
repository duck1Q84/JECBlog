<script setup>
import { jstDateTime } from '../dateFormat'
import UiIcon from '../components/UiIcon.vue'
import { onMounted, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { getMyArticles } from '../api/user'
import { errorMessage } from '../api/client'
const auth = useAuthStore(), route = useRoute()
const loading = ref(true), error = ref(''), avatarFailed = ref(false)
const result = ref({ content: [], page: 0, totalPages: 0 })
const formatDate = jstDateTime
async function load(page = 0) {
  loading.value = true; error.value = ''
  try {
    await auth.loadProfile()
    result.value = await getMyArticles({ page, size: 10 })
    avatarFailed.value = false
  } catch (e) { error.value = errorMessage(e) }
  finally { loading.value = false }
}
onMounted(() => load())
</script>
<template>
  <main class="ui-page mypage"><h1>マイページ</h1>
    <p v-if="route.query.deleted === '1'" class="success" role="status">記事を削除しました。</p>
    <p v-if="loading" role="status">読み込み中…</p>
    <div v-else-if="error" role="alert">{{ error }} <button @click="load(result.page)">再試行</button></div>
    <div v-else-if="auth.user" class="mypage-layout">
      <section class="panel profile-card">
        <img v-if="auth.user.avatarUrl && !avatarFailed" class="avatar" :src="auth.user.avatarUrl" alt="プロフィール画像" referrerpolicy="no-referrer" @error="avatarFailed = true">
        <div v-else class="avatar placeholder" aria-label="画像なし">画像なし</div>
        <h2>{{ auth.user.displayName }}</h2><p>{{ auth.user.email }}</p>
        <p class="multiline">{{ auth.user.bio || '自己紹介はまだありません' }}</p>
        <p data-testid="mypage-role">権限：{{ { USER: '一般ユーザー', ADMIN: '管理者' }[auth.user.role] ?? '不明' }}</p>
        <RouterLink to="/profile/edit">プロフィールを編集する</RouterLink>
        <RouterLink v-if="auth.user.role === 'ADMIN'" class="admin-entry" to="/admin">管理者ダッシュボード</RouterLink>
      </section>
      <section><h2>自分の記事（公開・下書き）</h2>
        <p v-if="!result.content.length">記事はまだありません。</p>
        <article v-for="article in result.content" :key="article.id" class="panel">
          <h3>{{ article.title }}</h3><p class="status-badge" :class="{ draft: article.status === 'DRAFT' }">{{ article.status === 'DRAFT' ? '下書き' : '公開' }}</p>
          <p>作成日：{{ formatDate(article.createdAt) }} · 更新日：{{ formatDate(article.updatedAt) }}</p>
          <div class="article-link-actions">
            <RouterLink class="article-action-link" :to="{ name: 'article-view', params: { id: article.id } }"><UiIcon name="eye"/>記事を見る</RouterLink>
            <RouterLink class="article-action-link edit-action" :to="{ name: 'article-edit', params: { id: article.id } }"><UiIcon name="pencil"/>記事を編集する</RouterLink>
          </div>
        </article>
        <div class="actions">
          <button :disabled="result.page === 0" @click="load(result.page - 1)">前へ</button>
          <span>{{ result.totalPages ? result.page + 1 : 0 }} / {{ result.totalPages }} ページ</span>
          <button :disabled="result.page + 1 >= result.totalPages" @click="load(result.page + 1)">次へ</button>
        </div>
      </section>
    </div>
  </main>
</template>

<style scoped>
.profile-card .admin-entry { margin-left:0; margin-top:12px; }
</style>
