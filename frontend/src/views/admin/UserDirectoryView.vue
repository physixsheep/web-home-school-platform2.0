<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
  type UploadFile,
} from 'element-plus'

import { adminApi } from '../../api/admin'
import type { RoleCode } from '../../types/auth'
import type {
  CreateUserPayload,
  EntityOption,
  RoleOption,
  UserImportResult,
  UserRow,
} from '../../types/organization'

const props = withDefaults(
  defineProps<{
    fixedRole?: RoleCode | ''
  }>(),
  {
    fixedRole: '',
  },
)

const roleNames: Record<RoleCode, string> = {
  ADMIN: '学校管理员',
  TEACHER: '教师',
  STUDENT: '学生',
  PARENT: '家长',
}

const rows = ref<UserRow[]>([])
const roles = ref<RoleOption[]>([])
const scopeTabs = ref<EntityOption[]>([])
const selectedScopeId = ref<number>()
const total = ref(0)
const loading = ref(false)
const saving = ref(false)
const query = reactive({
  keyword: '',
  roleCode: '',
  status: '',
  page: 1,
  size: 10,
})

const createVisible = ref(false)
const createFormRef = ref<FormInstance>()
const editVisible = ref(false)
const editFormRef = ref<FormInstance>()
const resetVisible = ref(false)
const resetFormRef = ref<FormInstance>()
const importVisible = ref(false)
const importing = ref(false)
const importFile = ref<File>()
const importFileList = ref<UploadFile[]>([])
const importResult = ref<UserImportResult | null>(null)
const currentUser = ref<UserRow | null>(null)

function emptyCreateForm(): CreateUserPayload {
  return {
    username: '',
    password: '',
    realName: '',
    phone: '',
    email: '',
    roleCode: (props.fixedRole || 'TEACHER') as RoleCode,
    identifier: '',
    gender: '',
    title: '',
    specialty: '',
    hireDate: '',
    birthDate: '',
    enrollmentDate: '',
    occupation: '',
    emergencyContact: '',
  }
}

const createForm = reactive<CreateUserPayload>(emptyCreateForm())
const editForm = reactive({
  realName: '',
  phone: '',
  email: '',
})
const resetForm = reactive({
  newPassword: '',
})

const profileRole = computed(() => props.fixedRole || createForm.roleCode)
const baseProfileRole = computed<RoleCode>(() => {
  if (props.fixedRole) {
    return props.fixedRole
  }
  const selected = roles.value.find((item) => item.roleCode === createForm.roleCode)
  return (selected?.baseRoleCode || createForm.roleCode || 'PARENT') as RoleCode
})
const assignableRoles = computed(() =>
  roles.value.filter((item) => item.status === 'ENABLED'),
)
const pageTitle = computed(() =>
  props.fixedRole ? roleNames[props.fixedRole] + '管理' : '用户账号管理',
)
const showScopeTabs = computed(() =>
  ['TEACHER', 'STUDENT', 'PARENT'].includes(props.fixedRole),
)
const scopeTitle = computed(() =>
  props.fixedRole === 'TEACHER' ? '任教年级' : '所在班级',
)
const identifierLabel = computed(() =>
  baseProfileRole.value === 'TEACHER' ? '教师工号' : '学生学号',
)

const createRules: FormRules<CreateUserPayload> = {
  username: [
    { required: true, message: '请输入登录账号', trigger: 'blur' },
    { max: 50, message: '账号不能超过 50 个字符', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (!value || !/^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{8,72}$/.test(value)) {
          callback(new Error('密码须为 8-72 位，且包含大小写字母和数字'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  roleCode: [{ required: true, message: '请选择角色', trigger: 'change' }],
  identifier: [
    {
      validator: (_rule, value, callback) => {
        if (['TEACHER', 'STUDENT'].includes(baseProfileRole.value) && !value) {
          callback(new Error(identifierLabel.value + '不能为空'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
}

const editRules: FormRules<typeof editForm> = {
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
}

const resetRules: FormRules<typeof resetForm> = {
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (!value || !/^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{8,72}$/.test(value)) {
          callback(new Error('密码须为 8-72 位，且包含大小写字母和数字'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
}

async function downloadImportTemplate() {
  await adminApi.downloadImportTemplate()
  ElMessage.success('导入模板下载已开始')
}

function openImport() {
  importFile.value = undefined
  importFileList.value = []
  importResult.value = null
  importVisible.value = true
}

function onImportFileChange(file: UploadFile) {
  importFile.value = file.raw
  importResult.value = null
}

function onImportFileRemove() {
  importFile.value = undefined
  importResult.value = null
}

async function submitImport() {
  if (!importFile.value) {
    ElMessage.warning('请先选择 .xlsx 或 .csv 导入文件')
    return
  }
  importing.value = true
  try {
    importResult.value = await adminApi.importUsers(importFile.value)
    if (importResult.value.failureCount === 0) {
      ElMessage.success(`成功导入 ${importResult.value.successCount} 个用户`)
    } else {
      ElMessage.warning(
        `成功 ${importResult.value.successCount} 条，失败 ${importResult.value.failureCount} 条`,
      )
    }
    await loadData()
  } finally {
    importing.value = false
  }
}

async function loadData() {
  loading.value = true
  try {
    const scopedGradeId =
      props.fixedRole === 'TEACHER' ? selectedScopeId.value : undefined
    const scopedClassId =
      ['STUDENT', 'PARENT'].includes(props.fixedRole)
        ? selectedScopeId.value
        : undefined
    const result = await adminApi.users({
      page: query.page,
      size: query.size,
      keyword: query.keyword || undefined,
      status: query.status || undefined,
      roleCode: props.fixedRole || ((query.roleCode || undefined) as RoleCode | undefined),
      gradeId: scopedGradeId,
      classId: scopedClassId,
    })
    rows.value = result.records
    total.value = result.total
  } finally {
    loading.value = false
  }
}

async function loadRoles() {
  roles.value = await adminApi.roles()
}

async function loadScopeTabs() {
  selectedScopeId.value = undefined
  if (props.fixedRole === 'TEACHER') {
    const result = await adminApi.grades({ page: 1, size: 100 })
    scopeTabs.value = result.records
      .filter((item) => item.status === 'ENABLED')
      .map((item) => ({
        id: item.id,
        label: item.gradeName,
      }))
  } else if (['STUDENT', 'PARENT'].includes(props.fixedRole)) {
    scopeTabs.value = await adminApi.classOptions()
  } else {
    scopeTabs.value = []
  }
  selectedScopeId.value = scopeTabs.value[0]?.id
}

function selectScope(scopeId: number) {
  if (selectedScopeId.value === scopeId) {
    return
  }
  selectedScopeId.value = scopeId
  query.page = 1
  void loadData()
}

function search() {
  query.page = 1
  void loadData()
}

function resetFilters() {
  query.keyword = ''
  query.roleCode = ''
  query.status = ''
  query.page = 1
  void loadData()
}

function openCreate() {
  Object.assign(createForm, emptyCreateForm())
  if (props.fixedRole) {
    createForm.roleCode = props.fixedRole
  } else {
    createForm.roleCode = assignableRoles.value[0]?.roleCode ?? 'TEACHER'
  }
  createVisible.value = true
}

async function submitCreate() {
  const valid = await createFormRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }
  saving.value = true
  try {
    const payload = { ...createForm }
    payload.phone ||= undefined
    payload.email ||= undefined
    payload.identifier ||= undefined
    payload.gender ||= undefined
    payload.title ||= undefined
    payload.specialty ||= undefined
    payload.hireDate ||= undefined
    payload.birthDate ||= undefined
    payload.enrollmentDate ||= undefined
    payload.occupation ||= undefined
    payload.emergencyContact ||= undefined
    await adminApi.createUser(payload)
    ElMessage.success('用户和人员档案已创建')
    createVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

function openEdit(row: UserRow) {
  currentUser.value = row
  editForm.realName = row.realName
  editForm.phone = row.phone || ''
  editForm.email = row.email || ''
  editVisible.value = true
}

async function submitEdit() {
  const valid = await editFormRef.value?.validate().catch(() => false)
  if (!valid || !currentUser.value) {
    return
  }
  saving.value = true
  try {
    await adminApi.updateUser(currentUser.value.id, {
      realName: editForm.realName,
      phone: editForm.phone || undefined,
      email: editForm.email || undefined,
    })
    ElMessage.success('用户资料已更新')
    editVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row: UserRow) {
  const nextStatus = row.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  const action = nextStatus === 'ENABLED' ? '启用' : '禁用'
  try {
    await ElMessageBox.confirm(
      `确认${action}账号“${row.username}”吗？${nextStatus === 'DISABLED' ? '该账号现有 Token 将立即失效。' : ''}`,
      `${action}账号`,
      {
        type: 'warning',
        confirmButtonText: action,
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  await adminApi.updateUserStatus(row.id, nextStatus)
  ElMessage.success(`账号已${action}`)
  await loadData()
}

function openReset(row: UserRow) {
  currentUser.value = row
  resetForm.newPassword = ''
  resetVisible.value = true
}

async function submitReset() {
  const valid = await resetFormRef.value?.validate().catch(() => false)
  if (!valid || !currentUser.value) {
    return
  }
  saving.value = true
  try {
    await adminApi.resetPassword(currentUser.value.id, resetForm.newPassword)
    ElMessage.success('密码已重置，原 Token 已失效')
    resetVisible.value = false
  } finally {
    saving.value = false
  }
}

function formatDate(value?: string) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '尚未登录'
}

function roleName(code?: string) {
  if (!code) {
    return '未分配角色'
  }
  return (
    roles.value.find((item) => item.roleCode === code)?.roleName ??
    roleNames[code as RoleCode] ??
    code
  )
}

watch(
  () => props.fixedRole,
  async () => {
    query.page = 1
    query.roleCode = ''
    await loadScopeTabs()
    await loadData()
  },
)

onMounted(async () => {
  await Promise.all([loadRoles(), loadScopeTabs()])
  await loadData()
})
</script>

<template>
  <section class="management-page">
    <header class="page-heading">
      <div>
        <h2>{{ pageTitle }}</h2>
        <p>账号状态和人员档案来自数据库，创建时同步建立对应角色档案。</p>
      </div>
      <div class="heading-actions">
        <template v-if="!props.fixedRole">
          <ElButton @click="downloadImportTemplate">下载导入模板</ElButton>
          <ElButton @click="openImport">批量导入</ElButton>
        </template>
        <ElButton type="primary" @click="openCreate">
          新增{{ props.fixedRole ? roleNames[props.fixedRole] : '用户' }}
        </ElButton>
      </div>
    </header>

    <div
      class="directory-content"
      :class="{ 'with-scope-tabs': showScopeTabs }"
    >
      <nav v-if="showScopeTabs" class="scope-tabs" aria-label="人员范围">
        <div class="scope-heading">
          <span>切换范围</span>
          <strong>{{ scopeTitle }}</strong>
          <small>共 {{ scopeTabs.length }} 项</small>
        </div>
        <button
          v-for="item in scopeTabs"
          :key="item.id"
          class="scope-tab"
          :class="{ active: selectedScopeId === item.id }"
          type="button"
          @click="selectScope(item.id)"
        >
          {{ item.label }}
        </button>
      </nav>

      <div class="data-card">
      <div class="filter-bar">
        <ElInput
          v-model="query.keyword"
          clearable
          placeholder="账号 / 姓名 / 手机号 / 工号学号"
          @keyup.enter="search"
        />
        <ElSelect v-if="!props.fixedRole" v-model="query.roleCode" clearable placeholder="全部角色">
          <ElOption
            v-for="role in roles"
            :key="role.roleCode"
            :label="role.roleName"
            :value="role.roleCode"
          />
        </ElSelect>
        <ElSelect v-model="query.status" clearable placeholder="全部状态">
          <ElOption label="启用" value="ENABLED" />
          <ElOption label="禁用" value="DISABLED" />
        </ElSelect>
        <ElButton type="primary" @click="search">查询</ElButton>
        <ElButton @click="resetFilters">重置</ElButton>
      </div>

      <div class="table-wrap">
        <ElTable v-loading="loading" :data="rows" empty-text="没有符合条件的用户" stripe>
          <ElTableColumn
            label="姓名 / 账号"
            :min-width="props.fixedRole === 'TEACHER' ? 300 : 230"
          >
            <template #default="{ row }">
              <div class="identity-cell">
                <span class="avatar">{{ row.realName.slice(0, 1) }}</span>
                <div>
                  <strong>{{ row.realName }}</strong>
                  <span>{{ row.username }}</span>
                </div>
              </div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="角色" width="130">
            <template #default="{ row }">
              <span class="role-pill">{{ row.roleName || roleName(row.roleCode) }}</span>
            </template>
          </ElTableColumn>
          <ElTableColumn prop="identifier" label="工号 / 学号" width="140">
            <template #default="{ row }">
              {{ row.identifier || '—' }}
            </template>
          </ElTableColumn>
          <ElTableColumn prop="phone" label="手机号" width="140">
            <template #default="{ row }">
              {{ row.phone || '—' }}
            </template>
          </ElTableColumn>
          <ElTableColumn prop="email" label="邮箱" min-width="190">
            <template #default="{ row }">
              {{ row.email || '—' }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="状态" width="100">
            <template #default="{ row }">
              <ElTag :type="row.status === 'ENABLED' ? 'success' : 'danger'" effect="light">
                {{ row.status === 'ENABLED' ? '启用' : '禁用' }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn label="最近登录" width="180">
            <template #default="{ row }">
              <span class="muted-text">{{ formatDate(row.lastLoginAt) }}</span>
            </template>
          </ElTableColumn>
          <ElTableColumn label="操作" fixed="right" width="205">
            <template #default="{ row }">
              <ElButton link type="primary" @click="openEdit(row)">编辑</ElButton>
              <ElButton link type="primary" @click="openReset(row)">重置密码</ElButton>
              <ElButton
                link
                :type="row.status === 'ENABLED' ? 'danger' : 'success'"
                @click="toggleStatus(row)"
              >
                {{ row.status === 'ENABLED' ? '禁用' : '启用' }}
              </ElButton>
            </template>
          </ElTableColumn>
        </ElTable>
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
    </div>

    <ElDialog v-model="createVisible" :title="`新增${roleName(profileRole)}`" width="680px">
      <ElForm ref="createFormRef" :model="createForm" :rules="createRules" label-width="104px">
        <div class="form-grid">
          <ElFormItem label="登录账号" prop="username">
            <ElInput v-model="createForm.username" maxlength="50" />
          </ElFormItem>
          <ElFormItem label="初始密码" prop="password">
            <ElInput v-model="createForm.password" maxlength="72" show-password type="password" />
          </ElFormItem>
          <ElFormItem label="姓名" prop="realName">
            <ElInput v-model="createForm.realName" maxlength="50" />
          </ElFormItem>
          <ElFormItem v-if="!props.fixedRole" label="角色" prop="roleCode">
            <ElSelect v-model="createForm.roleCode" style="width: 100%">
              <ElOption
                v-for="role in assignableRoles"
                :key="role.roleCode"
                :label="role.roleName"
                :value="role.roleCode"
              />
            </ElSelect>
          </ElFormItem>
          <ElFormItem label="手机号" prop="phone">
            <ElInput v-model="createForm.phone" maxlength="20" />
          </ElFormItem>
          <ElFormItem label="邮箱" prop="email">
            <ElInput v-model="createForm.email" maxlength="100" />
          </ElFormItem>
          <ElFormItem v-if="baseProfileRole !== 'ADMIN'" label="性别">
            <ElSelect v-model="createForm.gender" clearable style="width: 100%">
              <ElOption label="男" value="MALE" />
              <ElOption label="女" value="FEMALE" />
            </ElSelect>
          </ElFormItem>
          <ElFormItem
            v-if="['TEACHER', 'STUDENT'].includes(baseProfileRole)"
            :label="identifierLabel"
            prop="identifier"
          >
            <ElInput v-model="createForm.identifier" maxlength="30" />
          </ElFormItem>
          <template v-if="baseProfileRole === 'TEACHER'">
            <ElFormItem label="职称">
              <ElInput v-model="createForm.title" maxlength="50" />
            </ElFormItem>
            <ElFormItem label="专业方向">
              <ElInput v-model="createForm.specialty" maxlength="100" />
            </ElFormItem>
            <ElFormItem label="入职日期">
              <ElDatePicker
                v-model="createForm.hireDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </ElFormItem>
          </template>
          <template v-if="baseProfileRole === 'STUDENT'">
            <ElFormItem label="出生日期">
              <ElDatePicker
                v-model="createForm.birthDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </ElFormItem>
            <ElFormItem label="入学日期">
              <ElDatePicker
                v-model="createForm.enrollmentDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </ElFormItem>
          </template>
          <template v-if="baseProfileRole === 'PARENT'">
            <ElFormItem label="职业">
              <ElInput v-model="createForm.occupation" maxlength="100" />
            </ElFormItem>
            <ElFormItem label="紧急联系电话">
              <ElInput v-model="createForm.emergencyContact" maxlength="20" />
            </ElFormItem>
          </template>
        </div>
      </ElForm>
      <template #footer>
        <div class="dialog-footer">
          <ElButton @click="createVisible = false">取消</ElButton>
          <ElButton :loading="saving" type="primary" @click="submitCreate">创建</ElButton>
        </div>
      </template>
    </ElDialog>

    <ElDialog v-model="editVisible" title="编辑用户资料" width="520px">
      <ElForm ref="editFormRef" :model="editForm" :rules="editRules" label-width="90px">
        <ElFormItem label="姓名" prop="realName">
          <ElInput v-model="editForm.realName" maxlength="50" />
        </ElFormItem>
        <ElFormItem label="手机号" prop="phone">
          <ElInput v-model="editForm.phone" maxlength="20" />
        </ElFormItem>
        <ElFormItem label="邮箱" prop="email">
          <ElInput v-model="editForm.email" maxlength="100" />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <div class="dialog-footer">
          <ElButton @click="editVisible = false">取消</ElButton>
          <ElButton :loading="saving" type="primary" @click="submitEdit">保存</ElButton>
        </div>
      </template>
    </ElDialog>

    <ElDialog v-model="resetVisible" title="重置密码" width="460px">
      <p class="reset-hint">
        正在重置账号 <strong>{{ currentUser?.username }}</strong> 的密码，保存后原 Token 将失效。
      </p>
      <ElForm ref="resetFormRef" :model="resetForm" :rules="resetRules" label-width="90px">
        <ElFormItem label="新密码" prop="newPassword">
          <ElInput v-model="resetForm.newPassword" maxlength="72" show-password type="password" />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <div class="dialog-footer">
          <ElButton @click="resetVisible = false">取消</ElButton>
          <ElButton :loading="saving" type="primary" @click="submitReset">确认重置</ElButton>
        </div>
      </template>
    </ElDialog>

    <ElDialog v-model="importVisible" title="批量导入用户" width="680px">
      <ElAlert
        :closable="false"
        show-icon
        title="支持 .xlsx 或 .csv。学生、教师账号必须填写工号/学号，角色编码须与系统角色一致。"
        type="info"
      />
      <div class="import-actions">
        <ElButton @click="downloadImportTemplate">下载 .xlsx 模板</ElButton>
        <ElUpload
          v-model:file-list="importFileList"
          :auto-upload="false"
          :limit="1"
          :on-change="onImportFileChange"
          :on-remove="onImportFileRemove"
          accept=".xlsx,.csv"
          drag
        >
          <div class="upload-copy">
            将文件拖到此处，或<em>点击选择文件</em>
          </div>
          <template #tip>
            <div class="muted-text">单个文件不超过 5MB，单次最多 1000 条</div>
          </template>
        </ElUpload>
      </div>

      <div v-if="importResult" class="import-result">
        <div class="import-summary">
          <span>总行数：<strong>{{ importResult.totalRows }}</strong></span>
          <span class="success">成功：<strong>{{ importResult.successCount }}</strong></span>
          <span class="failure">失败：<strong>{{ importResult.failureCount }}</strong></span>
        </div>
        <ElTable
          v-if="importResult.errors.length"
          :data="importResult.errors"
          max-height="220"
          size="small"
        >
          <ElTableColumn prop="rowNumber" label="Excel行号" width="100" />
          <ElTableColumn prop="message" label="失败原因" />
        </ElTable>
      </div>

      <template #footer>
        <div class="dialog-footer">
          <ElButton @click="importVisible = false">关闭</ElButton>
          <ElButton :loading="importing" type="primary" @click="submitImport">
            开始导入
          </ElButton>
        </div>
      </template>
    </ElDialog>
  </section>
</template>

<style scoped>
.directory-content {
  min-width: 0;
}

.heading-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
}

.import-actions {
  display: grid;
  gap: 14px;
  margin-top: 18px;
}

.upload-copy {
  margin-top: 24px;
  color: #66758b;
}

.upload-copy em {
  color: var(--app-primary-dark);
  font-style: normal;
  font-weight: 700;
}

.import-result {
  margin-top: 18px;
  padding: 14px;
  border: 1px solid var(--app-border);
  border-radius: 10px;
  background: #f7fbfe;
}

.import-summary {
  display: flex;
  gap: 22px;
  margin-bottom: 12px;
}

.import-summary .success {
  color: #2e9e5b;
}

.import-summary .failure {
  color: #c45656;
}

.directory-content.with-scope-tabs {
  display: grid;
  grid-template-columns: 176px minmax(0, 1fr);
  align-items: start;
  gap: 16px;
}

.scope-tabs {
  position: sticky;
  top: 16px;
  display: grid;
  gap: 8px;
  padding: 12px;
  border: 1px solid var(--app-border);
  border-radius: 15px;
  background: var(--app-card);
  box-shadow: 0 8px 24px rgba(36, 101, 139, 0.12);
}

.scope-heading {
  padding: 7px 8px 10px;
  border-bottom: 1px solid #b6d8e9;
}

.scope-heading span,
.scope-heading strong,
.scope-heading small {
  display: block;
}

.scope-heading span {
  color: #5f8094;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.scope-heading strong {
  margin-top: 4px;
  color: #0f4262;
  font-size: 15px;
}

.scope-heading small {
  margin-top: 3px;
  color: #6b8899;
  font-size: 11px;
}

.scope-tab {
  width: 100%;
  padding: 10px 12px;
  border: 0;
  border-radius: 9px;
  color: #355f78;
  background: transparent;
  cursor: pointer;
  font-size: 13px;
  font-weight: 600;
  text-align: left;
  transition:
    color 160ms ease,
    background-color 160ms ease;
}

.scope-tab:hover {
  color: #0f4262;
  background: #d5ebf6;
}

.scope-tab.active {
  color: #f5fbff;
  background: #4b8cb5;
  box-shadow: 0 6px 14px rgba(38, 104, 143, 0.18);
}

.identity-cell {
  display: flex;
  align-items: center;
  gap: 11px;
}

.avatar {
  display: grid;
  width: 34px;
  height: 34px;
  flex: 0 0 auto;
  place-items: center;
  border-radius: 10px;
  color: #fff;
  background: #58bde6;
  font-size: 13px;
  font-weight: 700;
}

.identity-cell strong,
.identity-cell span {
  display: block;
}

.identity-cell strong {
  color: #20324e;
  font-size: 13px;
  white-space: nowrap;
}

.identity-cell span {
  margin-top: 3px;
  color: #8a96a8;
  font-size: 11px;
  white-space: nowrap;
}

.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 18px;
}

.reset-hint {
  margin: 0 0 20px;
  color: #68768b;
  font-size: 13px;
  line-height: 1.7;
}
</style>

