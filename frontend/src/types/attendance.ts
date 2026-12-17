export type AttendanceStatus =
  | 'NORMAL'
  | 'LATE'
  | 'EARLY_LEAVE'
  | 'ABSENT'
  | 'LEAVE'
  | 'UNRECORDED'

export interface AttendanceClassOption {
  id: number
  label: string
  gradeId: number
  gradeName: string
  classId: number
  className: string
}

export interface AttendanceEntryRow {
  studentId: number
  studentName: string
  studentNo: string
  status: AttendanceStatus
  remark?: string
  recorded: boolean
}

export interface AttendanceDay {
  date: string
  status: Exclude<AttendanceStatus, 'UNRECORDED'>
  remark?: string
}

export interface AttendanceMonthly {
  studentId: number
  studentName: string
  studentNo: string
  month: string
  days: AttendanceDay[]
  normalCount: number
  lateCount: number
  earlyLeaveCount: number
  absentCount: number
  leaveCount: number
  recordedCount: number
  attendanceRate: number
}

export interface AttendanceClassSummary {
  studentId: number
  studentName: string
  studentNo: string
  normalCount: number
  lateCount: number
  earlyLeaveCount: number
  absentCount: number
  leaveCount: number
  recordedCount: number
  attendanceRate: number
}
