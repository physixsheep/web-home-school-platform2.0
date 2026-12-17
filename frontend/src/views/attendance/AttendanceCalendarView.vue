<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'

import { assignmentApi } from '../../api/assignment'
import { attendanceApi } from '../../api/attendance'
import { useAuthStore } from '../../stores/auth'
import type { AttendanceDay, AttendanceMonthly } from '../../types/attendance'

const auth = useAuthStore()
const isParent = computed(() => auth.primaryRole === 'PARENT')
const children = ref<{ id: number; label: string; secondary?: string }[]>([])
const selectedStudentId = ref<number>()
const selectedMonth = ref(currentMonth())
const report = ref<AttendanceMonthly | null>(null)
const loading = ref(false)

const statusMap: Record<
  AttendanceDay['status'],
  { label: string; type: 'success' | 'warning' | 'danger' | 'primary' }
> = {
  NORMAL: { label: '正常', type: 'success' },
  LATE: { label: '迟到', type: 'warning' },
  EARLY_LEAVE: { label: '早退', type: 'warning' },
  ABSENT: { label: '缺勤', type: 'danger' },
  LEAVE: { label: '请假', type: 'primary' },
}

const calendarCells = computed(() => {
  const [year, month] = selectedMonth.value.split('-').map(Number)
  if (!year || !month) {
    return []
  }
  const dayMap = new Map(
    (report.value?.days ?? []).map((item) => [item.date, item]),
  )
  const firstWeekday = (new Date(year, month - 1, 1).getDay() + 6) % 7
  const dayCount = new Date(year, month, 0).getDate()
  const today = localDateString(new Date())
  const cells: ({
    day: number
    date: string
    attendance?: AttendanceDay
    abnormal: boolean
    leave: boolean
    today: boolean
  } | null)[] = Array.from({ length: firstWeekday }, () => null)
  for (let day = 1; day <= dayCount; day++) {
    const date = `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
    const attendance = dayMap.get(date)
    cells.push({
      day,
      date,
      attendance,
      abnormal: Boolean(
        attendance &&
          ['LATE', 'EARLY_LEAVE', 'ABSENT'].includes(attendance.status),
      ),
      leave: attendance?.status === 'LEAVE',
      today: date === today,
    })
  }
  while (cells.length % 7 !== 0) {
    cells.push(null)
  }
  return cells
})

function currentMonth() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

function localDateString(date: Date) {
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000)
  return local.toISOString().slice(0, 10)
}

async function loadOptions() {
  if (!isParent.value) {
    return
  }
  const result = await assignmentApi.options()
  children.value = result.children
  selectedStudentId.value = result.children[0]?.id
}

async function loadReport() {
  if (isParent.value && !selectedStudentId.value) {
    report.value = null
    return
  }
  loading.value = true
  try {
    report.value = await attendanceApi.monthly(
      isParent.value ? selectedStudentId.value : undefined,
      selectedMonth.value,
    )
  } finally {
    loading.value = false
  }
}

async function onChildChange() {
  await loadReport()
}

onMounted(async () => {
  await loadOptions()
  await loadReport()
})
</script>

<template>
  <section class="management-page">
    <header class="page-heading">
      <div>
        <h2>{{ isParent ? '孩子考勤' : '我的考勤' }}</h2>
        <p>按月查看每日考勤，迟到、早退和缺勤日期会重点标记。</p>
      </div>
      <div class="heading-controls">
        <ElSelect
          v-if="isParent"
          v-model="selectedStudentId"
          placeholder="选择孩子"
          style="width: 220px"
          @change="onChildChange"
        >
          <ElOption
            v-for="child in children"
            :key="child.id"
            :label="`${child.label}（${child.secondary || child.id}）`"
            :value="child.id"
          />
        </ElSelect>
        <ElDatePicker
          v-model="selectedMonth"
          type="month"
          value-format="YYYY-MM"
          @change="loadReport"
        />
      </div>
    </header>

    <ElEmpty
      v-if="isParent && children.length === 0"
      description="当前账号尚未绑定学生"
    />

    <div v-else v-loading="loading" class="calendar-content">
      <section v-if="report" class="attendance-summary">
        <div class="summary-person">
          <span>{{ report.studentName }} · {{ report.studentNo }}</span>
          <h3>{{ report.month }}</h3>
          <p>{{ report.recordedCount }} 天已有考勤记录</p>
        </div>
        <div class="summary-stat rate">
          <span>月度出勤率</span>
          <strong>{{ Number(report.attendanceRate).toFixed(2) }}%</strong>
        </div>
        <div class="summary-stat">
          <span>正常</span>
          <strong>{{ report.normalCount }}</strong>
        </div>
        <div class="summary-stat warning">
          <span>迟到 / 早退</span>
          <strong>{{ report.lateCount + report.earlyLeaveCount }}</strong>
        </div>
        <div class="summary-stat danger">
          <span>缺勤</span>
          <strong>{{ report.absentCount }}</strong>
        </div>
        <div class="summary-stat">
          <span>请假</span>
          <strong>{{ report.leaveCount }}</strong>
        </div>
      </section>

      <section class="calendar-card">
        <div class="calendar-heading">
          <div>
            <h3>{{ report?.month || selectedMonth }} 考勤日历</h3>
            <p>异常考勤标记为红色或橙色，请假标记为蓝色。</p>
          </div>
          <div class="legend">
            <span v-for="(item, key) in statusMap" :key="key">
              <i :class="`legend-dot ${key.toLowerCase()}`" />
              {{ item.label }}
            </span>
          </div>
        </div>
        <div class="calendar-grid weekday-row">
          <div v-for="weekday in ['周一', '周二', '周三', '周四', '周五', '周六', '周日']" :key="weekday">
            {{ weekday }}
          </div>
        </div>
        <div class="calendar-grid">
          <div
            v-for="(cell, index) in calendarCells"
            :key="cell?.date || `empty-${index}`"
            class="calendar-cell"
            :class="{
              empty: !cell,
              abnormal: cell?.abnormal,
              leave: cell?.leave,
              today: cell?.today,
            }"
          >
            <template v-if="cell">
              <div class="day-number">{{ cell.day }}</div>
              <template v-if="cell.attendance">
                <ElTag
                  :type="statusMap[cell.attendance.status].type"
                  effect="light"
                  size="small"
                >
                  {{ statusMap[cell.attendance.status].label }}
                </ElTag>
                <p v-if="cell.attendance.remark">{{ cell.attendance.remark }}</p>
              </template>
              <span v-else class="muted-text">无记录</span>
            </template>
          </div>
        </div>
      </section>
    </div>
  </section>
</template>

<style scoped>
.heading-controls {
  display: flex;
  gap: 12px;
}

.calendar-content {
  display: grid;
  gap: 20px;
}

.attendance-summary {
  display: grid;
  grid-template-columns: minmax(220px, 1.8fr) repeat(5, minmax(110px, 0.7fr));
  gap: 14px;
  padding: 22px;
  border-radius: 16px;
  background: #d9edf7;
}

.summary-person span,
.summary-person p,
.summary-stat span {
  color: #73889d;
  font-size: 12px;
}

.summary-person h3 {
  margin: 8px 0 5px;
  color: #183c58;
  font-size: 25px;
}

.summary-person p {
  margin: 0;
}

.summary-stat {
  display: grid;
  align-content: center;
  padding-left: 16px;
  border-left: 1px solid rgba(63, 111, 145, 0.18);
}

.summary-stat strong {
  margin-top: 7px;
  color: #1c5c90;
  font-size: 27px;
}

.summary-stat.rate strong {
  color: #16825d;
}

.summary-stat.warning strong {
  color: #b47317;
}

.summary-stat.danger strong {
  color: #c34d4d;
}

.calendar-card {
  overflow: hidden;
  border: 1px solid #e1eaf3;
  border-radius: 16px;
  background: var(--app-card);
}

.calendar-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  padding: 20px 22px;
  border-bottom: 1px solid #e7edf4;
}

.calendar-heading h3 {
  margin: 0;
  color: #20324e;
  font-size: 18px;
}

.calendar-heading p {
  margin: 6px 0 0;
  color: #8a96a8;
  font-size: 12px;
}

.legend {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  color: #75859a;
  font-size: 12px;
}

.legend span {
  display: flex;
  align-items: center;
  gap: 5px;
}

.legend-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #58ad87;
}

.legend-dot.late,
.legend-dot.early_leave {
  background: #e6a23c;
}

.legend-dot.absent {
  background: #e05b5b;
}

.legend-dot.leave {
  background: #5b8fd2;
}

.calendar-grid {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
}

.calendar-grid.weekday-row {
  color: #7f8ea2;
  background: #f4f8fb;
  font-size: 12px;
  font-weight: 600;
}

.calendar-grid.weekday-row > div {
  padding: 11px;
  text-align: center;
}

.calendar-cell {
  min-height: 112px;
  padding: 12px;
  border-top: 1px solid #edf1f6;
  border-right: 1px solid #edf1f6;
  background: #fff;
}

.calendar-cell:nth-child(7n) {
  border-right: 0;
}

.calendar-cell.empty {
  background: #f8fafc;
}

.calendar-cell.abnormal {
  background: #fff5f2;
}

.calendar-cell.leave {
  background: #f0f6ff;
}

.calendar-cell.today {
  box-shadow: inset 0 0 0 2px #4e91be;
}

.day-number {
  margin-bottom: 10px;
  color: #344a65;
  font-size: 15px;
  font-weight: 700;
}

.calendar-cell p {
  overflow: hidden;
  margin: 7px 0 0;
  color: #7d899b;
  font-size: 11px;
  line-height: 1.5;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 1150px) {
  .attendance-summary {
    grid-template-columns: repeat(3, 1fr);
  }

  .summary-person {
    grid-column: 1 / -1;
  }
}
</style>
