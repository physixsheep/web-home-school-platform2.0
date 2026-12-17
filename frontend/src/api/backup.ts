import { downloadAuthenticated, request } from './http'
import type {
  BackupRecord,
  BackupRestoreResult,
  BackupSchedule,
} from '../types/backup'
import type { PageResult } from '../types/organization'

export const backupApi = {
  records(page = 1, size = 20) {
    return request<PageResult<BackupRecord>>({
      method: 'get',
      url: '/admin/backups',
      params: { page, size },
    })
  },

  schedule() {
    return request<BackupSchedule>({
      method: 'get',
      url: '/admin/backups/schedule',
    })
  },

  create(backupType: 'FULL' | 'INCREMENTAL', note?: string) {
    return request<BackupRecord>({
      method: 'post',
      url: '/admin/backups/create',
      data: { backupType, note },
    })
  },

  download(backup: BackupRecord) {
    return downloadAuthenticated(
      `/admin/backups/${backup.id}/download`,
      backup.fileName,
    )
  },

  restore(backupId: number, note?: string) {
    return request<BackupRestoreResult>({
      method: 'post',
      url: `/admin/backups/${backupId}/restore`,
      data: { confirmationText: 'RESTORE', note },
    })
  },
}
