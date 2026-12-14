import type { RoleCode } from './auth'

export interface MyProfile {
  userId: number
  username: string
  realName: string
  roleCode: RoleCode
  phone?: string
  email?: string
  gender?: string
  title?: string
  specialty?: string
  officePhone?: string
  birthDate?: string
  enrollmentDate?: string
  occupation?: string
  emergencyContact?: string
}

export interface ProfileUpdatePayload {
  realName: string
  phone?: string
  email?: string
  gender?: string
}
