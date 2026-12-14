import { request } from './http'
import type { MyProfile, ProfileUpdatePayload } from '../types/profile'

export const profileApi = {
  me() {
    return request<MyProfile>({
      method: 'get',
      url: '/profile/me',
    })
  },

  update(payload: ProfileUpdatePayload) {
    return request<MyProfile>({
      method: 'put',
      url: '/profile/me',
      data: payload,
    })
  },
}
