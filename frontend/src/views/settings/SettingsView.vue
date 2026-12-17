<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
} from 'element-plus'

import { authApi } from '../../api/auth'
import { profileApi } from '../../api/profile'
import { useAuthStore } from '../../stores/auth'
import type { RoleCode } from '../../types/auth'
import type { MyProfile } from '../../types/profile'

const router = useRouter()
const auth = useAuthStore()
const formRef = ref<FormInstance>()
const profileFormRef = ref<FormInstance>()
const changingPassword = ref(false)
const switchingAccount = ref(false)
const profileLoading = ref(false)
const profileSaving = ref(false)

const roleNames: Record<RoleCode, string> = {
  ADMIN: '学校管理员',
  TEACHER: '教师',
  STUDENT: '学生',
  PARENT: '家长',
}

const isAdministrator = computed(() => auth.primaryRole === 'ADMIN')
const mustChangePassword = computed(() => auth.user?.mustChangePassword ?? false)

function emptyProfileForm() {
  return {
    realName: '',
    phone: '',
    email: '',
    gender: '',
  }
}

const profileForm = reactive(emptyProfileForm())

const profileRules: FormRules<typeof profileForm> = {
  realName: [
    { required: true, message: '请输入姓名', trigger: 'blur' },
    { max: 50, message: '姓名不能超过 50 个字符', trigger: 'blur' },
  ],
  phone: [{ max: 20, message: '手机号不能超过 20 个字符', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
}

const passwordForm = reactive({
  currentPassword: '',
  newPassword: '',
  confirmPassword: '',
})

const passwordRules: FormRules<typeof passwordForm> = {
  currentPassword: [
    { required: true, message: '请输入当前密码', trigger: 'blur' },
    { max: 72, message: '密码长度不能超过 72 个字符', trigger: 'blur' },
  ],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    {
      min: 8,
      max: 72,
      message: '新密码长度必须为 8 到 72 个字符',
      trigger: 'blur',
    },
    {
      validator: (_rule, value, callback) => {
        if (value && !/^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{8,72}$/.test(value)) {
          callback(new Error('密码须为 8-72 位，且包含大小写字母和数字'))
          return
        }
        if (value && value === passwordForm.currentPassword) {
          callback(new Error('新密码不能与当前密码相同'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== passwordForm.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
}

async function changePassword() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }

  try {
    await ElMessageBox.confirm(
      '修改密码后，当前账号在所有设备上的登录状态都会失效，需要重新登录。',
      '确认修改密码',
      {
        confirmButtonText: '确认修改',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
  } catch {
    return
  }

  changingPassword.value = true
  try {
    await authApi.changePassword({
      currentPassword: passwordForm.currentPassword,
      newPassword: passwordForm.newPassword,
      confirmPassword: passwordForm.confirmPassword,
    })
    auth.clearSession()
    await router.replace({
      path: '/login',
      query: { notice: 'password-changed' },
    })
  } finally {
    changingPassword.value = false
  }
}

async function switchAccount() {
  try {
    await ElMessageBox.confirm(
      '将退出当前账号并返回登录页，你可以使用其他账号继续登录。',
      '切换账号',
      {
        confirmButtonText: '退出并切换',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
  } catch {
    return
  }

  switchingAccount.value = true
  try {
    await auth.logout()
  } catch {
    auth.clearSession()
  } finally {
    switchingAccount.value = false
    await router.replace({
      path: '/login',
      query: { notice: 'account-switched' },
    })
  }
}

function applyProfile(profile: MyProfile) {
  profileForm.realName = profile.realName ?? ''
  profileForm.phone = profile.phone ?? ''
  profileForm.email = profile.email ?? ''
  profileForm.gender = profile.gender ?? ''
}

async function loadProfile() {
  if (isAdministrator.value) {
    return
  }
  profileLoading.value = true
  try {
    applyProfile(await profileApi.me())
  } finally {
    profileLoading.value = false
  }
}

function optionalText(value: string) {
  return value.trim() || undefined
}

async function saveProfile() {
  const valid = await profileFormRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }
  profileSaving.value = true
  try {
    const profile = await profileApi.update({
      realName: profileForm.realName.trim(),
      phone: optionalText(profileForm.phone),
      email: optionalText(profileForm.email),
      gender: optionalText(profileForm.gender),
    })
    applyProfile(profile)
    await auth.loadCurrentUser()
    ElMessage.success('个人信息已更新')
  } finally {
    profileSaving.value = false
  }
}

onMounted(() => {
  if (!mustChangePassword.value) {
    void loadProfile()
  }
})
</script>

<template>
  <div class="settings-page">
    <section class="settings-hero">
      <div>
        <p>ACCOUNT & SECURITY</p>
        <h2>账号设置</h2>
        <span>按需完善个人资料，并管理登录密码和账号切换。</span>
      </div>
      <div class="settings-mark">⚙</div>
    </section>

    <ElAlert
      v-if="mustChangePassword"
      title="首次登录必须先修改初始密码，修改完成后请使用新密码重新登录。"
      :closable="false"
      show-icon
      type="warning"
    />

    <section class="settings-grid" :class="{ 'single-card': mustChangePassword }">
      <article
        v-if="!mustChangePassword"
        v-loading="profileLoading"
        class="settings-card account-card"
      >
        <div class="card-heading">
          <div>
            <p>{{ isAdministrator ? 'ACCOUNT' : 'PROFILE' }}</p>
            <h3>{{ isAdministrator ? '当前账号' : '完善个人信息' }}</h3>
          </div>
          <ElTag v-if="isAdministrator" effect="light" type="success">
            已登录
          </ElTag>
          <ElTag v-else effect="light" type="info">非强制</ElTag>
        </div>

        <template v-if="isAdministrator">
          <ElDescriptions :column="1" border>
            <ElDescriptionsItem label="姓名">
              {{ auth.user?.realName }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="登录账号">
              {{ auth.user?.username }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="角色">
              {{
                auth.primaryRole
                  ? roleNames[auth.primaryRole]
                  : auth.user?.roles.join('、')
              }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="用户 ID">
              {{ auth.user?.id }}
            </ElDescriptionsItem>
          </ElDescriptions>
        </template>

        <template v-else>
          <div class="profile-identity">
            <span class="profile-avatar">
              {{ auth.user?.realName?.slice(0, 1) ?? '?' }}
            </span>
            <div>
              <strong>{{ auth.user?.realName }}</strong>
              <span>
                {{ auth.primaryRole ? roleNames[auth.primaryRole] : '' }}
              </span>
            </div>
          </div>

          <p class="profile-tip">
            以下信息均为选填，可随时补充或修改，不影响正常使用平台。
          </p>

          <ElForm
            ref="profileFormRef"
            class="profile-form"
            :model="profileForm"
            :rules="profileRules"
            label-position="top"
          >
            <div class="profile-form-grid">
              <ElFormItem
                class="profile-name-field"
                label="姓名"
                prop="realName"
              >
                <ElInput
                  v-model="profileForm.realName"
                  clearable
                  maxlength="50"
                  placeholder="请输入姓名，例如：赵四"
                />
              </ElFormItem>
              <ElFormItem label="手机号" prop="phone">
                <ElInput
                  v-model="profileForm.phone"
                  clearable
                  maxlength="20"
                  placeholder="选填"
                />
              </ElFormItem>
              <ElFormItem label="邮箱" prop="email">
                <ElInput
                  v-model="profileForm.email"
                  clearable
                  maxlength="100"
                  placeholder="选填"
                />
              </ElFormItem>

              <ElFormItem label="性别">
                <ElSelect
                  v-model="profileForm.gender"
                  clearable
                  placeholder="选填"
                  style="width: 100%"
                >
                  <ElOption label="男" value="MALE" />
                  <ElOption label="女" value="FEMALE" />
                </ElSelect>
              </ElFormItem>
            </div>
            <ElButton
              :loading="profileSaving"
              class="profile-save"
              type="primary"
              @click="saveProfile"
            >
              保存个人信息
            </ElButton>
          </ElForm>
        </template>

        <div class="switch-panel">
          <div>
            <h4>切换账号</h4>
            <p>安全退出当前账号，返回登录页使用其他身份。</p>
          </div>
          <ElButton
            :loading="switchingAccount"
            type="primary"
            plain
            @click="switchAccount"
          >
            切换账号
          </ElButton>
        </div>
      </article>

      <article class="settings-card password-card">
        <div class="card-heading">
          <div>
            <p>SECURITY</p>
            <h3>修改密码</h3>
          </div>
          <span class="security-badge">BCrypt 加密</span>
        </div>

        <ElAlert
          :title="mustChangePassword
            ? '请设置新密码。修改成功后将返回登录页，请使用新密码重新登录。'
            : '密码修改成功后，当前账号已签发的 Token 将全部失效。'"
          :closable="false"
          show-icon
          type="info"
        />

        <ElForm
          ref="formRef"
          class="password-form"
          :model="passwordForm"
          :rules="passwordRules"
          label-position="top"
          size="large"
        >
          <ElFormItem label="当前密码" prop="currentPassword">
            <ElInput
              v-model="passwordForm.currentPassword"
              autocomplete="current-password"
              maxlength="72"
              placeholder="请输入当前密码"
              show-password
              type="password"
            />
          </ElFormItem>
          <ElFormItem label="新密码" prop="newPassword">
            <ElInput
              v-model="passwordForm.newPassword"
              autocomplete="new-password"
              maxlength="72"
              placeholder="8 到 72 个字符"
              show-password
              type="password"
            />
          </ElFormItem>
          <ElFormItem label="确认新密码" prop="confirmPassword">
            <ElInput
              v-model="passwordForm.confirmPassword"
              autocomplete="new-password"
              maxlength="72"
              placeholder="请再次输入新密码"
              show-password
              type="password"
            />
          </ElFormItem>
          <ElButton
            :loading="changingPassword"
            class="change-button"
            type="primary"
            @click="changePassword"
          >
            修改密码
          </ElButton>
        </ElForm>
      </article>
    </section>

    <section class="security-tips">
      <h3>账号安全建议</h3>
      <div class="tip-grid">
        <div>
          <strong>定期更新密码</strong>
          <p>建议不要与其他网站使用相同密码。</p>
        </div>
        <div>
          <strong>切换后重新验证</strong>
          <p>切换账号后必须重新输入目标账号的登录凭据。</p>
        </div>
        <div>
          <strong>异常时立即退出</strong>
          <p>公共电脑使用完毕后应退出当前账号。</p>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.settings-page {
  display: grid;
  gap: 20px;
}

.settings-hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 178px;
  padding: 32px 40px;
  overflow: hidden;
  border-radius: 18px;
  color: #fff;
  background: #5d9fc8;
  box-shadow: 0 18px 40px rgba(28, 91, 128, 0.16);
}

.settings-hero p,
.card-heading p {
  margin: 0 0 8px;
  color: #beddff;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.16em;
}

.settings-hero h2 {
  margin: 0;
  font-size: 30px;
}

.settings-hero span {
  display: block;
  margin-top: 10px;
  color: rgba(255, 255, 255, 0.72);
}

.settings-mark {
  display: grid;
  width: 82px;
  height: 82px;
  place-items: center;
  border: 1px solid rgba(255, 255, 255, 0.22);
  border-radius: 24px;
  background: rgba(255, 255, 255, 0.12);
  font-size: 42px;
  backdrop-filter: blur(10px);
}

.settings-grid {
  display: grid;
  grid-template-columns: minmax(420px, 1fr) minmax(390px, 0.9fr);
  gap: 20px;
}

.settings-grid.single-card {
  grid-template-columns: minmax(0, 760px);
  justify-content: center;
}

.settings-card,
.security-tips {
  border: 1px solid #e7ecf4;
  border-radius: 16px;
  background: var(--app-card);
  box-shadow: 0 8px 24px rgba(22, 53, 97, 0.05);
}

.settings-card {
  padding: 26px;
}

.card-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 22px;
}

.card-heading p {
  color: #3973c5;
}

.card-heading h3 {
  margin: 0;
  color: #1c2e4c;
  font-size: 20px;
}

.profile-identity {
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 14px;
  border: 1px solid #b6d8e9;
  border-radius: 12px;
  background: #d9edf7;
}

.profile-avatar {
  display: grid;
  width: 42px;
  height: 42px;
  flex: 0 0 auto;
  place-items: center;
  border-radius: 12px;
  color: #fff;
  background: #4b8cb5;
  font-weight: 700;
}

.profile-identity strong,
.profile-identity span {
  display: block;
}

.profile-identity strong {
  color: #164b69;
  font-size: 15px;
}

.profile-identity div > span {
  margin-top: 4px;
  color: #648397;
  font-size: 12px;
}

.profile-tip {
  margin: 16px 0 18px;
  color: #668595;
  font-size: 12px;
  line-height: 1.7;
}

.profile-form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 14px;
}

.profile-name-field {
  grid-column: 1 / -1;
}

.profile-form :deep(.el-form-item) {
  margin-bottom: 14px;
}

.profile-form :deep(.el-form-item__label) {
  color: #456b82;
  font-size: 12px;
}

.profile-save {
  width: 100%;
  min-height: 42px;
  border: 0;
  border-radius: 9px;
  background: #4b8cb5;
}

.switch-panel {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  margin-top: 24px;
  padding: 18px;
  border-radius: 12px;
  background: #f4f8ff;
}

.switch-panel h4 {
  margin: 0;
  color: #233b60;
}

.switch-panel p {
  margin: 6px 0 0;
  color: #7d899b;
  font-size: 12px;
  line-height: 1.6;
}

.security-badge {
  padding: 5px 10px;
  border-radius: 999px;
  color: #247fa9;
  background: #e5f7ff;
  font-size: 11px;
  font-weight: 600;
}

.password-form {
  margin-top: 22px;
}

.change-button {
  width: 100%;
  min-height: 46px;
  border: 0;
  border-radius: 10px;
  background: #4b8cb5;
}

.security-tips {
  padding: 24px 26px;
}

.security-tips h3 {
  margin: 0;
  color: #20324e;
  font-size: 16px;
}

.tip-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
  margin-top: 18px;
}

.tip-grid div {
  padding: 16px;
  border-radius: 12px;
  background: #f2fbff;
}

.tip-grid strong {
  color: #31527f;
  font-size: 13px;
}

.tip-grid p {
  margin: 7px 0 0;
  color: #8793a5;
  font-size: 12px;
  line-height: 1.7;
}

@media (max-width: 1180px) {
  .settings-grid {
    grid-template-columns: 1fr;
  }
}
</style>
