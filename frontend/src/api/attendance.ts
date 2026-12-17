import { request } from './http'
import type {
  AttendanceClassOption,
  AttendanceClassSummary,
  AttendanceEntryRow,
  AttendanceMonthly,
  AttendanceStatus,
} from '../types/attendance'

export const attendanceApi = {
  classes() {
    return request<AttendanceClassOption[]>({
      method: 'get',
      url: '/attendance/classes',
    })
  },

  entry(classId: number, attendanceDate: string) {
    return request<AttendanceEntryRow[]>({
      method: 'get',
      url: '/attendance/entry',
      params: { classId, attendanceDate },
    })
  },

  batchSave(data: {
    classId: number
    attendanceDate: string
    records: {
      studentId: number
      status: AttendanceStatus
      remark?: string
    }[]
  }) {
    return request<{ notifiedParents: number }>({
      method: 'put',
      url: '/attendance/batch',
      data,
    })
  },

  classSummary(
    classId: number,
    fromDate: string,
    toDate: string,
  ) {
    return request<AttendanceClassSummary[]>({
      method: 'get',
      url: '/attendance/class-summary',
      params: { classId, fromDate, toDate },
    })
  },

  monthly(studentId?: number, month?: string) {
    return request<AttendanceMonthly>({
      method: 'get',
      url: '/attendance/monthly',
      params: { studentId, month },
    })
  },
}
