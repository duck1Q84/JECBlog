<script setup>
import { ref, watch } from 'vue'
import { useRoute, useRouter, RouterLink } from 'vue-router'
import { getArticle, updateArticle } from '../api/article'
import { errorMessage } from '../api/client'
import { useAuthStore } from '../stores/auth'
const route = useRoute(), router = useRouter(), auth = useAuthStore()
const article = ref(null), loading = ref(true), saving = ref(false), error = ref('')
async function load() {
  loading.value = true; error.value = ''; article.value = null
  try {
    if (route.meta.edit) await auth.loadProfile()
    article.value = await getArticle(route.params.id)
    if (route.meta.edit && article.value.author.id !== auth.user.id) {
      article.value = null
      error.value = '只能编辑自己的文章。'
    }
  } catch (e) { error.value = errorMessage(e) }
  finally { loading.value = false }
}
async function save() {
  saving.value = true; error.value = ''
  try {
    const value = article.value
    await updateArticle(value.id, {
      title: value.title, content: value.content, status: value.status,
      categoryId: value.category?.id ?? null, tagIds: value.tags.map(tag => tag.id),
    })
    await router.push('/mypage')
  } catch (e) { error.value = errorMessage(e) }
  finally { saving.value = false }
}
watch(() => route.fullPath, load, { immediate: true })
</script>
<template>
  <main>
    <RouterLink to="/">記事一覧に戻る</RouterLink>
    <p v-if="loading" role="status">加载中…</p>
    <p v-if="error" role="alert">{{ error }}</p>
    <template v-if="article && !loading">
      <form v-if="route.meta.edit" @submit.prevent="save">
        <h1>编辑文章</h1>
        <fieldset :disabled="saving">
          <label>标题<input v-model="article.title" required maxlength="200"></label>
          <label>Markdown 正文<textarea v-model="article.content" required maxlength="100000" rows="18"></textarea></label>
          <label>状态<select v-model="article.status"><option value="DRAFT">草稿</option><option value="PUBLISHED">已发布</option></select></label>
          <button>{{ saving ? '保存中…' : '保存' }}</button>
          <RouterLink v-if="!saving" to="/mypage">取消</RouterLink>
        </fieldset>
      </form>
      <article v-else><h1>{{ article.title }}</h1><p>{{ article.status }}</p><pre class="multiline">{{ article.content }}</pre></article>
    </template>
  </main>
</template>
