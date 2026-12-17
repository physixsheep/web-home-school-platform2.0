<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { backupApi } from '../../api/backup'
import type { BackupRecord, BackupSchedule } from '../../types/backup'

const rows = ref<BackupRecord[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const loading = ref(false)
const creating = ref('')
const restoringId = ref<number>()
const note = ref('')
const schedule = ref<BackupSchedule | null>(null)

const typeMap = {
  FULL: { label: '全量备份', type: 'primary' as const },
  INCREMENTAL: { label: '增量备份', type: 'success' as const },
}
const triggerMap: Record<string, string> = {
  MANUAL: '管理员手动',
  AUTO_WEEKLY_FULL: '自动每周全量',
  AUTO_DAILY_INCREMENTAL: '自动每日增量',
  AUTO: '自动任务',
  PRE_RESTORE: '恢复前安全备份',
}
const statusMap = {
  RUNNING: { label: '执行中', type: 'warning' as const },
  SUCCESS: { label: '成功', type: 'success' as const },
  FAILED: { label: '失败', type: 'danger' as const },
}

async function loadData() {
  loading.value = true
  try {
    const [recordPage, scheduleInfo] = await Promise.all([
      backupApi.records(page.value, size.value),
      backupApi.schedule(),
    ])
    rows.value = recordPage.records
    total.value = recordPage.total
    schedule.value = scheduleInfo
  } finally {
    loading.value = false
  }
}

async function createBackup(type: 'FULL' | 'INCREMENTAL') {
  creating.value = type
  try {
    const record = await backupApi.create(type, note.value.trim() || undefined)
    ElMessage.success(
      `${type === 'FULL' ? '全量' : '增量'}备份完成：${record.includedTableCount} 张表，${record.totalRows} 行`,
    )
    note.value = ''
    page.value = 1
    await loadData()
  } finally {
    creating.value = ''
  }
}

async function downloadBackup(row: BackupRecord) {
  await backupApi.download(row)
  ElMessage.success('备份文件已开始下载')
}

async function restoreBackup(row: BackupRecord) {
  try {
    await ElMessageBox.prompt(
      `将使用备份 #${row.id} 覆盖当前业务数据。系统会先自动创建一份当前状态的安全备份。请输入 RESTORE 确认：`,
      '恢复数据库',
      {
        type: 'warning',
        confirmButtonText: '确认恢复',
        cancelButtonText: '取消',
        inputPlaceholder: 'RESTORE',
        inputPattern: /^RESTORE$/,
        inputErrorMessage: '请输入大写的 RESTORE',
      },
    )
  } catch {
    return
  }
  restoringId.value = row.id
  try {
    const result = await backupApi.restore(
      row.id,
      `从备份 #${row.id} 恢复`,
    )
    await ElMessageBox.alert(
      `${result.message}\n应用备份链：${result.appliedBackupIds.map((id) => `#${id}`).join(' → ')}\n恢复 ${result.restoredTableCount} 张表、${result.restoredRowCount} 行数据。`,
      '恢复完成',
      { type: 'success', confirmButtonText: '知道了' },
    )
    page.value = 1
    await loadData()
  } finally {
    restoringId.value = undefined
  }
}

function formatDate(value?: string) {
  return value
    ? new Date(value).toLocaleString('zh-CN', { hour12: false })
    : '—'
}

function formatSize(value: number) {
  if (value >= 1024 * 1024) {
    return `${(value / 1024 / 1024).toFixed(2)} MB`
  }
  return `${Math.max(1, Math.round(value / 1024))} KB`
}

function backupTypeInfo(value: string) {
  return typeMap[value as keyof typeof typeMap] ?? { label: value, type: 'info' as const }
}

function backupStatusInfo(value: string) {
  return statusMap[value as keyof typeof statusMap] ?? { label: value, type: 'info' as const }
}

onMounted(loadData)
</script>

<template>
  <section class="management-page">
    <header class="page-heading">
      <div>
        <h2>数据备份与恢复</h2>
        <p>
          手动或自动生成数据库逻辑快照，支持下载、增量备份链恢复和恢复前安全备份。
        </p>
      </div>
      <div class="heading-actions">
        <ElInput
          v-model="note"
          clearable
          maxlength="500"
          placeholder="可选备份说明"
          style="width: 230px"
        />
        <ElButton
          :loading="creating === 'FULL'"
          type="primary"
          @click="createBackup('FULL')"
        >
          立即全量备份
        </ElButton>
        <ElButton
          :loading="creating === 'INCREMENTAL'"
          type="success"
          @click="createBackup('INCREMENTAL')"
        >
          立即增量备份
        </ElButton>
      </div>
    </header>

    <div class="backup-schedule">
      <article>
        <span>自动备份</span>
        <strong>{{ schedule?.enabled ? '已启用' : '已停用' }}</strong>
        <p>每日增量，每周全量</p>
      </article>
      <article>
        <span>每日增量计划</span>
        <strong>{{ schedule?.dailyIncrementalCron || '—' }}</strong>
        <p>服务器时间，周日跳过</p>
      </article>
      <article>
        <span>每周全量计划</span>
        <strong>{{ schedule?.weeklyFullCron || '—' }}</strong>
        <p>自动生成完整基础备份</p>
      </article>
      <article>
        <span>业务表数量</span>
        <strong>{{ schedule?.enabledBusinessTables ?? 0 }}</strong>
        <p>不包含备份管理自身</p>
      </article>
    </div>

    <ElAlert
      :closable="false"
      show-icon
      title="增量备份按表内容哈希判断变化；恢复增量备份时会自动应用它的基础全量备份。恢复操作会覆盖业务数据，执行前系统会额外保存当前状态。"
      type="warning"
    />

    <div class="data-card">
      <div class="table-wrap">
        <ElTable v-loading="loading" :data="rows" empty-text="暂无备份记录" stripe>
          <ElTableColumn label="备份" min-width="230">
            <template #default="{ row }">
              <strong>#{{ row.id }} · {{ row.backupName }}</strong>
              <div class="muted-text">{{ row.fileName }}</div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="类型" width="110">
            <template #default="{ row }">
              <ElTag :type="backupTypeInfo(row.backupType).type" effect="light">
                {{ backupTypeInfo(row.backupType).label }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn label="触发方式" width="135">
            <template #default="{ row }">
              {{ triggerMap[row.triggerType] || row.triggerType }}
              <div v-if="row.baseBackupId" class="muted-text">
                基于 #{{ row.baseBackupId }}
              </div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="状态" width="95">
            <template #default="{ row }">
              <ElTag :type="backupStatusInfo(row.status).type" effect="light">
                {{ backupStatusInfo(row.status).label }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn label="数据量" width="135">
            <template #default="{ row }">
              {{ row.includedTableCount }} / {{ row.tableCount }} 表
              <div class="muted-text">{{ row.totalRows }} 行 · {{ formatSize(row.fileSize) }}</div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="创建时间" width="170">
            <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
          </ElTableColumn>
          <ElTableColumn label="说明" min-width="180">
            <template #default="{ row }">
              <span v-if="row.errorMessage" class="error">{{ row.errorMessage }}</span>
              <span v-else>{{ row.note || '—' }}</span>
            </template>
          </ElTableColumn>
          <ElTableColumn label="操作" fixed="right" width="150">
            <template #default="{ row }">
              <ElButton
                v-if="row.status === 'SUCCESS'"
                link
                type="primary"
                @click="downloadBackup(row)"
              >
                下载
              </ElButton>
              <ElButton
                v-if="row.status === 'SUCCESS'"
                :loading="restoringId === row.id"
                link
                type="danger"
                @click="restoreBackup(row)"
              >
                恢复
              </ElButton>
            </template>
          </ElTableColumn>
        </ElTable>
      </div>
      <div class="pagination-row">
        <ElPagination
          v-model:current-page="page"
          v-model:page-size="size"
          :page-sizes="[10, 20, 50]"
          :total="total"
          layout="total, sizes, prev, pager, next"
          @current-change="loadData"
          @size-change="loadData"
        />
      </div>
    </div>
  </section>
</template>

<style scoped>
.heading-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 9px;
}

.backup-schedule {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}

.backup-schedule article {
  padding: 20px;
  border: 1px solid #e2ebf3;
  border-radius: 13px;
  background: #d9edf7;
}

.backup-schedule span,
.backup-schedule strong,
.backup-schedule p {
  display: block;
}

.backup-schedule span {
  color: #74889c;
  font-size: 12px;
}

.backup-schedule strong {
  overflow: hidden;
  margin-top: 8px;
  color: #1c5b8e;
  font-size: 18px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.backup-schedule p {
  margin: 7px 0 0;
  color: #8190a3;
  font-size: 11px;
}

.error {
  color: #c45656;
}

@media (max-width: 1120px) {
  .backup-schedule {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
