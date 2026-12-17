<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
} from 'element-plus'

import { adminApi } from '../../api/admin'
import type {
  PermissionOption,
  RoleOption,
  RolePayload,
} from '../../types/organization'

const roles = ref<RoleOption[]>([])
const permissions = ref<PermissionOption[]>([])
const loading = ref(false)
const saving = ref(false)
const loadingPermissions = ref(false)
const roleDialogVisible = ref(false)
const permissionDialogVisible = ref(false)
const editingId = ref<number | null>(null)
const currentRole = ref<RoleOption | null>(null)
const selectedPermissionIds = ref<number[]>([])
const roleFormRef = ref<FormInstance>()

const roleForm = reactive<RolePayload>({
  roleCode: '',
  roleName: '',
  description: '',
  baseRoleCode: 'PARENT',
  status: 'ENABLED',
})

const baseRoleOptions = [
  { label: '学校管理员', value: 'ADMIN' },
  { label: '教师', value: 'TEACHER' },
  { label: '学生', value: 'STUDENT' },
  { label: '家长', value: 'PARENT' },
] as const

const roleRules: FormRules<RolePayload> = {
  roleCode: [
    { required: true, message: '请输入角色编码', trigger: 'blur' },
    {
      pattern: /^[A-Z][A-Z0-9_]{1,29}$/,
      message: '须以大写字母开头，只能包含大写字母、数字和下划线',
      trigger: 'blur',
    },
  ],
  roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }],
  baseRoleCode: [{ required: true, message: '请选择基础业务角色', trigger: 'change' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }],
}

const actionPermissions = computed(() =>
  permissions.value.filter((item) => item.permissionType === 'ACTION'),
)
const menuPermissions = computed(() =>
  permissions.value.filter((item) => item.permissionType === 'MENU'),
)

function baseRoleName(code?: string) {
  return baseRoleOptions.find((item) => item.value === code)?.label ?? code ?? '—'
}

async function loadData() {
  loading.value = true
  try {
    const [roleList, permissionList] = await Promise.all([
      adminApi.roles(),
      adminApi.permissions(),
    ])
    roles.value = roleList
    permissions.value = permissionList
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(roleForm, {
    roleCode: '',
    roleName: '',
    description: '',
    baseRoleCode: 'PARENT',
    status: 'ENABLED',
  })
  roleDialogVisible.value = true
}

function openEdit(row: RoleOption) {
  editingId.value = row.id
  Object.assign(roleForm, {
    roleCode: row.roleCode,
    roleName: row.roleName,
    description: row.description ?? '',
    baseRoleCode: row.baseRoleCode as RolePayload['baseRoleCode'],
    status: row.status,
  })
  roleDialogVisible.value = true
}

async function submitRole() {
  const valid = await roleFormRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }
  saving.value = true
  try {
    const payload: RolePayload = {
      ...roleForm,
      roleCode: roleForm.roleCode.trim().toUpperCase(),
      roleName: roleForm.roleName.trim(),
      description: roleForm.description?.trim() || undefined,
    }
    if (editingId.value) {
      await adminApi.updateRole(editingId.value, payload)
      ElMessage.success('角色已更新')
    } else {
      await adminApi.createRole(payload)
      ElMessage.success('角色已创建')
    }
    roleDialogVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

async function removeRole(row: RoleOption) {
  if (row.builtIn) {
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认删除自定义角色“${row.roleName}”吗？已分配给用户的角色不能删除。`,
      '删除角色',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  await adminApi.deleteRole(row.id)
  ElMessage.success('角色已删除')
  await loadData()
}

async function openPermissions(row: RoleOption) {
  currentRole.value = row
  permissionDialogVisible.value = true
  loadingPermissions.value = true
  try {
    selectedPermissionIds.value = await adminApi.rolePermissions(row.id)
  } finally {
    loadingPermissions.value = false
  }
}

async function savePermissions() {
  if (!currentRole.value) {
    return
  }
  saving.value = true
  try {
    await adminApi.updateRolePermissions(
      currentRole.value.id,
      selectedPermissionIds.value,
    )
    ElMessage.success('角色权限已更新，用户重新登录或刷新后菜单生效')
    permissionDialogVisible.value = false
  } finally {
    saving.value = false
  }
}

onMounted(loadData)
</script>

<template>
  <section class="management-page">
    <header class="page-heading">
      <div>
        <h2>角色权限</h2>
        <p>维护内置角色权限，或创建自定义角色并配置菜单与操作权限。</p>
      </div>
      <ElButton type="primary" @click="openCreate">新增角色</ElButton>
    </header>

    <div class="data-card">
      <div class="table-wrap">
        <ElTable v-loading="loading" :data="roles" empty-text="暂无角色" stripe>
          <ElTableColumn label="角色" min-width="180">
            <template #default="{ row }">
              <strong>{{ row.roleName }}</strong>
              <div class="muted-text">{{ row.roleCode }}</div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="基础业务角色" width="140">
            <template #default="{ row }">{{ baseRoleName(row.baseRoleCode) }}</template>
          </ElTableColumn>
          <ElTableColumn prop="description" label="说明" min-width="240">
            <template #default="{ row }">{{ row.description || '—' }}</template>
          </ElTableColumn>
          <ElTableColumn label="类型" width="110">
            <template #default="{ row }">
              <ElTag :type="row.builtIn ? 'info' : 'primary'" effect="light">
                {{ row.builtIn ? '内置' : '自定义' }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn label="状态" width="100">
            <template #default="{ row }">
              <ElTag :type="row.status === 'ENABLED' ? 'success' : 'danger'" effect="light">
                {{ row.status === 'ENABLED' ? '启用' : '停用' }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn label="操作" width="230" fixed="right">
            <template #default="{ row }">
              <ElButton link type="primary" @click="openPermissions(row)">配置权限</ElButton>
              <ElButton link type="primary" @click="openEdit(row)">编辑</ElButton>
              <ElButton
                link
                :disabled="row.builtIn"
                type="danger"
                @click="removeRole(row)"
              >
                删除
              </ElButton>
            </template>
          </ElTableColumn>
        </ElTable>
      </div>
    </div>

    <ElDialog
      v-model="roleDialogVisible"
      :title="editingId ? '编辑角色' : '新增角色'"
      width="560px"
    >
      <ElForm ref="roleFormRef" :model="roleForm" :rules="roleRules" label-width="112px">
        <ElFormItem label="角色编码" prop="roleCode">
          <ElInput
            v-model="roleForm.roleCode"
            :disabled="Boolean(editingId)"
            maxlength="30"
            placeholder="例如 EXAM_MANAGER"
          />
        </ElFormItem>
        <ElFormItem label="角色名称" prop="roleName">
          <ElInput v-model="roleForm.roleName" maxlength="50" />
        </ElFormItem>
        <ElFormItem label="基础业务角色" prop="baseRoleCode">
          <ElSelect
            v-model="roleForm.baseRoleCode"
            :disabled="Boolean(editingId && roles.find((item) => item.id === editingId)?.builtIn)"
            style="width: 100%"
          >
            <ElOption
              v-for="item in baseRoleOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </ElSelect>
        </ElFormItem>
        <ElFormItem label="角色状态" prop="status">
          <ElRadioGroup v-model="roleForm.status">
            <ElRadio value="ENABLED">启用</ElRadio>
            <ElRadio value="DISABLED">停用</ElRadio>
          </ElRadioGroup>
        </ElFormItem>
        <ElFormItem label="角色说明">
          <ElInput
            v-model="roleForm.description"
            maxlength="255"
            :rows="3"
            show-word-limit
            type="textarea"
          />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <div class="dialog-footer">
          <ElButton @click="roleDialogVisible = false">取消</ElButton>
          <ElButton :loading="saving" type="primary" @click="submitRole">保存</ElButton>
        </div>
      </template>
    </ElDialog>

    <ElDialog
      v-model="permissionDialogVisible"
      :title="`配置权限 · ${currentRole?.roleName || ''}`"
      width="760px"
    >
      <div v-loading="loadingPermissions" class="permission-content">
        <section>
          <h4>操作权限</h4>
          <ElCheckboxGroup v-model="selectedPermissionIds" class="permission-grid">
            <ElCheckbox
              v-for="item in actionPermissions"
              :key="item.id"
              :value="item.id"
              border
            >
              <span>{{ item.permissionName }}</span>
              <small>{{ item.permissionCode }}</small>
            </ElCheckbox>
          </ElCheckboxGroup>
        </section>
        <section>
          <h4>菜单权限</h4>
          <ElCheckboxGroup v-model="selectedPermissionIds" class="permission-grid">
            <ElCheckbox
              v-for="item in menuPermissions"
              :key="item.id"
              :value="item.id"
              border
            >
              <span>{{ item.permissionName }}</span>
              <small>{{ item.routePath }}</small>
            </ElCheckbox>
          </ElCheckboxGroup>
        </section>
      </div>
      <template #footer>
        <div class="dialog-footer">
          <ElButton @click="permissionDialogVisible = false">取消</ElButton>
          <ElButton :loading="saving" type="primary" @click="savePermissions">
            保存权限
          </ElButton>
        </div>
      </template>
    </ElDialog>
  </section>
</template>

<style scoped>
.permission-content {
  display: grid;
  gap: 20px;
  max-height: 560px;
  overflow-y: auto;
}

.permission-content h4 {
  margin: 0 0 12px;
  color: #21445d;
}

.permission-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.permission-grid :deep(.el-checkbox) {
  width: 100%;
  height: auto;
  min-height: 46px;
  margin: 0;
  white-space: normal;
}

.permission-grid span,
.permission-grid small {
  display: block;
  line-height: 1.35;
}

.permission-grid small {
  color: #8494a8;
  font-size: 11px;
}
</style>
