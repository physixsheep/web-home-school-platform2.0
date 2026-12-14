<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'

import { assignmentApi } from '../../api/assignment'
import { interactionApi } from '../../api/interaction'
import { useAuthStore } from '../../stores/auth'
import type { EntityOption } from '../../types/organization'
import type { MessageDetail, MessageRow } from '../../types/interaction'

const auth = useAuthStore()
const isParent = computed(() => auth.primaryRole === 'PARENT')
const rows = ref<MessageRow[]>([])
const total = ref(0)
const loading = ref(false)
const sending = ref(false)
const children = ref<{ id: number; label: string; secondary?: string }[]>([])
const selectedStudentId = ref<number>()
const teachers = ref<EntityOption[]>([])
const query = reactive({
  keyword: '',
  status: '',
  page: 1,
  size: 10,
})
const composeVisible = ref(false)
const composeFormRef = ref<FormInstance>()
const composeForm = reactive({
  teacherId: undefined as number | undefined,
  subject: '',
  content: '',
})
const composeRules: FormRules<typeof composeForm> = {
  teacherId: [{ required: true, message: '请选择接收教师', trigger: 'change' }],
  subject: [{ required: true, message: '请输入留言主题', trigger: 'blur' }],
  content: [{ required: true, message: '请输入留言内容', trigger: 'blur' }],
}
const detailVisible = ref(false)
const detail = ref<MessageDetail | null>(null)
const replyContent = ref('')
const threadElement = ref<HTMLDivElement>()

const statusMap: Record<
  string,
  { label: string; type: 'info' | 'success' | 'warning' | 'danger' }
> = {
  UNREAD: { label: '未读', type: 'warning' },
  READ: { label: '已读', type: 'info' },
  REPLIED: { label: '已回复', type: 'success' },
  CLOSED: { label: '已关闭', type: 'danger' },
}

async function loadOptions() {
  if (isParent.value) {
    const options = await assignmentApi.options()
    children.value = options.children
    selectedStudentId.value = options.children[0]?.id
  }
  await loadTeachers()
}

async function loadTeachers() {
  if (isParent.value && !selectedStudentId.value) {
    teachers.value = []
    return
  }
  teachers.value = await interactionApi.teacherOptions(
    isParent.value ? selectedStudentId.value : undefined,
  )
}

async function loadData() {
  loading.value = true
  try {
    const result = await interactionApi.mine({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      status: query.status || undefined,
    })
    rows.value = result.records
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  void loadData()
}

async function onChildChange() {
  await loadTeachers()
  search()
}

function openCompose() {
  composeForm.teacherId = teachers.value[0]?.id
  composeForm.subject = ''
  composeForm.content = ''
  composeVisible.value = true
}

async function submitMessage() {
  const valid = await composeFormRef.value?.validate().catch(() => false)
  if (!valid || !composeForm.teacherId) {
    return
  }
  if (isParent.value && !selectedStudentId.value) {
    ElMessage.warning('请先选择孩子')
    return
  }
  sending.value = true
  try {
    await interactionApi.create({
      studentId: isParent.value ? selectedStudentId.value! : 0,
      teacherId: composeForm.teacherId,
      subject: composeForm.subject,
      content: composeForm.content,
    })
    composeVisible.value = false
    ElMessage.success('留言已发送')
    await loadData()
  } finally {
    sending.value = false
  }
}

async function openDetail(row: MessageRow) {
  detail.value = await interactionApi.detail(row.id)
  replyContent.value = ''
  detailVisible.value = true
  await nextTick()
  if (threadElement.value) {
    threadElement.value.scrollTop = threadElement.value.scrollHeight
  }
}

async function sendReply() {
  if (!detail.value || !replyContent.value.trim()) {
    return
  }
  sending.value = true
  try {
    await interactionApi.reply(detail.value.message.id, replyContent.value)
    replyContent.value = ''
    detail.value = await interactionApi.detail(detail.value.message.id)
    await loadData()
    await nextTick()
    if (threadElement.value) {
      threadElement.value.scrollTop = threadElement.value.scrollHeight
    }
  } finally {
    sending.value = false
  }
}

function formatDate(value?: string) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '—'
}

onMounted(async () => {
  await loadOptions()
  await loadData()
})
</script>

<template>
  <section class="management-page">
    <header class="page-heading">
      <div>
        <h2>家校留言</h2>
        <p>向孩子当前班级的教师发送留言，并查看教师回复。</p>
      </div>
      <div class="heading-actions">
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
        <ElButton type="primary" @click="openCompose">发起留言</ElButton>
      </div>
    </header>

    <ElEmpty
      v-if="isParent && children.length === 0"
      description="当前账号尚未绑定学生"
    />

    <div v-else class="data-card">
      <div class="filter-bar">
        <ElInput
          v-model="query.keyword"
          clearable
          placeholder="留言主题或内容"
          @keyup.enter="search"
        />
        <ElSelect v-model="query.status" clearable placeholder="全部状态">
          <ElOption label="未读" value="UNREAD" />
          <ElOption label="已读" value="READ" />
          <ElOption label="已回复" value="REPLIED" />
          <ElOption label="已关闭" value="CLOSED" />
        </ElSelect>
        <ElButton type="primary" @click="search">查询</ElButton>
        <ElButton @click="query.keyword = ''; query.status = ''; search()">重置</ElButton>
      </div>

      <div v-loading="loading" class="message-list">
        <article
          v-for="row in rows"
          :key="row.id"
          class="message-row"
          @click="openDetail(row)"
        >
          <div class="teacher-avatar">{{ row.receiverName.slice(0, 1) }}</div>
          <div class="message-main">
            <div class="message-head">
              <strong>{{ row.subject }}</strong>
              <span>{{ formatDate(row.lastReplyAt || row.createdAt) }}</span>
            </div>
            <p>{{ row.lastReplyPreview || row.content }}</p>
            <div class="message-meta">
              <span>教师：{{ row.receiverName }}</span>
              <span>{{ row.replyCount }} 条回复</span>
            </div>
          </div>
          <ElTag :type="statusMap[row.status]?.type || 'info'" effect="light">
            {{ statusMap[row.status]?.label }}
          </ElTag>
        </article>
        <ElEmpty v-if="!loading && rows.length === 0" description="暂无留言记录" />
      </div>

      <div class="pagination-row">
        <ElPagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :page-sizes="[10, 20, 50]"
          :total="total"
          layout="total, sizes, prev, pager, next"
          @current-change="loadData"
          @size-change="search"
        />
      </div>
    </div>

    <ElDialog v-model="composeVisible" title="发起家校留言" width="620px">
      <ElForm ref="composeFormRef" :model="composeForm" :rules="composeRules" label-width="90px">
        <ElFormItem label="接收教师" prop="teacherId">
          <ElSelect
            v-model="composeForm.teacherId"
            filterable
            placeholder="选择本班教师"
            style="width: 100%"
          >
            <ElOption
              v-for="teacher in teachers"
              :key="teacher.id"
              :label="`${teacher.label}（${teacher.secondary || ''}）`"
              :value="teacher.id"
            />
          </ElSelect>
        </ElFormItem>
        <ElFormItem label="主题" prop="subject">
          <ElInput v-model="composeForm.subject" maxlength="200" />
        </ElFormItem>
        <ElFormItem label="留言内容" prop="content">
          <ElInput
            v-model="composeForm.content"
            maxlength="10000"
            :rows="7"
            show-word-limit
            type="textarea"
          />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <div class="dialog-footer">
          <ElButton @click="composeVisible = false">取消</ElButton>
          <ElButton :loading="sending" type="primary" @click="submitMessage">发送留言</ElButton>
        </div>
      </template>
    </ElDialog>

    <ElDrawer v-model="detailVisible" size="680px" :with-header="false">
      <template v-if="detail">
        <div class="thread-heading">
          <div>
            <h2>{{ detail.message.subject }}</h2>
            <p>
              {{ detail.message.studentName }} · {{ detail.message.receiverName }} ·
              {{ formatDate(detail.message.createdAt) }}
            </p>
          </div>
          <ElTag :type="statusMap[detail.message.status]?.type || 'info'" effect="light">
            {{ statusMap[detail.message.status]?.label }}
          </ElTag>
        </div>
        <div ref="threadElement" class="thread">
          <div class="bubble initiator">
            <span>{{ detail.message.senderName }}</span>
            <p>{{ detail.message.content }}</p>
            <small>{{ formatDate(detail.message.createdAt) }}</small>
          </div>
          <div
            v-for="reply in detail.replies"
            :key="reply.id"
            class="bubble"
            :class="{ teacher: reply.replierRole === 'TEACHER' }"
          >
            <span>{{ reply.replierName }}</span>
            <p>{{ reply.content }}</p>
            <small>{{ formatDate(reply.createdAt) }}</small>
          </div>
        </div>
        <div v-if="detail.message.status !== 'CLOSED'" class="reply-box">
          <ElInput
            v-model="replyContent"
            maxlength="10000"
            :rows="3"
            placeholder="继续回复..."
            type="textarea"
          />
          <ElButton :loading="sending" type="primary" @click="sendReply">发送回复</ElButton>
        </div>
        <ElAlert
          v-else
          :closable="false"
          title="该留言会话已由教师关闭"
          type="info"
        />
      </template>
    </ElDrawer>
  </section>
</template>

<style scoped>
.heading-actions {
  display: flex;
  gap: 12px;
}

.message-list {
  min-height: 240px;
  padding: 8px 22px;
}

.message-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 20px 8px;
  border-bottom: 1px solid #eef2f7;
  cursor: pointer;
}

.message-row:hover {
  background: #dceef8;
}

.teacher-avatar {
  display: grid;
  width: 42px;
  height: 42px;
  flex: 0 0 auto;
  place-items: center;
  border-radius: 12px;
  color: #fff;
  background: #55bde7;
  font-weight: 700;
}

.message-main {
  min-width: 0;
  flex: 1;
}

.message-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.message-head strong {
  color: #20324e;
  font-size: 16px;
}

.message-head span,
.message-meta {
  color: #8a96a8;
  font-size: 11px;
}

.message-main p {
  overflow: hidden;
  margin: 7px 0;
  color: #748196;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.message-meta {
  display: flex;
  gap: 16px;
}

.thread-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  padding-bottom: 20px;
  border-bottom: 1px solid #edf1f7;
}

.thread-heading h2 {
  margin: 0 0 8px;
  color: #172844;
  font-size: 24px;
}

.thread-heading p {
  margin: 0;
  color: #8a96a8;
  font-size: 12px;
}

.thread {
  display: flex;
  max-height: 430px;
  flex-direction: column;
  gap: 14px;
  overflow-y: auto;
  padding: 22px 4px;
}

.bubble {
  align-self: flex-start;
  max-width: 78%;
  padding: 12px 15px;
  border-radius: 4px 14px 14px;
  color: #33445e;
  background: #d9edf7;
}

.bubble.initiator {
  align-self: flex-end;
  border-radius: 14px 4px 14px 14px;
  color: #fff;
  background: #4fb9e5;
}

.bubble.teacher {
  align-self: flex-end;
  border-radius: 14px 4px 14px 14px;
  color: #fff;
  background: #4fb9e5;
}

.bubble span,
.bubble small {
  font-size: 11px;
  opacity: 0.66;
}

.bubble p {
  margin: 7px 0;
  font-size: 14px;
  line-height: 1.75;
  white-space: pre-wrap;
}

.reply-box {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 12px;
  align-items: end;
  padding-top: 18px;
  border-top: 1px solid #edf1f7;
}
</style>

