<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { attendanceApi } from '../../api/attendance'
import { useAuthStore } from '../../stores/auth'
import type {
  AttendanceClassOption,
  AttendanceClassSummary,
  AttendanceEntryRow,
  AttendanceStatus,
} from '../../types/attendance'

const auth = useAuthStore()
const isAdmin = computed(() => auth.primaryRole === 'ADMIN')
const classes = ref<AttendanceClassOption[]>([])
const selectedClassId = ref<number>()
const selectedDate = ref(localDateString(new Date()))
const rows = ref<AttendanceEntryRow[]>([])
const summaryRows = ref<AttendanceClassSummary[]>([])
const loading = ref(false)
const saving = ref(false)
const summaryLoading = ref(false)

const statusMap: Record<
  AttendanceStatus,
  { label: string; type: 'success' | 'warning' | 'danger' | 'info' | 'primary' }
> = {
  NORMAL: { label: '正常', type: 'success' },
  LATE: { label: '迟到', type: 'warning' },
  EARLY_LEAVE: { label: '早退', type: 'warning' },
  ABSENT: { label: '缺勤', type: 'danger' },
  LEAVE: { label: '请假', type: 'primary' },
  UNRECORDED: { label: '未登记', type: 'info' },
}
const statuses: AttendanceStatus[] = [
  'NORMAL',
  'LATE',
  'EARLY_LEAVE',
  'ABSENT',
  'LEAVE',
]

const selectedClass = computed(() =>
  classes.value.find((item) => item.id === selectedClassId.value),
)
const isToday = computed(() => selectedDate.value === localDateString(new Date()))
const monthRange = computed(() => {
  const [year, month] = selectedDate.value.split('-').map(Number)
  const lastDay = new Date(year, month, 0).getDate()
  return {
    fromDate: `${year}-${String(month).padStart(2, '0')}-01`,
    toDate: `${year}-${String(month).padStart(2, '0')}-${String(lastDay).padStart(2, '0')}`,
  }
})
const statusCounts = computed(() => {
  const counts = new Map<AttendanceStatus, number>()
  for (const row of rows.value) {
    counts.set(row.status, (counts.get(row.status) ?? 0) + 1)
  }
  return counts
})

function localDateString(date: Date) {
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000)
  return local.toISOString().slice(0, 10)
}

function disableFuture(date: Date) {
  return localDateString(date) > localDateString(new Date())
}

async function loadClasses() {
  classes.value = await attendanceApi.classes()
  selectedClassId.value = classes.value[0]?.id
  if (selectedClassId.value) {
    await loadWorkspace()
  }
}

async function loadWorkspace() {
  if (!selectedClassId.value) {
    rows.value = []
    summaryRows.value = []
    return
  }
  await Promise.all([loadEntry(), loadSummary()])
}

async function loadEntry() {
  if (!selectedClassId.value) {
    return
  }
  loading.value = true
  try {
    const result = await attendanceApi.entry(
      selectedClassId.value,
      selectedDate.value,
    )
    rows.value = result.map((item) => ({
      ...item,
      status:
        !item.recorded && isToday.value
          ? 'NORMAL'
          : (item.status || 'UNRECORDED'),
    }))
  } finally {
    loading.value = false
  }
}

async function loadSummary() {
  if (!selectedClassId.value) {
    return
  }
  summaryLoading.value = true
  try {
    summaryRows.value = await attendanceApi.classSummary(
      selectedClassId.value,
      monthRange.value.fromDate,
      monthRange.value.toDate,
    )
  } finally {
    summaryLoading.value = false
  }
}

function markAllNormal() {
  if (!isToday.value) {
    return
  }
  for (const row of rows.value) {
    if (row.status !== 'LEAVE') {
      row.status = 'NORMAL'
      row.remark = ''
    }
  }
}

async function saveAttendance() {
  if (!selectedClassId.value || !isToday.value) {
    return
  }
  const records = rows.value
    .filter((row) => row.status && row.status !== 'UNRECORDED')
    .map((row) => ({
      studentId: row.studentId,
      status: row.status,
      remark: row.remark?.trim() || undefined,
    }))
  if (!records.length) {
    ElMessage.warning('没有可保存的考勤记录')
    return
  }
  saving.value = true
  try {
    const result = await attendanceApi.batchSave({
      classId: selectedClassId.value,
      attendanceDate: selectedDate.value,
      records,
    })
    ElMessage.success(
      result.notifiedParents > 0
        ? `考勤已保存，已向家长发送 ${result.notifiedParents} 条异常提醒`
        : '考勤已保存',
    )
    await loadWorkspace()
  } finally {
    saving.value = false
  }
}

onMounted(loadClasses)
</script>

<template>
  <section class="management-page">
    <header class="page-heading">
      <div>
        <h2>{{ isAdmin ? '考勤统计' : '考勤管理' }}</h2>
        <p>
          每日登记正常、迟到、早退、缺勤和请假；当天可修改，次日起自动锁定。
        </p>
      </div>
      <ElButton
        :disabled="!selectedClassId || !isToday"
        :loading="saving"
        type="primary"
        @click="saveAttendance"
      >
        保存当天考勤
      </ElButton>
    </header>

    <div class="attendance-toolbar">
      <div>
        <label>班级</label>
        <ElSelect
          v-model="selectedClassId"
          placeholder="选择班级"
          style="width: 260px"
          @change="loadWorkspace"
        >
          <ElOption
            v-for="item in classes"
            :key="item.id"
            :label="item.label"
            :value="item.id"
          />
        </ElSelect>
      </div>
      <div>
        <label>考勤日期</label>
        <ElDatePicker
          v-model="selectedDate"
          :disabled-date="disableFuture"
          type="date"
          value-format="YYYY-MM-DD"
          @change="loadWorkspace"
        />
      </div>
      <div class="toolbar-status">
        <ElTag :type="isToday ? 'success' : 'info'" effect="light">
          {{ isToday ? '当天可登记' : '历史记录只读' }}
        </ElTag>
        <ElButton
          v-if="isToday && rows.length"
          plain
          type="success"
          @click="markAllNormal"
        >
          全部标记正常
        </ElButton>
      </div>
    </div>

    <div v-if="selectedClass" class="status-strip">
      <ElTag v-for="status in statuses"
        :key="status"
        :type="statusMap[status].type"
        effect="light"
      >
        {{ statusMap[status].label }} {{ statusCounts.get(status) || 0 }} 人
      </ElTag>
    </div>

    <div class="data-card">
      <div class="table-wrap">
        <ElTable
          v-loading="loading"
          :data="rows"
          :empty-text="classes.length ? '当前班级暂无学生' : '当前账号没有可管理的班级'"
          stripe
        >
          <ElTableColumn label="学生" min-width="190">
            <template #default="{ row }">
              <strong>{{ row.studentName }}</strong>
              <div class="muted-text">{{ row.studentNo }}</div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="考勤状态" width="180">
            <template #default="{ row }">
              <ElSelect
                v-model="row.status"
                :disabled="!isToday"
                style="width: 145px"
              >
                <ElOption
                  v-for="status in statuses"
                  :key="status"
                  :label="statusMap[status].label"
                  :value="status"
                />
              </ElSelect>
            </template>
          </ElTableColumn>
          <ElTableColumn label="备注" min-width="320">
            <template #default="{ row }">
              <ElInput
                v-model="row.remark"
                :disabled="!isToday"
                maxlength="255"
                placeholder="可选，例如迟到原因"
              />
            </template>
          </ElTableColumn>
          <ElTableColumn label="记录状态" width="110">
            <template #default="{ row }">
              <ElTag :type="row.recorded ? 'success' : 'info'" effect="plain">
                {{ row.recorded ? '已登记' : '未登记' }}
              </ElTag>
            </template>
          </ElTableColumn>
        </ElTable>
      </div>
    </div>

    <div class="summary-heading">
      <div>
        <h3>{{ selectedClass?.label }} · {{ selectedDate.slice(0, 7) }} 月度汇总</h3>
        <p>出勤率按正常、迟到和早退计入出勤，请假不计入应出勤天数。</p>
      </div>
    </div>
    <div class="data-card">
      <div class="table-wrap">
        <ElTable
          v-loading="summaryLoading"
          :data="summaryRows"
          empty-text="暂无月度考勤数据"
          stripe
        >
          <ElTableColumn label="学生" min-width="180">
            <template #default="{ row }">
              <strong>{{ row.studentName }}</strong>
              <div class="muted-text">{{ row.studentNo }}</div>
            </template>
          </ElTableColumn>
          <ElTableColumn prop="recordedCount" label="登记天数" width="95" />
          <ElTableColumn prop="normalCount" label="正常" width="75" />
          <ElTableColumn prop="lateCount" label="迟到" width="75" />
          <ElTableColumn prop="earlyLeaveCount" label="早退" width="75" />
          <ElTableColumn prop="absentCount" label="缺勤" width="75" />
          <ElTableColumn prop="leaveCount" label="请假" width="75" />
          <ElTableColumn label="出勤率" width="105">
            <template #default="{ row }">
              <strong :class="{ danger: Number(row.attendanceRate) < 90 }">
                {{ Number(row.attendanceRate).toFixed(2) }}%
              </strong>
            </template>
          </ElTableColumn>
        </ElTable>
      </div>
    </div>
  </section>
</template>

<style scoped>
.attendance-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 22px;
  padding: 20px 22px;
  border: 1px solid #e7ecf4;
  border-radius: 15px;
  background: var(--app-card);
}

.attendance-toolbar label {
  display: block;
  margin-bottom: 8px;
  color: #66758b;
  font-size: 12px;
  font-weight: 600;
}

.toolbar-status {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-left: auto;
}

.status-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.summary-heading {
  margin-top: 8px;
}

.summary-heading h3 {
  margin: 0;
  color: #20324e;
  font-size: 18px;
}

.summary-heading p {
  margin: 6px 0 0;
  color: #8a96a8;
  font-size: 12px;
}

.danger {
  color: #c24e4e;
}
</style>
