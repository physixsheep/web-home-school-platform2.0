<script setup lang="ts">
import { onBeforeUnmount, reactive, watch } from 'vue'
import { ElMessage } from 'element-plus'

import { fileApi } from '../api/file'
import type { FileAttachmentInfo } from '../types/notice'

const props = defineProps<{
  attachments?: FileAttachmentInfo[]
}>()

const previewUrls = reactive<Record<number, string>>({})
let disposed = false

function isImage(attachment: FileAttachmentInfo) {
  return attachment.mimeType.startsWith('image/')
}

function formatSize(size: number) {
  return size >= 1024 * 1024
    ? `${(size / 1024 / 1024).toFixed(1)} MB`
    : `${Math.max(1, Math.round(size / 1024))} KB`
}

async function loadPreviews() {
  const activeIds = new Set<number>()
  for (const attachment of props.attachments ?? []) {
    activeIds.add(attachment.id)
    if (!isImage(attachment) || previewUrls[attachment.id]) {
      continue
    }
    try {
      const url = await fileApi.previewUrl(attachment)
      if (disposed || !activeIds.has(attachment.id)) {
        URL.revokeObjectURL(url)
        continue
      }
      previewUrls[attachment.id] = url
    } catch {
      // The HTTP interceptor displays the download error.
    }
  }
  for (const id of Object.keys(previewUrls).map(Number)) {
    if (!activeIds.has(id)) {
      URL.revokeObjectURL(previewUrls[id])
      delete previewUrls[id]
    }
  }
}

async function download(attachment: FileAttachmentInfo) {
  await fileApi.download(attachment)
  ElMessage.success('附件下载已开始')
}

watch(
  () => props.attachments,
  () => void loadPreviews(),
  { deep: true, immediate: true },
)

onBeforeUnmount(() => {
  disposed = true
  for (const url of Object.values(previewUrls)) {
    URL.revokeObjectURL(url)
  }
})
</script>

<template>
  <div v-if="attachments?.length" class="message-attachments">
    <template v-for="attachment in attachments" :key="attachment.id">
      <div v-if="isImage(attachment) && previewUrls[attachment.id]" class="image-attachment">
        <ElImage
          :initial-index="0"
          :preview-src-list="[previewUrls[attachment.id]]"
          :src="previewUrls[attachment.id]"
          fit="cover"
        />
        <button type="button" @click="download(attachment)">
          {{ attachment.originalName }}
        </button>
      </div>
      <button
        v-else
        class="file-attachment"
        type="button"
        @click="download(attachment)"
      >
        <span>{{ isImage(attachment) ? '图片' : '文件' }} · {{ attachment.originalName }}</span>
        <small>{{ formatSize(attachment.fileSize) }}</small>
      </button>
    </template>
  </div>
</template>

<style scoped>
.message-attachments {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 9px;
}

.image-attachment {
  width: 132px;
  overflow: hidden;
  border: 1px solid rgba(124, 151, 174, 0.28);
  border-radius: 9px;
  background: rgba(255, 255, 255, 0.86);
}

.image-attachment .el-image {
  display: block;
  width: 132px;
  height: 96px;
}

.image-attachment button {
  display: block;
  width: 100%;
  overflow: hidden;
  padding: 6px 8px;
  border: 0;
  color: #536980;
  background: transparent;
  cursor: pointer;
  font-size: 11px;
  text-align: left;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.file-attachment {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 11px;
  border: 1px solid rgba(124, 151, 174, 0.28);
  border-radius: 8px;
  color: #356b9f;
  background: rgba(255, 255, 255, 0.86);
  cursor: pointer;
  font-size: 12px;
}

.file-attachment small {
  color: #8796a8;
}
</style>
