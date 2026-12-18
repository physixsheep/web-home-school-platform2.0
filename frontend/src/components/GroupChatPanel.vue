<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage, type UploadRequestOptions } from 'element-plus'

import { fileApi } from '../api/file'
import { interactionApi } from '../api/interaction'
import { useAuthStore } from '../stores/auth'
import type {
  GroupChat,
  GroupConversation,
} from '../types/interaction'
import type { FileAttachmentInfo } from '../types/notice'
import MessageAttachmentList from './MessageAttachmentList.vue'

const auth = useAuthStore()
const groups = ref<GroupConversation[]>([])
const selectedClassId = ref<number>()
const chat = ref<GroupChat | null>(null)
const loading = ref(false)
const sending = ref(false)
const uploading = ref(false)
const content = ref('')
const pendingAttachments = ref<FileAttachmentInfo[]>([])
const threadRef = ref<HTMLDivElement>()

const canSend = computed(() => auth.primaryRole !== 'ADMIN')
const selectedGroup = computed(() =>
  groups.value.find((item) => item.classId === selectedClassId.value),
)

async function loadGroups() {
  groups.value = await interactionApi.groupConversations()
  if (!groups.value.some((item) => item.classId === selectedClassId.value)) {
    selectedClassId.value = groups.value[0]?.classId
  }
  if (selectedClassId.value) {
    await loadChat()
  } else {
    chat.value = null
  }
}

async function loadChat() {
  if (!selectedClassId.value) {
    chat.value = null
    return
  }
  loading.value = true
  try {
    chat.value = await interactionApi.groupChat(selectedClassId.value)
    await scrollToBottom()
  } finally {
    loading.value = false
  }
}

async function onGroupChange() {
  await loadChat()
}

async function handleUpload(request: UploadRequestOptions) {
  if (pendingAttachments.value.length >= 10) {
    ElMessage.warning('每条消息最多上传 10 个图片或文件')
    return
  }
  uploading.value = true
  try {
    const uploaded = await fileApi.upload(request.file)
    pendingAttachments.value.push(uploaded)
    request.onSuccess(uploaded)
  } catch {
    // The HTTP interceptor displays the request error.
  } finally {
    uploading.value = false
  }
}

async function removePending(attachment: FileAttachmentInfo) {
  try {
    await fileApi.deleteTemp(attachment.id)
  } catch {
    // Temporary attachments may already have been cleaned up.
  }
  pendingAttachments.value = pendingAttachments.value.filter(
    (item) => item.id !== attachment.id,
  )
}

async function send() {
  if (!selectedClassId.value || !canSend.value) {
    return
  }
  if (!content.value.trim() && pendingAttachments.value.length === 0) {
    ElMessage.warning('请输入消息或选择图片、文件')
    return
  }
  sending.value = true
  try {
    await interactionApi.sendGroupMessage(selectedClassId.value, {
      content: content.value.trim() || undefined,
      attachmentIds: pendingAttachments.value.map((item) => item.id),
    })
    content.value = ''
    pendingAttachments.value = []
    ElMessage.success('群聊消息已发送')
    await Promise.all([loadChat(), loadGroupsOnly()])
  } finally {
    sending.value = false
  }
}

async function loadGroupsOnly() {
  groups.value = await interactionApi.groupConversations()
}

async function scrollToBottom() {
  await nextTick()
  if (threadRef.value) {
    threadRef.value.scrollTop = threadRef.value.scrollHeight
  }
}

function formatDate(value?: string) {
  return value
    ? new Date(value).toLocaleString('zh-CN', { hour12: false })
    : '—'
}

function roleLabel(role: string) {
  return role === 'TEACHER' ? '教师' : role === 'PARENT' ? '家长' : '学生'
}

onMounted(loadGroups)

onBeforeUnmount(() => {
  for (const attachment of pendingAttachments.value) {
    void fileApi.deleteTemp(attachment.id).catch(() => undefined)
  }
})
</script>

<template>
  <div v-loading="loading" class="group-chat-shell">
    <ElEmpty v-if="groups.length === 0" description="当前账号没有可访问的班级群聊" />
    <template v-else>
      <aside class="group-list">
        <button
          v-for="group in groups"
          :key="group.classId"
          type="button"
          :class="{ active: group.classId === selectedClassId }"
          @click="selectedClassId = group.classId; onGroupChange()"
        >
          <strong>{{ group.gradeName }}{{ group.className }}</strong>
          <span>{{ formatDate(group.lastMessageAt) }}</span>
          <p>{{ group.lastMessagePreview || '暂无群聊消息' }}</p>
        </button>
      </aside>

      <section v-if="chat" class="group-conversation">
        <header class="group-heading">
          <div>
            <h3>{{ chat.conversation.gradeName }}{{ chat.conversation.className }} · 班级群聊</h3>
            <p>班主任、任课教师、本班学生及绑定家长可见。</p>
          </div>
          <ElButton plain @click="loadChat">刷新消息</ElButton>
        </header>

        <div ref="threadRef" class="group-thread">
          <ElEmpty v-if="chat.messages.length === 0" description="还没有群聊消息" />
          <div
            v-for="message in chat.messages"
            :key="message.id"
            class="group-bubble"
            :class="{ mine: message.senderUserId === auth.user?.id }"
          >
            <div class="sender-line">
              <strong>{{ message.senderName }}</strong>
              <ElTag size="small" effect="plain">
                {{ roleLabel(message.senderRole) }}
              </ElTag>
            </div>
            <p v-if="message.content">{{ message.content }}</p>
            <MessageAttachmentList :attachments="message.attachments" />
            <small>{{ formatDate(message.createdAt) }}</small>
          </div>
        </div>

        <div v-if="canSend" class="group-composer">
          <ElInput
            v-model="content"
            maxlength="10000"
            :rows="3"
            resize="none"
            placeholder="输入群聊消息..."
            type="textarea"
          />
          <div class="composer-tools">
            <div class="upload-actions">
              <ElUpload
                accept=".jpg,.jpeg,.png,.gif,.webp"
                :disabled="uploading"
                :http-request="handleUpload"
                :show-file-list="false"
              >
                <ElButton :loading="uploading" plain>上传图片</ElButton>
              </ElUpload>
              <ElUpload
                accept=".pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.txt"
                :disabled="uploading"
                :http-request="handleUpload"
                :show-file-list="false"
              >
                <ElButton :loading="uploading" plain>上传文件</ElButton>
              </ElUpload>
            </div>
            <ElButton :loading="sending" type="primary" @click="send">发送</ElButton>
          </div>
          <div v-if="pendingAttachments.length" class="pending-list">
            <ElTag
              v-for="attachment in pendingAttachments"
              :key="attachment.id"
              closable
              type="info"
              @close="removePending(attachment)"
            >
              {{ attachment.originalName }}
            </ElTag>
          </div>
        </div>
        <ElAlert
          v-else
          :closable="false"
          title="管理员群聊视图为只读审计模式"
          type="info"
        />
      </section>
    </template>
  </div>
</template>

<style scoped>
.group-chat-shell {
  display: grid;
  min-height: 620px;
  grid-template-columns: 230px minmax(0, 1fr);
  overflow: hidden;
  border: 1px solid #e1eaf3;
  border-radius: 16px;
  background: var(--app-card);
}

.group-list {
  overflow-y: auto;
  border-right: 1px solid #e4ebf3;
  background: #f3f8fc;
}

.group-list button {
  display: grid;
  width: 100%;
  gap: 5px;
  padding: 16px;
  border: 0;
  border-bottom: 1px solid #e2eaf2;
  color: #50637a;
  background: transparent;
  cursor: pointer;
  text-align: left;
}

.group-list button.active {
  color: #fff;
  background: #4e94be;
}

.group-list strong {
  font-size: 14px;
}

.group-list span,
.group-list p {
  margin: 0;
  overflow: hidden;
  font-size: 11px;
  opacity: 0.72;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.group-conversation {
  display: grid;
  min-width: 0;
  grid-template-rows: auto minmax(0, 1fr) auto;
}

.group-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 18px 20px;
  border-bottom: 1px solid #e5ecf3;
}

.group-heading h3 {
  margin: 0;
  color: #20324e;
  font-size: 17px;
}

.group-heading p {
  margin: 5px 0 0;
  color: #8a96a8;
  font-size: 12px;
}

.group-thread {
  display: flex;
  max-height: 520px;
  flex-direction: column;
  gap: 14px;
  overflow-y: auto;
  padding: 22px;
}

.group-bubble {
  align-self: flex-start;
  max-width: 78%;
  padding: 11px 14px;
  border-radius: 5px 14px 14px;
  color: #33445e;
  background: #dceef5;
}

.group-bubble.mine {
  align-self: flex-end;
  border-radius: 14px 5px 14px 14px;
  color: #fff;
  background: #4d97c4;
}

.sender-line {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
}

.group-bubble p {
  margin: 7px 0;
  font-size: 14px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.group-bubble small {
  display: block;
  margin-top: 7px;
  font-size: 10px;
  opacity: 0.68;
}

.group-composer {
  padding: 16px 20px 18px;
  border-top: 1px solid #e5ecf3;
}

.composer-tools {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 10px;
}

.upload-actions {
  display: flex;
  gap: 8px;
}

.pending-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}

@media (max-width: 900px) {
  .group-chat-shell {
    grid-template-columns: 1fr;
  }

  .group-list {
    display: flex;
    overflow-x: auto;
    border-right: 0;
    border-bottom: 1px solid #e4ebf3;
  }

  .group-list button {
    min-width: 180px;
  }
}
</style>
