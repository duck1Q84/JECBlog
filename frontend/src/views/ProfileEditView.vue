<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter, RouterLink } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { updateMyProfile } from '../api/user'
import { errorMessage } from '../api/client'
const auth = useAuthStore(), router = useRouter()
const form = reactive({ displayName: '', bio: '', avatarUrl: '' })
const loading = ref(true), saving = ref(false), error = ref(''), ready = ref(false)
async function load() {
  loading.value = true; error.value = ''
  try {
    const user = await auth.loadProfile()
    form.displayName = user.displayName
    form.bio = user.bio || ''
    form.avatarUrl = user.avatarUrl || ''
    ready.value = true
  } catch (e) { error.value = errorMessage(e) }
  finally { loading.value = false }
}
async function save() {
  saving.value = true; error.value = ''
  try {
    auth.setProfile(await updateMyProfile({ ...form }))
    await router.push('/mypage')
  } catch (e) { error.value = errorMessage(e) }
  finally { saving.value = false }
}
onMounted(load)
</script>
<template>
  <main><h1>编辑资料</h1>
    <p v-if="loading" role="status">加载中…</p>
    <p v-if="error" role="alert">{{ error }} <button v-if="!ready" @click="load">重试</button></p>
    <form v-if="ready && !loading" @submit.prevent="save">
      <fieldset :disabled="saving">
        <label>显示名称<input v-model="form.displayName" required maxlength="100"></label>
        <label>个人简介<textarea v-model="form.bio" maxlength="1000" rows="6"></textarea></label>
        <label>头像 URL<input v-model="form.avatarUrl" type="url" maxlength="500" placeholder="https://example.com/avatar.png"></label>
        <p>可填写 HTTP/HTTPS 图片地址；留空则显示占位头像。</p>
        <button>{{ saving ? '保存中…' : '保存' }}</button>
        <RouterLink v-if="!saving" to="/mypage">取消</RouterLink>
      </fieldset>
    </form>
  </main>
</template>
