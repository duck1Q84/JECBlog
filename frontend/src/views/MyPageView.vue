<script setup>
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { getMyArticles } from '../api/user'
import { errorMessage } from '../api/client'
const auth = useAuthStore()
const loading = ref(true), error = ref(''), avatarFailed = ref(false)
const result = ref({ content: [], page: 0, totalPages: 0 })
const formatDate = value => value ? new Date(value + 'Z').toLocaleString() : ''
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
  <main><h1>MyPage</h1>
    <p v-if="loading" role="status">加载中…</p>
    <div v-else-if="error" role="alert">{{ error }} <button @click="load(result.page)">重试</button></div>
    <template v-else-if="auth.user">
      <section class="panel">
        <img v-if="auth.user.avatarUrl && !avatarFailed" class="avatar" :src="auth.user.avatarUrl" alt="头像" referrerpolicy="no-referrer" @error="avatarFailed = true">
        <div v-else class="avatar placeholder" aria-label="暂无头像">暂无头像</div>
        <h2>{{ auth.user.displayName }}</h2><p>{{ auth.user.email }}</p>
        <p class="multiline">{{ auth.user.bio || '暂无个人简介' }}</p>
        <p>角色：{{ auth.user.role }}</p>
        <RouterLink to="/profile/edit">编辑资料</RouterLink>
      </section>
      <section><h2>我的文章（公开与草稿）</h2>
        <p v-if="!result.content.length">暂无文章。</p>
        <article v-for="article in result.content" :key="article.id" class="panel">
          <h3>{{ article.title }}</h3><p>{{ article.status === 'DRAFT' ? '草稿' : '已发布' }}</p>
          <p>创建：{{ formatDate(article.createdAt) }} · 更新：{{ formatDate(article.updatedAt) }}</p>
          <RouterLink :to="{ name: 'article-view', params: { id: article.id } }">查看</RouterLink>
          <RouterLink :to="{ name: 'article-edit', params: { id: article.id } }">编辑</RouterLink>
        </article>
        <div class="actions">
          <button :disabled="result.page === 0" @click="load(result.page - 1)">上一页</button>
          <span>第 {{ result.page + 1 }} 页 / 共 {{ result.totalPages }} 页</span>
          <button :disabled="result.page + 1 >= result.totalPages" @click="load(result.page + 1)">下一页</button>
        </div>
      </section>
    </template>
  </main>
</template>
