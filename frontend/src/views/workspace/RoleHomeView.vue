<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { useAuthStore } from '../../stores/auth'
import type { RoleCode } from '../../types/auth'

interface HomeEntry {
  title: string
  description: string
  path: string
  index: string
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const roleNames: Record<RoleCode, string> = {
  ADMIN: '学校管理员',
  TEACHER: '教师',
  STUDENT: '学生',
  PARENT: '家长',
}

const entriesByRole: Record<'STUDENT' | 'PARENT', HomeEntry[]> = {
  STUDENT: [
    {
      title: '我的作业',
      description: '查看待完成作业、提交附件并了解批改结果。',
      path: '/student/assignments',
      index: '01',
    },
    {
      title: '我的成绩',
      description: '查看历次考试和学科成绩趋势。',
      path: '/student/scores',
      index: '02',
    },
    {
      title: '我的请假',
      description: '提交请假申请并查看班主任审批结果。',
      path: '/student/leaves',
      index: '03',
    },
    {
      title: '成长档案',
      description: '查看学习表现、校园活动和荣誉记录。',
      path: '/student/growth-records',
      index: '04',
    },
  ],
  PARENT: [
    {
      title: '孩子作业',
      description: '了解孩子作业提交、截止时间和教师批改情况。',
      path: '/parent/assignments',
      index: '01',
    },
    {
      title: '孩子成绩',
      description: '查看孩子历次考试和学科成绩变化。',
      path: '/parent/scores',
      index: '02',
    },
    {
      title: '请假记录',
      description: '查看孩子请假申请和审批进度。',
      path: '/parent/leaves',
      index: '03',
    },
    {
      title: '家校互动',
      description: '与孩子所在班级教师保持沟通。',
      path: '/parent/messages',
      index: '04',
    },
  ],
}

const pageTitle = computed(() => route.meta.homeTitle ?? '工作台')
const roleName = computed(() =>
  auth.primaryRole ? roleNames[auth.primaryRole] : '',
)
const entries = computed(() => {
  if (auth.primaryRole === 'STUDENT' || auth.primaryRole === 'PARENT') {
    return entriesByRole[auth.primaryRole]
  }
  return []
})
</script>

<template>
  <div class="workspace">
    <section class="welcome-card">
      <div>
        <p>{{ pageTitle }} · {{ roleName }}</p>
        <h2>{{ auth.user?.realName }}，欢迎回来</h2>
        <span>从下方常用入口快速开始今天的校园协作。</span>
      </div>
      <div class="welcome-badge">
        <strong>{{ auth.user?.realName?.slice(0, 1) ?? '?' }}</strong>
        <span>{{ roleName }}</span>
      </div>
    </section>

    <section class="quick-grid">
      <button
        v-for="entry in entries"
        :key="entry.path"
        class="quick-card"
        type="button"
        @click="router.push(entry.path)"
      >
        <span class="quick-index">{{ entry.index }}</span>
        <strong>{{ entry.title }}</strong>
        <p>{{ entry.description }}</p>
        <span class="quick-link">进入模块 →</span>
      </button>
    </section>
  </div>
</template>

<style scoped>
.workspace {
  display: grid;
  gap: 22px;
}

.welcome-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 190px;
  padding: 34px 40px;
  overflow: hidden;
  border-radius: 18px;
  color: #fff;
  background: #5d9fc8;
  box-shadow: 0 20px 44px rgba(28, 91, 128, 0.16);
}

.welcome-card p {
  margin: 0 0 13px;
  color: #c7e2ff;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.1em;
}

.welcome-card h2 {
  margin: 0;
  font-size: 30px;
}

.welcome-card > div > span {
  display: block;
  margin-top: 13px;
  color: rgba(255, 255, 255, 0.72);
}

.welcome-badge {
  display: grid;
  min-width: 140px;
  padding: 18px 22px;
  border: 1px solid rgba(255, 255, 255, 0.2);
  border-radius: 15px;
  background: rgba(255, 255, 255, 0.1);
  text-align: center;
  backdrop-filter: blur(10px);
}

.welcome-badge strong {
  font-size: 34px;
}

.welcome-badge span {
  margin-top: 4px;
  color: rgba(255, 255, 255, 0.65);
  font-size: 11px;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 18px;
}

.quick-card {
  position: relative;
  min-height: 176px;
  padding: 26px 28px;
  overflow: hidden;
  border: 1px solid #e7ecf4;
  border-radius: 16px;
  color: inherit;
  background: var(--app-card);
  box-shadow: 0 8px 24px rgba(22, 53, 97, 0.05);
  cursor: pointer;
  text-align: left;
  transition:
    transform 180ms ease,
    box-shadow 180ms ease;
}

.quick-card:hover {
  transform: translateY(-3px);
  box-shadow: 0 14px 30px rgba(22, 73, 143, 0.12);
}

.quick-index {
  position: absolute;
  top: 20px;
  right: 24px;
  color: #dce6f3;
  font-size: 27px;
  font-weight: 800;
}

.quick-card strong {
  color: #1b2e4c;
  font-size: 20px;
}

.quick-card p {
  max-width: 78%;
  margin: 14px 0 22px;
  color: #7c889b;
  font-size: 13px;
  line-height: 1.75;
}

.quick-link {
  color: #2e70c9;
  font-size: 13px;
  font-weight: 600;
}

@media (max-width: 1180px) {
  .quick-grid {
    grid-template-columns: 1fr;
  }
}
</style>
