<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import { useAuthStore } from '../stores/auth'
import type { RoleCode } from '../types/auth'
import type { UserNotification } from '../types/notification'
import { notificationApi } from '../api/notification'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const roleNames: Record<RoleCode, string> = {
  ADMIN: '学校管理员',
  TEACHER: '教师',
  STUDENT: '学生',
  PARENT: '家长',
}

const currentRole = computed(() => auth.primaryRole)
const currentRoleName = computed(() =>
  currentRole.value ? roleNames[currentRole.value] : '未分配角色',
)
const pageTitle = computed(() => route.meta.homeTitle ?? '工作台')
const menuItems = computed(() => auth.user?.menus ?? [])
const unreadCount = ref(0)
const notificationVisible = ref(false)
const notificationLoading = ref(false)
const notifications = ref<UserNotification[]>([])
const notificationTotal = ref(0)
const notificationPage = ref(1)
let notificationTimer: number | undefined

async function loadUnreadCount() {
  if (!auth.token || auth.user?.mustChangePassword) {
    unreadCount.value = 0
    return
  }
  try {
    unreadCount.value = await notificationApi.unreadCount()
  } catch {
    // Authentication errors are handled by the shared HTTP interceptor.
  }
}

async function loadNotifications() {
  notificationLoading.value = true
  try {
    const result = await notificationApi.mine(notificationPage.value, 10)
    notifications.value = result.records
    notificationTotal.value = result.total
  } finally {
    notificationLoading.value = false
  }
}

async function openNotifications() {
  notificationVisible.value = true
  notificationPage.value = 1
  await loadNotifications()
}

async function readNotification(item: UserNotification) {
  if (item.isRead === 0) {
    await notificationApi.markRead(item.id)
    item.isRead = 1
    unreadCount.value = Math.max(0, unreadCount.value - 1)
  }
}

async function markAllNotificationsRead() {
  await notificationApi.markAllRead()
  notifications.value.forEach((item) => {
    item.isRead = 1
  })
  unreadCount.value = 0
  ElMessage.success('全部消息已标记为已读')
}

function formatNotificationTime(value: string) {
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}

async function logout() {
  try {
    await ElMessageBox.confirm('确定要退出登录吗？退出后需要重新登录。', '退出登录', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }

  try {
    await auth.logout()
    ElMessage.success('已安全退出')
  } finally {
    await router.replace('/login')
  }
}

onMounted(() => {
  void loadUnreadCount()
  notificationTimer = window.setInterval(loadUnreadCount, 30000)
})

onBeforeUnmount(() => {
  if (notificationTimer) {
    window.clearInterval(notificationTimer)
  }
})
</script>

<template>
  <ElContainer class="app-shell">
    <ElAside class="sidebar" width="244px">
      <div class="logo">
        <div class="logo-mark">HS</div>
        <div>
          <strong>家校协同平台</strong>
          <span>智慧互通 · 成长共育</span>
        </div>
      </div>

      <div class="role-card">
        <span class="role-label">当前身份</span>
        <strong>{{ currentRoleName }}</strong>
      </div>

      <ElMenu
        :default-active="route.path"
        background-color="transparent"
        router
        text-color="#174861"
        active-text-color="#f4fbff"
      >
        <ElMenuItem v-for="item in menuItems" :key="item.path" :index="item.path">
          <span class="menu-dot" />
          {{ item.label }}
        </ElMenuItem>
      </ElMenu>

      <div class="sidebar-footer">
        <span>平台版本</span>
        <strong>v1.0 · Integration</strong>
      </div>
    </ElAside>

    <ElContainer>
      <ElHeader class="topbar">
        <div>
          <p class="breadcrumb">家校协同 / {{ currentRoleName }}</p>
          <h1>{{ pageTitle }}</h1>
        </div>
        <div class="user-area">
          <ElBadge :hidden="unreadCount === 0" :max="99" :value="unreadCount">
            <ElButton class="notification-button" plain @click="openNotifications">
              消息
            </ElButton>
          </ElBadge>
          <div class="user-avatar">
            {{ auth.user?.realName?.slice(0, 1) ?? '?' }}
          </div>
          <div class="user-meta">
            <strong>{{ auth.user?.realName }}</strong>
            <span>{{ currentRoleName }}</span>
          </div>
          <ElButton plain @click="logout">退出登录</ElButton>
        </div>
      </ElHeader>

      <ElMain class="main-content">
        <RouterView />
      </ElMain>
    </ElContainer>
  </ElContainer>

  <ElDrawer v-model="notificationVisible" title="站内消息" size="460px">
    <div class="notification-toolbar">
      <span>未读 {{ unreadCount }} 条</span>
      <ElButton
        :disabled="unreadCount === 0"
        link
        type="primary"
        @click="markAllNotificationsRead"
      >
        全部标记已读
      </ElButton>
    </div>
    <div v-loading="notificationLoading" class="notification-list">
      <button
        v-for="item in notifications"
        :key="item.id"
        class="notification-item"
        :class="{ unread: item.isRead === 0 }"
        type="button"
        @click="readNotification(item)"
      >
        <span class="notification-dot" />
        <span class="notification-body">
          <strong>{{ item.title }}</strong>
          <span>{{ item.content }}</span>
          <small>{{ formatNotificationTime(item.createdAt) }}</small>
        </span>
      </button>
      <ElEmpty v-if="!notificationLoading && notifications.length === 0" description="暂无站内消息" />
    </div>
    <div v-if="notificationTotal > 10" class="notification-pagination">
      <ElPagination
        v-model:current-page="notificationPage"
        :page-size="10"
        :total="notificationTotal"
        layout="prev, pager, next"
        small
        @current-change="loadNotifications"
      />
    </div>
  </ElDrawer>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
}

.sidebar {
  position: relative;
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  overflow-x: hidden;
  overflow-y: auto;
  border-right: 1px solid #9ecce4;
  color: #103f5f;
  background: #68b0de;
}

.sidebar::after {
  position: absolute;
  right: -150px;
  bottom: -170px;
  width: 340px;
  height: 340px;
  border: 1px solid rgba(65, 152, 190, 0.14);
  border-radius: 50%;
  content: "";
}

.logo {
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 30px 24px 26px;
}

.logo-mark {
  display: grid;
  width: 42px;
  height: 42px;
  place-items: center;
  border-radius: 12px;
  color: #14577f;
  background: #e7f5fc;
  box-shadow: 0 6px 16px rgba(72, 159, 196, 0.16);
  font-size: 14px;
  font-weight: 800;
}

.logo strong,
.logo span {
  display: block;
}

.logo strong {
  color: #0d4263;
  font-size: 16px;
}

.logo span {
  margin-top: 5px;
  color: #557b90;
  font-size: 11px;
  letter-spacing: 0.04em;
}

.role-card {
  display: flex;
  justify-content: space-between;
  margin: 4px 18px 24px;
  padding: 13px 15px;
  border: 1px solid #9fcde4;
  border-radius: 10px;
  background: #e5f4fb;
  font-size: 12px;
}

.role-label {
  color: #587d91;
}

:deep(.el-menu-item) {
  height: 48px;
  margin: 6px 12px;
  border-radius: 9px;
  font-size: 14px;
}

:deep(.el-menu-item:hover) {
  background: #dff1fa;
  color: #0f4a70;
}

:deep(.el-menu-item.is-active) {
  background: #4b8cb5;
  box-shadow: 0 8px 20px rgba(28, 91, 128, 0.22);
}

.menu-dot {
  width: 7px;
  height: 7px;
  margin-right: 12px;
  border: 2px solid currentColor;
  border-radius: 50%;
}

.sidebar-footer {
  position: relative;
  z-index: 1;
  display: flex;
  justify-content: space-between;
  margin-top: auto;
  padding: 20px 24px;
  color: #345d75;
  font-size: 11px;
}

.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 92px;
  padding: 0 34px;
  border-bottom: 1px solid #b6d8e9;
  background: #e4f4fb;
}

.breadcrumb {
  margin: 0 0 5px;
  color: #5b7f93;
  font-size: 12px;
}

.topbar h1 {
  margin: 0;
  color: #0f4262;
  font-size: 24px;
}

.user-area {
  display: flex;
  align-items: center;
  gap: 12px;
}

.notification-button {
  margin-right: 4px;
}

.notification-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
  color: #65788d;
  font-size: 13px;
}

.notification-list {
  display: grid;
  gap: 10px;
  min-height: 180px;
}

.notification-item {
  display: flex;
  gap: 12px;
  width: 100%;
  padding: 14px;
  border: 1px solid #dce8f1;
  border-radius: 12px;
  color: inherit;
  background: #f5fafd;
  cursor: pointer;
  text-align: left;
}

.notification-item.unread {
  border-color: #9ecae2;
  background: #e7f4fb;
}

.notification-dot {
  flex: 0 0 auto;
  width: 8px;
  height: 8px;
  margin-top: 6px;
  border-radius: 50%;
  background: #b6c4d2;
}

.notification-item.unread .notification-dot {
  background: #3e8cbd;
  box-shadow: 0 0 0 4px rgba(62, 140, 189, 0.13);
}

.notification-body {
  display: grid;
  min-width: 0;
  flex: 1;
  gap: 6px;
}

.notification-body strong {
  color: #1d4059;
  font-size: 14px;
}

.notification-body span {
  overflow: hidden;
  color: #63788d;
  font-size: 12px;
  line-height: 1.6;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.notification-body small {
  color: #95a3b3;
  font-size: 11px;
}

.notification-pagination {
  display: flex;
  justify-content: center;
  margin-top: 18px;
}

.user-avatar {
  display: grid;
  width: 38px;
  height: 38px;
  place-items: center;
  border-radius: 11px;
  color: #fff;
  background: #4b8cb5;
  font-weight: 700;
}

.user-meta {
  min-width: 88px;
}

.user-meta strong,
.user-meta span {
  display: block;
}

.user-meta strong {
  color: #164b69;
  font-size: 13px;
}

.user-meta span {
  margin-top: 3px;
  color: #648397;
  font-size: 11px;
}

.main-content {
  padding: 30px 34px 42px;
  background: #d9edf7;
}
</style>

