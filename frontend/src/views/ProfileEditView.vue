<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter, RouterLink } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { updateMyProfile } from '../api/user'
import { errorMessage } from '../api/client'
import { isSafeImageUrl } from '../imageUrl'
import ImageUploadButton from '../components/ImageUploadButton.vue'
const auth = useAuthStore(), router = useRouter()
const form = reactive({ displayName: '', bio: '', avatarUrl: '' })
const avatarFailed = ref(false)
const previewUrl = computed(() => isSafeImageUrl(form.avatarUrl.trim()) ? form.avatarUrl.trim() : '')
const avatarInvalid = computed(() => !isSafeImageUrl(form.avatarUrl.trim()))
watch(() => form.avatarUrl, () => { avatarFailed.value = false })
const loading = ref(true), saving = ref(false), uploading = ref(false), error = ref(''), ready = ref(false)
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
  if (uploading.value || avatarInvalid.value) return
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
  <main class="ui-page profile-edit-page"><h1>プロフィール編集</h1>
    <p v-if="loading" role="status">読み込み中…</p>
    <p v-if="error" role="alert">{{ error }} <button v-if="!ready" @click="load">再試行</button></p>
    <form v-if="ready && !loading" @submit.prevent="save">
      <fieldset :disabled="saving">
        <label>表示名<input v-model="form.displayName" required maxlength="100"></label>
        <label>自己紹介<textarea v-model="form.bio" maxlength="1000" rows="6"></textarea></label>
        <label>プロフィール画像<input v-model="form.avatarUrl" data-testid="avatar-url" type="text" inputmode="url" maxlength="500" placeholder="https://example.com/avatar.png"></label>
        <ImageUploadButton :disabled="saving" @uploaded="form.avatarUrl = $event" @busy="uploading = $event"/>
        <div class="profile-preview" aria-label="プロフィール画像のプレビュー"><img v-if="previewUrl && !avatarFailed" class="avatar" :src="previewUrl" alt="プロフィール画像" referrerpolicy="no-referrer" @error="avatarFailed = true"><div v-else class="avatar placeholder">画像なし</div><span>{{ avatarFailed ? '画像を読み込めませんでした' : 'プレビュー' }}</span></div>
        <p>画像をアップロードするか、HTTP/HTTPSの画像URLを入力してください。空欄の場合は画像なしで表示します。</p>
        <p v-if="avatarInvalid" class="field-error" role="alert">有効な画像URLを入力してください。</p>
        <button :disabled="uploading || avatarInvalid">{{ saving ? '保存中…' : '保存' }}</button>
        <RouterLink v-if="!saving" to="/mypage">キャンセル</RouterLink>
      </fieldset>
    </form>
  </main>
</template>
