import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { login as loginRequest } from '../api/auth'
import { getMyProfile } from '../api/user'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(sessionStorage.getItem('jecblog.accessToken') || '')
  const user = ref(null)
  const isAuthenticated = computed(() => Boolean(token.value))
  function clear() {
    token.value = ''
    user.value = null
    sessionStorage.removeItem('jecblog.accessToken')
  }
  async function login(data) {
    const result = await loginRequest(data)
    token.value = result.accessToken
    sessionStorage.setItem('jecblog.accessToken', token.value)
    user.value = result.user
  }
  async function loadProfile() {
    user.value = await getMyProfile()
    return user.value
  }
  function setProfile(profile) { user.value = profile }
  return { token, user, isAuthenticated, clear, login, loadProfile, setProfile }
})
