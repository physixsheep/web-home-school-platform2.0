export interface BackupRecord {
  id: number
  backupName: string
  fileName: string
  backupType: 'FULL' | 'INCREMENTAL'
  triggerType: 'MANUAL' | 'AUTO' | 'PRE_RESTORE'
  status: 'RUNNING' | 'SUCCESS' | 'FAILED'
  baseBackupId?: number
  tableCount: number
  includedTableCount: number
  totalRows: number
  fileSize: number
  checksumSha256?: string
  note?: string
  errorMessage?: string
  createdBy?: number
  createdAt: string
  completedAt?: string
}

export interface BackupSchedule {
  enabled: boolean
  dailyIncrementalCron: string
  weeklyFullCron: string
  storageRoot: string
  enabledBusinessTables: number
}

export interface BackupRestoreResult {
  restoredBackupId: number
  safetyBackupId: number
  appliedBackupIds: number[]
  restoredTableCount: number
  restoredRowCount: number
  message: string
}
