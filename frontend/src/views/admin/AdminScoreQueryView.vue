<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  ElMessage,
  ElMessageBox,
  type UploadRequestOptions,
} from 'element-plus'

import { scoreApi } from '../../api/score'
import type { TeachingOption } from '../../types/assignment'
import type {
  ExamOption,
  ScoreChangeHistory,
  ScoreEntryRow,
  ScoreStats,
} from '../../types/score'

interface FilterOption {
  id: number
  label: string
}

interface SubjectOption extends FilterOption {
  fullScore: number
}

const exams = ref<ExamOption[]>([])
const teachingOptions = ref<TeachingOption[]>([])
const selectedGradeId = ref<number>()
const selectedClassId = ref<number>()
const selectedSubjectId = ref<number>()
const selectedExamId = ref<number>()
const rows = ref<ScoreEntryRow[]>([])
const stats = ref<ScoreStats | null>(null)
const loadingOptions = ref(false)
const loading = ref(false)
const saving = ref(false)
const importing = ref(false)
const publishing = ref(false)
const editing = ref(false)
const changeReason = ref('')
const historyVisible = ref(false)
const historyLoading = ref(false)
const historyRows = ref<ScoreChangeHistory[]>([])
let querySerial = 0

const grades = computed<FilterOption[]>(() => {
  const options = new Map<number, string>()
  for (const item of teachingOptions.value) {
    if (!options.has(item.gradeId)) {
      options.set(item.gradeId, item.gradeName)
    }
  }
  return [...options.entries()].map(([id, label]) => ({ id, label }))
})

const classes = computed<FilterOption[]>(() => {
  const options = new Map<number, string>()
  for (const item of teachingOptions.value) {
    if (item.gradeId === selectedGradeId.value && !options.has(item.classId)) {
      options.set(item.classId, item.className)
    }
  }
  return [...options.entries()].map(([id, label]) => ({ id, label }))
})

const subjects = computed<SubjectOption[]>(() => {
  const options = new Map<number, SubjectOption>()
  for (const item of teachingOptions.value) {
    if (item.classId === selectedClassId.value && !options.has(item.subjectId)) {
      options.set(item.subjectId, {
        id: item.subjectId,
        label: item.subjectName,
        fullScore: Number(item.fullScore),
      })
    }
  }
  return [...options.values()]
})

const compatibleExams = computed(() =>
  exams.value.filter(
    (exam) =>
      exam.gradeId === selectedGradeId.value &&
      (!exam.classId || exam.classId === selectedClassId.value),
  ),
)

const selectedGrade = computed(() =>
  grades.value.find((item) => item.id === selectedGradeId.value),
)
const selectedClass = computed(() =>
  classes.value.find((item) => item.id === selectedClassId.value),
)
const selectedSubject = computed(() =>
  subjects.value.find((item) => item.id === selectedSubjectId.value),
)
const selectedExam = computed(() =>
  compatibleExams.value.find((item) => item.id === selectedExamId.value),
)

const scopeTitle = computed(() => {
  const parts = [selectedGrade.value?.label, selectedClass.value?.label].filter(Boolean)
  return parts.length ? parts.join(' · ') : '请选择查询范围'
})

const emptyText = computed(() => {
  if (!selectedExamId.value) {
    return '当前筛选条件下暂无已发布考试'
  }
  return '当前考试尚未录入该科目成绩'
})
const isPublished = computed(
  () => stats.value?.releaseStatus === 'PUBLISHED',
)

function syncSelections() {
  if (!classes.value.some((item) => item.id === selectedClassId.value)) {
    selectedClassId.value = classes.value[0]?.id
  }
  if (!subjects.value.some((item) => item.id === selectedSubjectId.value)) {
    selectedSubjectId.value = subjects.value[0]?.id
  }
  if (!compatibleExams.value.some((item) => item.id === selectedExamId.value)) {
    selectedExamId.value = compatibleExams.value[0]?.id
  }
}

async function loadScores() {
  const serial = ++querySerial
  if (!selectedExamId.value || !selectedClassId.value || !selectedSubjectId.value) {
    rows.value = []
    stats.value = null
    loading.value = false
    return
  }
  loading.value = true
  try {
    const [entryRows, statistics] = await Promise.all([
      scoreApi.entryRows(
        selectedExamId.value,
        selectedClassId.value,
        selectedSubjectId.value,
      ),
      scoreApi.statistics(
        selectedExamId.value,
        selectedClassId.value,
        selectedSubjectId.value,
      ),
    ])
    if (serial !== querySerial) {
      return
    }
    rows.value = entryRows
    stats.value = statistics
    editing.value = false
  } finally {
    if (serial === querySerial) {
      loading.value = false
    }
  }
}

async function saveScores() {
  if (!selectedExamId.value || !selectedClassId.value || !selectedSubjectId.value) {
    return
  }
  const records = rows.value
    .filter((row) => row.isAbsent === 1 || row.score != null)
    .map((row) => ({
      studentId: row.studentId,
      score: row.isAbsent === 1 ? undefined : row.score,
      absent: row.isAbsent === 1,
      remark: row.remark || undefined,
    }))
  if (records.length === 0) {
    ElMessage.warning('暂无可保存的成绩')
    return
  }
  saving.value = true
  try {
    await scoreApi.batchSave({
      examId: selectedExamId.value,
      classId: selectedClassId.value,
      subjectId: selectedSubjectId.value,
      changeReason: changeReason.value.trim() || undefined,
      records,
    })
    ElMessage.success('成绩修改已保存并记录历史')
    editing.value = false
    await loadScores()
  } finally {
    saving.value = false
  }
}

async function handleImport(request: UploadRequestOptions) {
  if (!selectedExamId.value || !selectedClassId.value || !selectedSubjectId.value) {
    return
  }
  importing.value = true
  try {
    const result = await scoreApi.importScores(
      selectedExamId.value,
      selectedClassId.value,
      selectedSubjectId.value,
      request.file,
      changeReason.value.trim() || '管理员批量导入',
    )
    if (result.imported) {
      ElMessage.success(`成功导入 ${result.successCount} 条成绩`)
      request.onSuccess(result)
      await loadScores()
      return
    }
    const details = result.errors
      .slice(0, 10)
      .map((item) => `第 ${item.rowNumber} 行：${item.message}`)
      .join('\n')
    await ElMessageBox.alert(
      `${result.message}\n${details}`,
      '成绩导入失败',
      { type: 'error', confirmButtonText: '知道了' },
    ).catch(() => undefined)
  } catch {
    // The HTTP interceptor displays request-level errors.
  } finally {
    importing.value = false
  }
}

async function downloadTemplate() {
  if (!selectedExamId.value || !selectedClassId.value || !selectedSubjectId.value) {
    return
  }
  await scoreApi.downloadImportTemplate(
    selectedExamId.value,
    selectedClassId.value,
    selectedSubjectId.value,
  )
  ElMessage.success('成绩导入模板已开始下载')
}

async function exportScores() {
  if (!selectedExamId.value || !selectedClassId.value) {
    return
  }
  await scoreApi.exportScores(selectedExamId.value, selectedClassId.value)
  ElMessage.success('班级成绩单已开始下载')
}

async function publishScores() {
  if (!selectedExamId.value || !selectedClassId.value || !selectedSubjectId.value) {
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认发布“${scopeTitle.value} · ${selectedSubject.value?.label}”成绩吗？发布后学生和家长可查看。`,
      '发布成绩',
      {
        type: 'warning',
        confirmButtonText: '发布并通知',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  publishing.value = true
  try {
    const result = await scoreApi.publishScores(
      selectedExamId.value,
      selectedClassId.value,
      selectedSubjectId.value,
    )
    ElMessage.success(`成绩已发布，已通知 ${result.notifiedCount} 人`)
    await loadScores()
  } finally {
    publishing.value = false
  }
}

async function withdrawScores() {
  if (!selectedExamId.value || !selectedClassId.value || !selectedSubjectId.value) {
    return
  }
  try {
    await ElMessageBox.confirm(
      '撤回后学生和家长将暂时看不到本次成绩，确认继续吗？',
      '撤回成绩发布',
      {
        type: 'warning',
        confirmButtonText: '确认撤回',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  publishing.value = true
  try {
    await scoreApi.withdrawScores(
      selectedExamId.value,
      selectedClassId.value,
      selectedSubjectId.value,
    )
    ElMessage.success('成绩发布已撤回')
    await loadScores()
  } finally {
    publishing.value = false
  }
}

async function openHistory() {
  if (!selectedExamId.value || !selectedClassId.value || !selectedSubjectId.value) {
    return
  }
  historyVisible.value = true
  historyLoading.value = true
  try {
    historyRows.value = await scoreApi.history(
      selectedExamId.value,
      selectedClassId.value,
      selectedSubjectId.value,
    )
  } finally {
    historyLoading.value = false
  }
}

async function onGradeChange() {
  selectedClassId.value = undefined
  selectedSubjectId.value = undefined
  selectedExamId.value = undefined
  syncSelections()
  await loadScores()
}

async function onClassChange() {
  selectedSubjectId.value = undefined
  selectedExamId.value = undefined
  syncSelections()
  await loadScores()
}

function formatNumber(value?: number) {
  if (value == null) {
    return '—'
  }
  const numeric = Number(value)
  return Number.isInteger(numeric) ? String(numeric) : numeric.toFixed(2)
}

function formatAverage(value?: number) {
  return value == null ? '—' : Number(value).toFixed(2)
}

function formatHistoryValue(
  score?: number,
  absent?: number,
  remark?: string,
) {
  if (absent === 1) {
    return '缺考'
  }
  if (score == null) {
    return '未录入'
  }
  return `${Number(score).toFixed(2)}${remark ? `（${remark}）` : ''}`
}

function formatDate(value?: string) {
  return value
    ? new Date(value).toLocaleString('zh-CN', { hour12: false })
    : '—'
}

function onAbsentChange(row: ScoreEntryRow) {
  if (row.isAbsent === 1) {
    row.score = undefined
  }
}

function rowStatus(row: ScoreEntryRow) {
  if (row.isAbsent === 1) {
    return { label: '缺考', type: 'danger' as const }
  }
  if (row.score == null) {
    return { label: '未录入', type: 'warning' as const }
  }
  return { label: '已录入', type: 'success' as const }
}

async function loadOptions() {
  loadingOptions.value = true
  try {
    const result = await scoreApi.workspaceOptions()
    exams.value = result.exams
    teachingOptions.value = result.teachings
    selectedGradeId.value = grades.value[0]?.id
    syncSelections()
    await loadScores()
  } finally {
    loadingOptions.value = false
  }
}

onMounted(loadOptions)
</script>

<template>
  <section class="management-page">
    <header class="page-heading">
      <div>
        <h2>成绩查询</h2>
        <p>按年级、班级、科目查看成绩，管理员可发布、撤回、修正并查看修改历史。</p>
      </div>
      <div class="heading-actions">
        <ElTag
          v-if="stats"
          :type="isPublished ? 'success' : stats.releaseStatus === 'WITHDRAWN' ? 'warning' : 'info'"
          effect="light"
        >
          {{ isPublished ? '已发布' : stats.releaseStatus === 'WITHDRAWN' ? '发布已撤回' : '未发布' }}
        </ElTag>
        <ElButton :disabled="!rows.length" @click="downloadTemplate">下载模板</ElButton>
        <ElUpload
          accept=".xlsx,.csv"
          :disabled="!rows.length || importing"
          :http-request="handleImport"
          :show-file-list="false"
        >
          <ElButton :disabled="!rows.length" :loading="importing">导入成绩</ElButton>
        </ElUpload>
        <ElButton :disabled="!rows.length" @click="exportScores">导出成绩单</ElButton>
        <ElButton :disabled="!rows.length" @click="openHistory">修改历史</ElButton>
        <ElButton
          v-if="!isPublished"
          :disabled="!rows.length"
          :loading="publishing"
          type="success"
          @click="publishScores"
        >
          发布成绩
        </ElButton>
        <ElButton
          v-else
          :disabled="!rows.length"
          :loading="publishing"
          type="warning"
          @click="withdrawScores"
        >
          撤回发布
        </ElButton>
        <ElButton v-if="!editing" :disabled="!rows.length" @click="editing = true">
          修改成绩
        </ElButton>
        <ElButton v-else @click="editing = false">取消修改</ElButton>
        <ElButton
          v-if="editing"
          :loading="saving"
          type="primary"
          @click="saveScores"
        >
          保存修改
        </ElButton>
      </div>
    </header>

    <div v-loading="loadingOptions" class="score-filter-card">
      <div class="filter-item">
        <label>年级</label>
        <ElSelect
          v-model="selectedGradeId"
          class="filter-select"
          placeholder="请选择年级"
          @change="onGradeChange"
        >
          <ElOption
            v-for="item in grades"
            :key="item.id"
            :label="item.label"
            :value="item.id"
          />
        </ElSelect>
      </div>
      <div class="filter-item">
        <label>班级</label>
        <ElSelect
          v-model="selectedClassId"
          class="filter-select"
          placeholder="请选择班级"
          @change="onClassChange"
        >
          <ElOption
            v-for="item in classes"
            :key="item.id"
            :label="item.label"
            :value="item.id"
          />
        </ElSelect>
      </div>
      <div class="filter-item">
        <label>科目</label>
        <ElSelect
          v-model="selectedSubjectId"
          class="filter-select"
          placeholder="请选择科目"
          @change="loadScores"
        >
          <ElOption
            v-for="item in subjects"
            :key="item.id"
            :label="item.label"
            :value="item.id"
          />
        </ElSelect>
      </div>
      <div class="filter-item exam-filter">
        <label>考试</label>
        <ElSelect
          v-model="selectedExamId"
          class="filter-select"
          placeholder="请选择考试"
          @change="loadScores"
        >
          <ElOption
            v-for="item in compatibleExams"
            :key="item.id"
            :label="`${item.name}（${item.examDate}）`"
            :value="item.id"
          />
        </ElSelect>
      </div>
    </div>

    <div class="stats-grid">
      <article>
        <span>班级人数</span>
        <strong>{{ stats?.classStudentCount ?? 0 }}</strong>
      </article>
      <article>
        <span>已录入</span>
        <strong>{{ stats?.enteredCount ?? 0 }}</strong>
      </article>
      <article>
        <span>平均分</span>
        <strong>{{ formatAverage(stats?.averageScore) }}</strong>
      </article>
      <article>
        <span>最高分</span>
        <strong>{{ formatAverage(stats?.highestScore) }}</strong>
      </article>
      <article>
        <span>最低分</span>
        <strong>{{ formatAverage(stats?.lowestScore) }}</strong>
      </article>
      <article>
        <span>及格率</span>
        <strong>{{ formatAverage(stats?.passRate) }}%</strong>
      </article>
      <article>
        <span>优秀率</span>
        <strong>{{ formatAverage(stats?.excellentRate) }}%</strong>
      </article>
      <article>
        <span>缺考</span>
        <strong>{{ stats?.absentCount ?? 0 }}</strong>
      </article>
    </div>

    <div v-if="stats?.distribution?.length" class="distribution-card">
      <div class="distribution-heading">
        <div>
          <h3>分数段分布</h3>
          <p>及格 {{ stats.passCount }} 人，优秀 {{ stats.excellentCount }} 人。</p>
        </div>
        <ElTag effect="plain">已录入 {{ stats.enteredCount }} / {{ stats.classStudentCount }}</ElTag>
      </div>
      <div class="distribution-list">
        <div v-for="item in stats.distribution" :key="item.range">
          <span>{{ item.range }} · {{ item.count }} 人</span>
          <ElProgress
            :percentage="Number(item.percentage)"
            :show-text="false"
            :stroke-width="8"
          />
        </div>
      </div>
    </div>

    <div class="data-card">
      <div class="score-context">
        <div>
          <strong>{{ scopeTitle }}</strong>
          <p v-if="selectedExam">
            {{ selectedExam.name }} · {{ selectedExam.examDate }}
          </p>
        </div>
        <ElTag v-if="selectedSubject" type="primary" effect="light">
          {{ selectedSubject.label }} · 满分 {{ formatNumber(selectedSubject.fullScore) }}
        </ElTag>
      </div>
      <div v-if="editing" class="change-reason-row">
        <span>修改原因</span>
        <ElInput
          v-model="changeReason"
          clearable
          maxlength="255"
          placeholder="建议填写修改原因，例如复核后更正、补录缺考备注"
        />
      </div>
      <div class="table-wrap">
        <ElTable
          v-loading="loading"
          :data="rows"
          :empty-text="emptyText"
          :row-key="(row: ScoreEntryRow) => row.studentId"
          stripe
        >
          <ElTableColumn label="学生" min-width="210">
            <template #default="{ row }">
              <strong>{{ row.studentName }}</strong>
              <div class="muted-text">{{ row.studentNo }}</div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="排名" width="90">
            <template #default="{ row }">
              <strong v-if="row.classRank">第 {{ row.classRank }} 名</strong>
              <span v-else class="muted-text">—</span>
            </template>
          </ElTableColumn>
          <ElTableColumn label="缺考" width="105">
            <template #default="{ row }">
              <ElSwitch
                v-if="editing"
                v-model="row.isAbsent"
                :active-value="1"
                :inactive-value="0"
                @change="onAbsentChange(row)"
              />
              <span v-else-if="row.isAbsent === 1" class="score-absent">缺考</span>
              <span v-else>正常</span>
            </template>
          </ElTableColumn>
          <ElTableColumn label="成绩" min-width="190">
            <template #default="{ row }">
              <ElInputNumber
                v-if="editing && row.isAbsent !== 1"
                v-model="row.score"
                :min="0"
                :max="selectedSubject?.fullScore || 999"
                :precision="2"
                placeholder="未录入"
              />
              <span v-else-if="row.isAbsent === 1" class="score-absent">缺考</span>
              <span v-else-if="row.score == null" class="muted-text">未录入</span>
              <span v-else class="score-value">
                {{ formatNumber(row.score) }}
                <small>/ {{ formatNumber(selectedSubject?.fullScore) }}</small>
              </span>
            </template>
          </ElTableColumn>
          <ElTableColumn label="状态" width="120">
            <template #default="{ row }">
              <ElTag :type="rowStatus(row).type" effect="light">
                {{ rowStatus(row).label }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn label="备注" min-width="260">
            <template #default="{ row }">
              <ElInput
                v-if="editing"
                v-model="row.remark"
                maxlength="255"
                placeholder="可选"
              />
              <template v-else>{{ row.remark || '—' }}</template>
            </template>
          </ElTableColumn>
        </ElTable>
      </div>
    </div>

    <ElDrawer v-model="historyVisible" size="820px" title="成绩修改历史">
      <ElAlert
        :closable="false"
        title="发布前后的每次录入、导入和修正均保留版本；发布后只有管理员可以修改。"
        type="info"
      />
      <ElTable
        v-loading="historyLoading"
        :data="historyRows"
        empty-text="暂无成绩修改历史"
        style="margin-top: 18px"
      >
        <ElTableColumn label="学生" width="150">
          <template #default="{ row }">
            <strong>{{ row.studentName }}</strong>
            <div class="muted-text">{{ row.studentNo }}</div>
          </template>
        </ElTableColumn>
        <ElTableColumn label="版本" width="70">
          <template #default="{ row }">V{{ row.revisionNo }}</template>
        </ElTableColumn>
        <ElTableColumn label="修改前" min-width="110">
          <template #default="{ row }">
            {{ row.oldIsAbsent == null && row.oldScore == null ? '首次录入' : formatHistoryValue(row.oldScore, row.oldIsAbsent, row.oldRemark) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="修改后" min-width="110">
          <template #default="{ row }">
            {{ formatHistoryValue(row.newScore, row.newIsAbsent, row.newRemark) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="原因" min-width="150">
          <template #default="{ row }">{{ row.changeReason || '未填写' }}</template>
        </ElTableColumn>
        <ElTableColumn label="操作人/时间" width="170">
          <template #default="{ row }">
            <div>{{ row.changedBy }}</div>
            <div class="muted-text">{{ formatDate(row.changedAt) }}</div>
          </template>
        </ElTableColumn>
      </ElTable>
    </ElDrawer>
  </section>
</template>

<style scoped>
.score-filter-card {
  display: grid;
  grid-template-columns: repeat(4, minmax(180px, 1fr));
  gap: 18px 22px;
  min-height: 106px;
  padding: 20px 22px;
  border: 1px solid var(--app-border);
  border-radius: 15px;
  background: var(--app-card);
  box-shadow: 0 8px 24px rgba(36, 101, 139, 0.12);
}

.filter-item label {
  display: block;
  margin-bottom: 9px;
  color: #66758b;
  font-size: 12px;
  font-weight: 600;
}

.filter-select {
  width: 100%;
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}

.stats-grid article {
  padding: 20px;
  border: 1px solid #e7ecf4;
  border-radius: 13px;
  background: #d9edf7;
}

.stats-grid span,
.stats-grid strong {
  display: block;
}

.stats-grid span {
  color: #788ea0;
  font-size: 12px;
}

.stats-grid strong {
  margin-top: 8px;
  color: #1d5fb9;
  font-size: 24px;
}

.score-context {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 18px 22px;
  border-bottom: 1px solid #dcedf7;
  background: #d8edf7;
}

.score-context strong {
  color: #174861;
  font-size: 16px;
}

.score-context p {
  margin: 6px 0 0;
  color: var(--app-muted);
  font-size: 12px;
}

.score-value {
  color: #1d5fb9;
  font-size: 20px;
  font-weight: 700;
}

.score-value small {
  margin-left: 5px;
  color: #8496aa;
  font-size: 12px;
  font-weight: 500;
}

.score-absent {
  color: #c45656;
  font-weight: 700;
}

.heading-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
}

.distribution-card {
  padding: 20px 22px;
  border: 1px solid #e7ecf4;
  border-radius: 15px;
  background: var(--app-card);
}

.distribution-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.distribution-heading h3 {
  margin: 0;
  color: #20324e;
  font-size: 16px;
}

.distribution-heading p {
  margin: 6px 0 0;
  color: #8a96a8;
  font-size: 12px;
}

.distribution-list {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 14px;
  margin-top: 18px;
}

.distribution-list > div {
  padding: 14px;
  border-radius: 10px;
  background: #edf6fb;
}

.distribution-list span {
  display: block;
  margin-bottom: 9px;
  color: #526981;
  font-size: 12px;
  font-weight: 600;
}

.change-reason-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 22px;
  border-bottom: 1px solid #dcedf7;
  background: #fff9ee;
}

.change-reason-row span {
  flex: 0 0 auto;
  color: #8b6424;
  font-size: 13px;
  font-weight: 600;
}

@media (max-width: 1120px) {
  .distribution-list {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
