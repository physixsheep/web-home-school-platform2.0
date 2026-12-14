<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { BarChart, PieChart } from 'echarts/charts'
import {
  GridComponent,
  LegendComponent,
  TooltipComponent,
} from 'echarts/components'
import { init, use, type ECharts, type EChartsCoreOption } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'

import type {
  ClassStatistics,
  GradeStatistics,
  StatisticsChartItem,
} from '../../types/statistics'

use([
  BarChart,
  PieChart,
  GridComponent,
  LegendComponent,
  TooltipComponent,
  CanvasRenderer,
])

const props = defineProps<{
  grades: GradeStatistics[]
  classes: ClassStatistics[]
  genderDistribution: StatisticsChartItem[]
  selectedGradeName: string
}>()

const studentElement = ref<HTMLDivElement>()
const genderElement = ref<HTMLDivElement>()
const teacherElement = ref<HTMLDivElement>()
const classElement = ref<HTMLDivElement>()

let studentChart: ECharts | null = null
let genderChart: ECharts | null = null
let teacherChart: ECharts | null = null
let classChart: ECharts | null = null

const axis = {
  axisLine: { lineStyle: { color: '#dce4ef' } },
  axisTick: { show: false },
  axisLabel: { color: '#7c899c', fontSize: 11 },
  splitLine: { lineStyle: { color: '#edf2f8' } },
}

function barOption(
  names: string[],
  values: number[],
  seriesName: string,
  color: string,
): EChartsCoreOption {
  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
    },
    grid: { top: 26, left: 48, right: 20, bottom: 42 },
    xAxis: {
      type: 'category',
      data: names,
      ...axis,
      axisLabel: {
        color: '#7c899c',
        fontSize: 11,
        interval: 0,
        rotate: names.length > 6 ? 28 : 0,
      },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      ...axis,
    },
    series: [
      {
        name: seriesName,
        type: 'bar',
        barMaxWidth: 34,
        data: values,
        itemStyle: {
          color,
          borderRadius: [7, 7, 2, 2],
        },
      },
    ],
  }
}

function renderCharts() {
  studentChart?.setOption(
    barOption(
      props.grades.map((item) => item.gradeName),
      props.grades.map((item) => item.studentCount),
      '学生人数',
      '#4b8cb5',
    ),
    true,
  )

  teacherChart?.setOption(
    barOption(
      props.grades.map((item) => item.gradeName),
      props.grades.map((item) => item.teacherCount),
      '教师人数',
      '#78acd0',
    ),
    true,
  )

  genderChart?.setOption(
    {
      tooltip: { trigger: 'item', formatter: '{b}<br/>{c}人（{d}%）' },
      legend: {
        bottom: 0,
        textStyle: { color: '#6e7c91' },
      },
      series: [
        {
          name: '学生性别',
          type: 'pie',
          radius: ['45%', '70%'],
          center: ['50%', '43%'],
          avoidLabelOverlap: true,
          data: props.genderDistribution,
          label: {
            color: '#53627a',
            formatter: '{b}\n{c}人',
          },
          itemStyle: {
            borderColor: '#e3f3fa',
            borderWidth: 3,
            borderRadius: 5,
          },
          color: ['#4b8cb5', '#7eb8d8', '#b8ddec'],
        },
      ],
    } as EChartsCoreOption,
    true,
  )

  const visibleClasses =
    props.selectedGradeName === 'ALL'
      ? props.classes
      : props.classes.filter(
          (item) => item.gradeName === props.selectedGradeName,
        )

  classChart?.setOption(
    barOption(
      visibleClasses.map((item) => item.gradeName + item.className),
      visibleClasses.map((item) => item.studentCount),
      '班级学生人数',
      '#69a9cd',
    ),
    true,
  )
}

function resize() {
  studentChart?.resize()
  genderChart?.resize()
  teacherChart?.resize()
  classChart?.resize()
}

watch(
  () => [
    props.grades,
    props.classes,
    props.genderDistribution,
    props.selectedGradeName,
  ],
  async () => {
    await nextTick()
    renderCharts()
  },
  { deep: true },
)

onMounted(() => {
  if (
    studentElement.value &&
    genderElement.value &&
    teacherElement.value &&
    classElement.value
  ) {
    studentChart = init(studentElement.value)
    genderChart = init(genderElement.value)
    teacherChart = init(teacherElement.value)
    classChart = init(classElement.value)
    renderCharts()
    window.addEventListener('resize', resize)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  studentChart?.dispose()
  genderChart?.dispose()
  teacherChart?.dispose()
  classChart?.dispose()
})
</script>

<template>
  <div class="statistics-charts">
    <article class="chart-card">
      <div class="chart-heading">
        <div>
          <h3>各年级学生人数</h3>
          <p>当前在读学生按年级汇总</p>
        </div>
        <span class="chart-tag">学生规模</span>
      </div>
      <div ref="studentElement" class="chart-canvas" />
    </article>

    <article class="chart-card">
      <div class="chart-heading">
        <div>
          <h3>学生性别构成</h3>
          <p>基于学生档案中的性别字段</p>
        </div>
        <span class="chart-tag mint">学生画像</span>
      </div>
      <div ref="genderElement" class="chart-canvas" />
    </article>

    <article class="chart-card">
      <div class="chart-heading">
        <div>
          <h3>各年级教师人数</h3>
          <p>统计参与该年级班级教学的教师</p>
        </div>
        <span class="chart-tag teal">师资配置</span>
      </div>
      <div ref="teacherElement" class="chart-canvas" />
    </article>

    <article class="chart-card">
      <div class="chart-heading">
        <div>
          <h3>
            {{
              selectedGradeName === 'ALL'
                ? '各班级学生人数'
                : selectedGradeName + '各班学生人数'
            }}
          </h3>
          <p>可用于核对每个班级的学生规模</p>
        </div>
        <span class="chart-tag purple">班级规模</span>
      </div>
      <div ref="classElement" class="chart-canvas" />
    </article>
  </div>
</template>

<style scoped>
.statistics-charts {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
}

.chart-card {
  min-width: 0;
  padding: 22px 24px;
  border: 1px solid #e7ecf4;
  border-radius: 16px;
  background: var(--app-card);
  box-shadow: 0 8px 24px rgba(22, 53, 97, 0.05);
}

.chart-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
}

.chart-heading h3 {
  margin: 0;
  color: #20324e;
  font-size: 16px;
}

.chart-heading p {
  margin: 6px 0 0;
  color: #8a96a8;
  font-size: 12px;
}

.chart-tag {
  flex: none;
  padding: 5px 10px;
  border-radius: 999px;
  color: #2f68bd;
  background: #d6eaf5;
  font-size: 11px;
  font-weight: 600;
}

.chart-tag.mint {
  color: #247fa9;
  background: #cfe8f5;
}

.chart-tag.teal {
  color: #247fa9;
  background: #cfe8f5;
}

.chart-tag.purple {
  color: #247fa9;
  background: #cfe8f5;
}

.chart-canvas {
  height: 300px;
  margin-top: 10px;
}

@media (max-width: 1280px) {
  .statistics-charts {
    grid-template-columns: 1fr;
  }
}
</style>
