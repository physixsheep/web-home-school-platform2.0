import { REFRESH_TOKEN_KEY, request } from './http'
import type {
  ChangePasswordPayload,
  CurrentUser,
  LoginPayload,
  LoginResult,
  RegisterPayload,
} from '../types/auth'

export const authApi = {
  login(payload: LoginPayload) {
    return request<LoginResult>({
      method: 'post',
      url: '/auth/login',
      data: payload,
    })
  },

  register(payload: RegisterPayload) {
    return request<{ id: number }>({
      method: 'post',
      url: '/auth/register',
      data: payload,
    })
  },

  logout() {
    return request<void>({
      method: 'post',
      url: '/auth/logout',
      data: {
        refreshToken: localStorage.getItem(REFRESH_TOKEN_KEY) ?? undefined,
      },
    })
  },

  refresh(refreshToken: string) {
    return request<LoginResult>({
      method: 'post',
      url: '/auth/refresh',
      data: { refreshToken },
    })
  },

  me() {
    return request<CurrentUser>({
      method: 'get',
      url: '/auth/me',
    })
  },

  changePassword(payload: ChangePasswordPayload) {
    return request<void>({
      method: 'put',
      url: '/auth/password',
      data: payload,
    })
  },
}

