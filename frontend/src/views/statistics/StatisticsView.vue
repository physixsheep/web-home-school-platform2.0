<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { statisticsApi } from '../../api/statistics'
import StatisticsCharts from '../../components/charts/StatisticsCharts.vue'
import type { StatisticsOverview } from '../../types/statistics'

const loading = ref(false)
const overview = ref<StatisticsOverview | null>(null)
const selectedGradeName = ref('ALL')

const gradeOptions = computed(() => overview.value?.grades ?? [])

const visibleClasses = computed(() => {
  if (!overview.value) {
    return []
  }
  if (selectedGradeName.value === 'ALL') {
    return overview.value.classes
  }
  return overview.value.classes.filter(
    (item) => item.gradeName === selectedGradeName.value,
  )
})

async function loadData(showMessage = false) {
  loading.value = true
  try {
    overview.value = await statisticsApi.overview()
    if (showMessage) {
      ElMessage.success('统计数据已更新')
    }
  } finally {
    loading.value = false
  }
}

onMounted(() => loadData())
</script>

<template>
  <div v-loading="loading" class="statistics-page">
    <section class="statistics-hero">
      <div>
        <p>LIVE DATA INSIGHTS</p>
        <h2>全校综合数据统计中心</h2>
        <span>数据从学生、教师、家长、年级和班级业务表实时聚合。</span>
      </div>
      <div class="hero-actions">
        <div class="ratio-badge">
          <strong>{{ overview?.studentTeacherRatio ?? 0 }}</strong>
          <span>学生 / 教师</span>
        </div>
        <ElButton plain @click="loadData(true)">刷新数据</ElButton>
      </div>
    </section>

    <section class="metric-grid">
      <article>
        <span>年级数量</span>
        <strong>{{ overview?.gradeCount ?? 0 }}</strong>
        <small>启用年级</small>
      </article>
      <article>
        <span>班级数量</span>
        <strong>{{ overview?.classCount ?? 0 }}</strong>
        <small>启用行政班</small>
      </article>
      <article>
        <span>在读学生</span>
        <strong>{{ overview?.studentCount ?? 0 }}</strong>
        <small>有效学生档案</small>
      </article>
      <article>
        <span>在职教师</span>
        <strong>{{ overview?.teacherCount ?? 0 }}</strong>
        <small>参与教学教师</small>
      </article>
      <article>
        <span>家长用户</span>
        <strong>{{ overview?.parentCount ?? 0 }}</strong>
        <small>有效家长档案</small>
      </article>
      <article class="accent-card">
        <span>平均班额</span>
        <strong>{{ overview?.averageClassSize ?? 0 }}</strong>
        <small>学生人数 / 班级数</small>
      </article>
    </section>

    <section class="filter-panel">
      <div>
        <h3>年级与班级筛选</h3>
        <p>选择年级后，班级规模图和下方班级明细会同步筛选。</p>
      </div>
      <ElSelect
        v-model="selectedGradeName"
        aria-label="选择年级"
        style="width: 180px"
      >
        <ElOption label="全部年级" value="ALL" />
        <ElOption
          v-for="grade in gradeOptions"
          :key="grade.gradeId"
          :label="grade.gradeName"
          :value="grade.gradeName"
        />
      </ElSelect>
    </section>

    <StatisticsCharts
      :grades="overview?.grades ?? []"
      :classes="overview?.classes ?? []"
      :gender-distribution="overview?.genderDistribution ?? []"
      :selected-grade-name="selectedGradeName"
    />

    <section class="table-card">
      <div class="section-heading">
        <div>
          <h3>年级统计明细</h3>
          <p>每个年级的班级、学生、家长和教师配置情况。</p>
        </div>
      </div>
      <ElTable :data="overview?.grades ?? []" stripe>
        <ElTableColumn prop="gradeName" label="年级" min-width="100" />
        <ElTableColumn prop="classCount" label="班级数" min-width="90" />
        <ElTableColumn prop="studentCount" label="学生数" min-width="90" />
        <ElTableColumn prop="teacherCount" label="教师数" min-width="90" />
        <ElTableColumn prop="parentCount" label="家长数" min-width="90" />
        <ElTableColumn
          prop="averageClassSize"
          label="平均班额"
          min-width="100"
        />
      </ElTable>
    </section>

    <section class="table-card">
      <div class="section-heading">
        <div>
          <h3>班级统计明细</h3>
          <p>当前筛选范围内每个班级的实时人数。</p>
        </div>
        <span>{{ visibleClasses.length }} 个班级</span>
      </div>
      <ElTable :data="visibleClasses" stripe>
        <ElTableColumn prop="gradeName" label="年级" min-width="100" />
        <ElTableColumn prop="className" label="班级" min-width="90" />
        <ElTableColumn prop="studentCount" label="学生数" min-width="90" />
        <ElTableColumn prop="teacherCount" label="任课教师" min-width="100" />
        <ElTableColumn prop="parentCount" label="对应家长" min-width="100" />
      </ElTable>
    </section>
  </div>
</template>

<style scoped>
.statistics-page {
  display: grid;
  gap: 20px;
}

.statistics-hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 188px;
  padding: 32px 38px;
  border-radius: 18px;
  color: #fff;
  background: #5d9fc8;
  box-shadow: 0 18px 40px rgba(28, 91, 128, 0.16);
}

.statistics-hero p {
  margin: 0 0 12px;
  color: #c5e9ff;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.16em;
}

.statistics-hero h2 {
  margin: 0;
  font-size: 30px;
}

.statistics-hero > div > span {
  display: block;
  margin-top: 12px;
  color: rgba(255, 255, 255, 0.72);
}

.hero-actions {
  display: flex;
  align-items: center;
  gap: 14px;
}

.ratio-badge {
  display: grid;
  min-width: 130px;
  padding: 17px 20px;
  border: 1px solid rgba(255, 255, 255, 0.22);
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.1);
  text-align: center;
  backdrop-filter: blur(10px);
}

.ratio-badge strong {
  font-size: 30px;
}

.ratio-badge span {
  margin-top: 3px;
  color: rgba(255, 255, 255, 0.72);
  font-size: 11px;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 14px;
}

.metric-grid article {
  padding: 20px;
  border: 1px solid #e7ecf4;
  border-radius: 14px;
  background: var(--app-card);
  box-shadow: 0 8px 22px rgba(22, 53, 97, 0.05);
}

.metric-grid span,
.metric-grid strong,
.metric-grid small {
  display: block;
}

.metric-grid span {
  color: #7e8b9f;
  font-size: 12px;
}

.metric-grid strong {
  margin: 7px 0;
  color: #1d5eb9;
  font-size: 28px;
}

.metric-grid small {
  color: #a0a9b7;
  font-size: 11px;
}

.metric-grid .accent-card {
  background: #d8edf7;
}

.accent-card strong {
  color: #2b8276;
}

.filter-panel {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 22px;
  border: 1px solid #e7ecf4;
  border-radius: 14px;
  background: var(--app-card);
}

.filter-panel h3,
.section-heading h3 {
  margin: 0;
  color: #20324e;
  font-size: 16px;
}

.filter-panel p,
.section-heading p {
  margin: 5px 0 0;
  color: #8a96a8;
  font-size: 12px;
}

.table-card {
  overflow: hidden;
  border: 1px solid #e7ecf4;
  border-radius: 15px;
  background: var(--app-card);
  box-shadow: 0 8px 24px rgba(22, 53, 97, 0.05);
}

.section-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 20px 22px;
  border-bottom: 1px solid #eef2f7;
}

.section-heading > span {
  color: #5273a5;
  font-size: 12px;
  font-weight: 600;
}

@media (max-width: 1360px) {
  .metric-grid {
    grid-template-columns: repeat(3, 1fr);
  }
}
</style>
