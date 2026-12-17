export interface PageResult<T> {
  records: T[]
  total: number
  page: number
  size: number
}

export interface RoleOption {
  id: number
  roleCode: string
  roleName: string
  description: string
  baseRoleCode: string
  status: 'ENABLED' | 'DISABLED'
  builtIn: boolean
}

export interface RolePayload {
  roleCode: string
  roleName: string
  description?: string
  baseRoleCode: 'ADMIN' | 'TEACHER' | 'STUDENT' | 'PARENT'
  status: 'ENABLED' | 'DISABLED'
}

export interface PermissionOption {
  id: number
  parentId?: number
  permissionCode: string
  permissionName: string
  permissionType: 'MENU' | 'ACTION'
  routePath?: string
  sortOrder: number
  status: 'ENABLED' | 'DISABLED'
}

export interface UserRow {
  id: number
  username: string
  realName: string
  phone?: string
  email?: string
  status: 'ENABLED' | 'DISABLED'
  lastLoginAt?: string
  roleCode: string
  roleName: string
  identifier?: string
  gender?: string
  extraInfo?: string
}

export interface UserQuery {
  page: number
  size: number
  keyword?: string
  roleCode?: string
  status?: string
  gradeId?: number
  classId?: number
}

export interface CreateUserPayload {
  username: string
  password: string
  realName: string
  phone?: string
  email?: string
  roleCode: string
  identifier?: string
  gender?: string
  title?: string
  specialty?: string
  hireDate?: string
  birthDate?: string
  enrollmentDate?: string
  occupation?: string
  emergencyContact?: string
}

export interface ImportError {
  rowNumber: number
  message: string
}

export interface UserImportResult {
  totalRows: number
  successCount: number
  failureCount: number
  errors: ImportError[]
}

export interface GradeRow {
  id: number
  gradeName: string
  gradeLevel: number
  sortOrder: number
  status: 'ENABLED' | 'DISABLED'
  createdAt: string
}

export interface GradePayload {
  gradeName: string
  gradeLevel: number
  sortOrder: number
  status: 'ENABLED' | 'DISABLED'
}

export interface ClassRow {
  id: number
  gradeId: number
  gradeName: string
  className: string
  academicYear: string
  graduationYear?: number
  status: 'ENABLED' | 'DISABLED'
  studentCount: number
  teacherCount: number
  createdAt: string
}

export interface ClassPayload {
  gradeId: number
  className: string
  academicYear: string
  graduationYear?: number
  status: 'ENABLED' | 'DISABLED'
}

export interface EntityOption {
  id: number
  label: string
  secondary?: string
}

export interface ParentBindingRow {
  id: number
  parentId: number
  parentName: string
  parentAccount: string
  studentId: number
  studentName: string
  studentNo: string
  relationship: 'FATHER' | 'MOTHER' | 'GUARDIAN'
  isPrimary: number
  status: 'PENDING' | 'ACTIVE' | 'REVOKED'
  verifiedAt?: string
  createdAt: string
}

export interface TeacherAssignmentRow {
  id: number
  teacherId: number
  teacherName: string
  employeeNo: string
  classId: number
  className: string
  gradeName: string
  subjectId?: number
  subjectName?: string
  relationType: 'HOMEROOM' | 'SUBJECT'
  startDate: string
  endDate?: string
  status: 'ACTIVE' | 'ENDED'
  createdAt: string
}

export interface StudentClassRow {
  id: number
  studentId: number
  studentName: string
  studentNo: string
  classId: number
  className: string
  gradeName: string
  academicYear: string
  startDate: string
  endDate?: string
  status: 'CURRENT' | 'ENDED'
  createdAt: string
}

