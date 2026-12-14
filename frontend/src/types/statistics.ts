export interface StatisticsChartItem {
  name: string
  value: number
}

export interface GradeStatistics {
  gradeId: number
  gradeName: string
  classCount: number
  studentCount: number
  teacherCount: number
  parentCount: number
  averageClassSize: number
}

export interface ClassStatistics {
  classId: number
  gradeName: string
  className: string
  studentCount: number
  teacherCount: number
  parentCount: number
}

export interface StatisticsOverview {
  gradeCount: number
  classCount: number
  studentCount: number
  teacherCount: number
  parentCount: number
  averageClassSize: number
  studentTeacherRatio: number
  grades: GradeStatistics[]
  classes: ClassStatistics[]
  genderDistribution: StatisticsChartItem[]
}
