<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'

const props = withDefaults(
  defineProps<{
    modelValue: string
    placeholder?: string
    maxLength?: number
  }>(),
  {
    placeholder: '请输入内容',
    maxLength: 50000,
  },
)

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const editorRef = ref<HTMLDivElement>()

function syncFromModel() {
  const editor = editorRef.value
  if (!editor) {
    return
  }
  const next = props.modelValue || ''
  if (editor.innerHTML !== next) {
    editor.innerHTML = next
  }
}

function onInput() {
  const editor = editorRef.value
  if (!editor) {
    return
  }
  if ((editor.textContent?.length ?? 0) > props.maxLength) {
    ElMessage.warning(`正文不能超过 ${props.maxLength} 个字符`)
    return
  }
  emit('update:modelValue', editor.innerHTML)
}

function execute(command: string, value?: string) {
  editorRef.value?.focus()
  document.execCommand(command, false, value)
  onInput()
}

function createLink() {
  const url = window.prompt('请输入链接地址', 'https://')
  if (!url) {
    return
  }
  if (!/^https?:\/\//i.test(url) && !/^mailto:/i.test(url)) {
    ElMessage.warning('仅支持 http、https 或 mailto 链接')
    return
  }
  execute('createLink', url)
}

function clearFormat() {
  execute('removeFormat')
  execute('formatBlock', 'p')
}

watch(
  () => props.modelValue,
  () => {
    void nextTick(syncFromModel)
  },
)

onMounted(syncFromModel)
</script>

<template>
  <div class="rich-editor">
    <div class="editor-toolbar" role="toolbar" aria-label="富文本工具栏">
      <button type="button" title="加粗" @click="execute('bold')"><strong>B</strong></button>
      <button type="button" title="斜体" @click="execute('italic')"><em>I</em></button>
      <button type="button" title="下划线" @click="execute('underline')"><u>U</u></button>
      <span class="divider" />
      <button type="button" title="标题" @click="execute('formatBlock', 'h2')">H2</button>
      <button type="button" title="正文" @click="execute('formatBlock', 'p')">正文</button>
      <button type="button" title="无序列表" @click="execute('insertUnorderedList')">• 列表</button>
      <button type="button" title="有序列表" @click="execute('insertOrderedList')">1. 列表</button>
      <button type="button" title="引用" @click="execute('formatBlock', 'blockquote')">引用</button>
      <span class="divider" />
      <button type="button" title="插入链接" @click="createLink">链接</button>
      <button type="button" title="清除格式" @click="clearFormat">清除格式</button>
    </div>
    <div
      ref="editorRef"
      class="editor-surface"
      :data-placeholder="placeholder"
      contenteditable="true"
      role="textbox"
      aria-multiline="true"
      @input="onInput"
    />
  </div>
</template>

<style scoped>
.rich-editor {
  overflow: hidden;
  border: 1px solid #cfdae8;
  border-radius: 10px;
  background: #fff;
}

.editor-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  padding: 8px 10px;
  border-bottom: 1px solid #e2e9f1;
  background: #f5f9fc;
}

.editor-toolbar button {
  min-width: 34px;
  height: 30px;
  padding: 0 8px;
  border: 1px solid transparent;
  border-radius: 6px;
  color: #36546d;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
}

.editor-toolbar button:hover {
  border-color: #bfd7e8;
  background: #e3f2fa;
}

.divider {
  width: 1px;
  height: 20px;
  margin: 0 4px;
  background: #d7e2ed;
}

.editor-surface {
  min-height: 220px;
  max-height: 460px;
  overflow-y: auto;
  padding: 14px 16px;
  color: #273b52;
  outline: none;
  line-height: 1.8;
}

.editor-surface:empty::before {
  color: #a2adba;
  content: attr(data-placeholder);
  pointer-events: none;
}

.editor-surface :deep(h2) {
  margin: 0.7em 0;
  font-size: 21px;
}

.editor-surface :deep(blockquote) {
  margin: 0.8em 0;
  padding: 8px 14px;
  border-left: 3px solid #68a7ce;
  color: #5d7388;
  background: #eff8fc;
}

.editor-surface :deep(img) {
  max-width: 100%;
}
</style>
