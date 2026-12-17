export type RoleCode = 'ADMIN' | 'TEACHER' | 'STUDENT' | 'PARENT'

export interface ApiResponse<T> {
  code: number
  message: string
  data: T
  timestamp: number
}

export interface MenuItem {
  code: string
  label: string
  path: string
  parentId?: number
  sortOrder: number
}

export interface CurrentUser {
  id: number
  username: string
  realName: string
  roles: RoleCode[]
  permissions: string[]
  menus: MenuItem[]
  mustChangePassword: boolean
}

export interface LoginPayload {
  username: string
  password: string
}

export interface RegisterPayload {
  username: string
  password: string
  confirmPassword: string
  realName: string
  phone?: string
  email?: string
  roleCode: 'STUDENT' | 'PARENT'
  identifier?: string
  gender?: string
  birthDate?: string
  enrollmentDate?: string
}

export interface ChangePasswordPayload {
  currentPassword: string
  newPassword: string
  confirmPassword: string
}

export interface LoginResult {
  token: string
  refreshToken: string
  tokenType: 'Bearer'
  expiresIn: number
  refreshExpiresIn: number
  user: CurrentUser
}

