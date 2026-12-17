<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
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

const exams = ref<ExamOption[]>([])
const teachings = ref<TeachingOption[]>([])
const selectedExamId = ref<number>()
const selectedTeachingKey = ref('')
const rows = ref<ScoreEntryRow[]>([])
const stats = ref<ScoreStats | null>(null)
const loading = ref(false)
const saving = ref(false)
const importing = ref(false)
const publishing = ref(false)
const changeReason = ref('')
const historyVisible = ref(false)
const historyLoading = ref(false)
const historyRows = ref<ScoreChangeHistory[]>([])

const compatibleExams = computed(() => {
  const teaching = selectedTeaching.value
  if (!teaching) {
    return exams.value
  }
  return exams.value.filter(
    (exam) =>
      (exam.classId && exam.classId === teaching.classId) ||
      (!exam.classId && exam.gradeId === teaching.gradeId),
  )
})

const selectedTeaching = computed(() =>
  teachings.value.find(
    (item) => `${item.classId}:${item.subjectId}` === selectedTeachingKey.value,
  ),
)
const isPublished = computed(
  () => stats.value?.releaseStatus === 'PUBLISHED',
)
const editable = computed(() => !isPublished.value)

async function loadOptions() {
  const result = await scoreApi.workspaceOptions()
  exams.value = result.exams
  teachings.value = result.teachings
  selectedTeachingKey.value = teachings.value[0]
    ? `${teachings.value[0].classId}:${teachings.value[0].subjectId}`
    : ''
  selectedExamId.value = compatibleExams.value[0]?.id
  if (selectedExamId.value && selectedTeaching.value) {
    await loadEntry()
  }
}

function onTeachingChange() {
  if (
    selectedExamId.value &&
    !compatibleExams.value.some((item) => item.id === selectedExamId.value)
  ) {
    selectedExamId.value = compatibleExams.value[0]?.id
  }
  void loadEntry()
}

async function loadEntry() {
  if (!selectedExamId.value || !selectedTeaching.value) {
    rows.value = []
    stats.value = null
    return
  }
  loading.value = true
  try {
    const teaching = selectedTeaching.value
    const [entryRows, statistics] = await Promise.all([
      scoreApi.entryRows(
        selectedExamId.value,
        teaching.classId,
        teaching.subjectId,
      ),
      scoreApi.statistics(
        selectedExamId.value,
        teaching.classId,
        teaching.subjectId,
      ),
    ])
    rows.value = entryRows.map((item) => ({
      ...item,
      score: item.score == null ? undefined : Number(item.score),
    }))
    stats.value = statistics
  } finally {
    loading.value = false
  }
}

function onAbsentChange(row: ScoreEntryRow) {
  if (row.isAbsent === 1) {
    row.score = undefined
  }
}

async function saveScores() {
  if (!selectedExamId.value || !selectedTeaching.value) {
    return
  }
  const records = rows.value
    .filter((row) => row.isAbsent === 1 || row.score !== undefined)
    .map((row) => ({
      studentId: row.studentId,
      score: row.isAbsent === 1 ? undefined : row.score,
      absent: row.isAbsent === 1,
      remark: row.remark || undefined,
    }))
  if (records.length === 0) {
    ElMessage.warning('请至少填写一名学生的成绩或标记缺考')
    return
  }
  saving.value = true
  try {
    const teaching = selectedTeaching.value
    await scoreApi.batchSave({
      examId: selectedExamId.value,
      classId: teaching.classId,
      subjectId: teaching.subjectId,
      changeReason: changeReason.value.trim() || undefined,
      records,
    })
    ElMessage.success('成绩已保存')
    await loadEntry()
  } finally {
    saving.value = false
  }
}

async function handleImport(request: UploadRequestOptions) {
  if (!selectedExamId.value || !selectedTeaching.value || !editable.value) {
    return
  }
  importing.value = true
  try {
    const result = await scoreApi.importScores(
      selectedExamId.value,
      selectedTeaching.value.classId,
      selectedTeaching.value.subjectId,
      request.file,
      changeReason.value.trim() || 'Excel批量导入',
    )
    if (result.imported) {
      ElMessage.success(`成功导入 ${result.successCount} 条成绩`)
      request.onSuccess(result)
      await loadEntry()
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
  if (!selectedExamId.value || !selectedTeaching.value) {
    return
  }
  await scoreApi.downloadImportTemplate(
    selectedExamId.value,
    selectedTeaching.value.classId,
    selectedTeaching.value.subjectId,
  )
  ElMessage.success('成绩导入模板已开始下载')
}

async function exportScores() {
  if (!selectedExamId.value || !selectedTeaching.value) {
    return
  }
  await scoreApi.exportScores(
    selectedExamId.value,
    selectedTeaching.value.classId,
  )
  ElMessage.success('班级成绩单已开始下载')
}

async function publishScores() {
  if (!selectedExamId.value || !selectedTeaching.value) {
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认发布“${selectedTeaching.value.gradeName}${selectedTeaching.value.className} · ${selectedTeaching.value.subjectName}”成绩吗？发布后学生和家长可查看。`,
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
      selectedTeaching.value.classId,
      selectedTeaching.value.subjectId,
    )
    ElMessage.success(`成绩已发布，已通知 ${result.notifiedCount} 人`)
    await loadEntry()
  } finally {
    publishing.value = false
  }
}

async function openHistory() {
  if (!selectedExamId.value || !selectedTeaching.value) {
    return
  }
  historyVisible.value = true
  historyLoading.value = true
  try {
    historyRows.value = await scoreApi.history(
      selectedExamId.value,
      selectedTeaching.value.classId,
      selectedTeaching.value.subjectId,
    )
  } finally {
    historyLoading.value = false
  }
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

onMounted(loadOptions)
</script>

<template>
  <section class="management-page">
    <header class="page-heading">
      <div>
        <h2>成绩管理</h2>
        <p>录入、导入和核对学生成绩，完整录入后发布给对应学生及家长。</p>
      </div>
      <div class="heading-actions">
        <ElTag
          v-if="stats"
          :type="isPublished ? 'success' : stats.releaseStatus === 'WITHDRAWN' ? 'warning' : 'info'"
          effect="light"
        >
          {{ isPublished ? '成绩已发布' : stats.releaseStatus === 'WITHDRAWN' ? '发布已撤回' : '未发布' }}
        </ElTag>
        <ElButton :disabled="!rows.length || !editable" @click="downloadTemplate">
          下载模板
        </ElButton>
        <ElUpload
          accept=".xlsx,.csv"
          :disabled="!rows.length || !editable || importing"
          :http-request="handleImport"
          :show-file-list="false"
        >
          <ElButton :disabled="!rows.length || !editable" :loading="importing">
            导入成绩
          </ElButton>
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
          :disabled="!rows.length || !editable"
          :loading="saving"
          type="primary"
          @click="saveScores"
        >
          保存成绩
        </ElButton>
      </div>
    </header>

    <div class="score-toolbar">
      <div>
        <label>考试</label>
        <ElSelect
          v-model="selectedExamId"
          placeholder="选择考试"
          style="width: 320px"
          @change="loadEntry"
        >
          <ElOption
            v-for="exam in compatibleExams"
            :key="exam.id"
            :label="`${exam.name}（${exam.examDate}）`"
            :value="exam.id"
          />
        </ElSelect>
      </div>
      <div>
        <label>班级学科</label>
        <ElSelect
          v-model="selectedTeachingKey"
          placeholder="选择班级和学科"
          style="width: 300px"
          @change="onTeachingChange"
        >
          <ElOption
            v-for="item in teachings"
            :key="`${item.classId}:${item.subjectId}`"
            :label="`${item.gradeName}${item.className} · ${item.subjectName}`"
            :value="`${item.classId}:${item.subjectId}`"
          />
        </ElSelect>
      </div>
      <div class="reason-field">
        <label>修改原因</label>
        <ElInput
          v-model="changeReason"
          clearable
          maxlength="255"
          placeholder="可选，将写入成绩修改历史"
        />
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
          <p>按学科满分比例统计，仅计算非缺考成绩。</p>
        </div>
        <ElTag effect="plain">及格 {{ stats.passCount }} 人 · 优秀 {{ stats.excellentCount }} 人</ElTag>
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
      <div class="table-wrap">
        <ElTable
          v-loading="loading"
          :data="rows"
          empty-text="请选择考试和任教班级学科"
          stripe
        >
          <ElTableColumn label="学生" min-width="180">
            <template #default="{ row }">
              <strong>{{ row.studentName }}</strong>
              <div class="muted-text">{{ row.studentNo }}</div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="排名" width="80">
            <template #default="{ row }">
              <strong v-if="row.classRank">第 {{ row.classRank }} 名</strong>
              <span v-else class="muted-text">—</span>
            </template>
          </ElTableColumn>
          <ElTableColumn label="缺考" width="110">
            <template #default="{ row }">
              <ElSwitch
                v-model="row.isAbsent"
                :active-value="1"
                :inactive-value="0"
                :disabled="!editable"
                @change="onAbsentChange(row)"
              />
            </template>
          </ElTableColumn>
          <ElTableColumn label="成绩" width="190">
            <template #default="{ row }">
              <ElInputNumber
                v-model="row.score"
                :disabled="row.isAbsent === 1 || !editable"
                :min="0"
                :max="selectedTeaching?.fullScore || 999"
                :precision="2"
                placeholder="未录入"
              />
              <span class="full-score">/ {{ selectedTeaching?.fullScore }}</span>
            </template>
          </ElTableColumn>
          <ElTableColumn label="备注" min-width="240">
            <template #default="{ row }">
              <ElInput
                v-model="row.remark"
                :disabled="!editable"
                maxlength="255"
                placeholder="可选"
              />
            </template>
          </ElTableColumn>
        </ElTable>
      </div>
    </div>

    <ElDrawer v-model="historyVisible" size="820px" title="成绩修改历史">
      <ElAlert
        :closable="false"
        title="每次成绩录入、导入和修改都会保留版本，历史最多展示最近 200 条。"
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
        <ElTableColumn prop="changeReason" label="原因" min-width="150">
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
.score-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 24px;
  padding: 20px 22px;
  border: 1px solid #e7ecf4;
  border-radius: 15px;
  background: var(--app-card);
}

.reason-field {
  min-width: 280px;
  flex: 1;
}

.score-toolbar label {
  display: block;
  margin-bottom: 9px;
  color: #66758b;
  font-size: 12px;
  font-weight: 600;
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
  color: #8895a7;
  font-size: 12px;
}

.stats-grid strong {
  margin-top: 8px;
  color: #1d5fb9;
  font-size: 24px;
}

.full-score {
  margin-left: 7px;
  color: #94a0b1;
  font-size: 12px;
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
  margin-bottom: 8px;
  color: #526981;
  font-size: 12px;
  font-weight: 600;
}

@media (max-width: 1120px) {
  .distribution-list {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>

