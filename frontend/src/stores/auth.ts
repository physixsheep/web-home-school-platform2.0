import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

import { authApi } from '../api/auth'
import { REFRESH_TOKEN_KEY, TOKEN_KEY } from '../api/http'
import type {
  CurrentUser,
  LoginPayload,
  LoginResult,
  RoleCode,
} from '../types/auth'

const roleHomes: Record<RoleCode, string> = {
  ADMIN: '/admin/home',
  TEACHER: '/teacher/home',
  STUDENT: '/student/home',
  PARENT: '/parent/home',
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem(TOKEN_KEY) ?? '')
  const refreshToken = ref(localStorage.getItem(REFRESH_TOKEN_KEY) ?? '')
  const user = ref<CurrentUser | null>(null)
  const loading = ref(false)

  const isAuthenticated = computed(() => Boolean(token.value))
  const primaryRole = computed<RoleCode | null>(() => user.value?.roles[0] ?? null)
  const roleHome = computed(() => {
    if (!primaryRole.value) {
      return '/login'
    }
    if (user.value?.mustChangePassword) {
      return '/settings'
    }
    const menuPaths = (user.value?.menus ?? []).map((item) => item.path)
    const preferred = roleHomes[primaryRole.value]
    if (menuPaths.includes(preferred)) {
      return preferred
    }
    return menuPaths[0] ?? '/settings'
  })

  function setSession(result: LoginResult) {
    token.value = result.token
    refreshToken.value = result.refreshToken
    user.value = result.user
    localStorage.setItem(TOKEN_KEY, result.token)
    localStorage.setItem(REFRESH_TOKEN_KEY, result.refreshToken)
  }

  function clearSession() {
    token.value = ''
    refreshToken.value = ''
    user.value = null
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(REFRESH_TOKEN_KEY)
  }

  async function login(payload: LoginPayload) {
    loading.value = true
    try {
      const result = await authApi.login(payload)
      setSession(result)
      return result
    } finally {
      loading.value = false
    }
  }

  async function loadCurrentUser() {
    if (!token.value) {
      return null
    }
    user.value = await authApi.me()
    return user.value
  }

  async function logout() {
    loading.value = true
    try {
      if (token.value) {
        await authApi.logout()
      }
    } finally {
      clearSession()
      loading.value = false
    }
  }

  function hasPermission(permission: string) {
    return user.value?.permissions.includes(permission) ?? false
  }

  function hasMenu(path: string) {
    return user.value?.menus.some((item) => item.path === path) ?? false
  }

  if (typeof window !== 'undefined') {
    window.addEventListener('auth:session-refreshed', (event) => {
      const result = (event as CustomEvent<LoginResult>).detail
      if (result?.token && result.refreshToken) {
        setSession(result)
      }
    })
  }

  return {
    token,
    refreshToken,
    user,
    loading,
    isAuthenticated,
    primaryRole,
    roleHome,
    login,
    loadCurrentUser,
    logout,
    clearSession,
    hasPermission,
    hasMenu,
  }
})

