import type { TeachingOption } from './assignment'

export interface ExamRow {
  id: number
  name: string
  examType: string
  gradeId: number
  gradeName: string
  classId?: number
  className?: string
  academicYear: string
  term: string
  examDate: string
  status: 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'
  createdAt: string
}

export interface ExamPayload {
  name: string
  examType: string
  gradeId: number
  classId?: number
  academicYear: string
  term: string
  examDate: string
  status: 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'
}

export interface SubjectRow {
  id: number
  subjectCode: string
  subjectName: string
  defaultFullScore: number
  sortOrder: number
  status: 'ENABLED' | 'DISABLED'
  createdAt: string
}

export interface SubjectPayload {
  subjectCode: string
  subjectName: string
  defaultFullScore: number
  sortOrder: number
  status: 'ENABLED' | 'DISABLED'
}

export interface ScoreEntryRow {
  studentId: number
  studentName: string
  studentNo: string
  score?: number
  isAbsent: number
  remark?: string
  classRank?: number
}

export interface ExamOption {
  id: number
  name: string
  examDate: string
  gradeId: number
  classId?: number
  gradeName: string
  className?: string
}

export interface ScoreWorkspaceOptions {
  exams: ExamOption[]
  teachings: TeachingOption[]
}

export interface ScoreItem {
  examId: number
  examName: string
  examType: string
  examDate: string
  academicYear: string
  term: string
  classId: number
  className: string
  subjectId: number
  subjectName: string
  score?: number
  fullScore: number
  isAbsent: number
  remark?: string
  classRank?: number
  classSize?: number
}

export interface ScoreTrend {
  examId: number
  examName: string
  examDate: string
  academicYear: string
  term: string
  totalScore: number
  averageScore: number
  subjectCount: number
  totalRank?: number
  classSize?: number
}

export interface ScoreReport {
  studentId: number
  studentName: string
  studentNo: string
  items: ScoreItem[]
  trends: ScoreTrend[]
}

export interface ScoreStats {
  classStudentCount: number
  enteredCount: number
  absentCount: number
  passCount: number
  excellentCount: number
  averageScore?: number
  highestScore?: number
  lowestScore?: number
  passRate: number
  excellentRate: number
  releaseStatus: 'UNPUBLISHED' | 'PUBLISHED' | 'WITHDRAWN'
  publishedAt?: string
  distribution: {
    range: string
    count: number
    percentage: number
  }[]
}

export interface ScoreChangeHistory {
  id: number
  scoreId: number
  studentId: number
  studentName: string
  studentNo: string
  revisionNo: number
  oldScore?: number
  newScore?: number
  oldIsAbsent?: number
  newIsAbsent: number
  oldRemark?: string
  newRemark?: string
  changedBy: string
  changeReason?: string
  changedAt: string
}

export interface ScoreImportResult {
  imported: boolean
  totalRows: number
  successCount: number
  failureCount: number
  errors: {
    rowNumber: number
    message: string
  }[]
  message: string
}

