<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'

import { scoreApi } from '../../api/score'
import type { TeachingOption } from '../../types/assignment'
import type { ExamOption, ScoreEntryRow, ScoreStats } from '../../types/score'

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
  } finally {
    if (serial === querySerial) {
      loading.value = false
    }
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
        <p>按年级、班级、科目查看已发布考试的学生成绩和班级统计。</p>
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
        <span>缺考</span>
        <strong>{{ stats?.absentCount ?? 0 }}</strong>
      </article>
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
          <ElTableColumn label="成绩" min-width="190">
            <template #default="{ row }">
              <span v-if="row.isAbsent === 1" class="score-absent">缺考</span>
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
              {{ row.remark || '—' }}
            </template>
          </ElTableColumn>
        </ElTable>
      </div>
    </div>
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
  grid-template-columns: repeat(5, 1fr);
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
</style>
