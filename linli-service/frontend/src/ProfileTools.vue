<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { Camera, UserRound } from 'lucide-vue-next'
import { useAuth, send, warn, success } from './api'
import MediaImage from './MediaImage.vue'
const auth = useAuth(),
  picker = ref(),
  busy = ref(false),
  request = ref(),
  username = ref(auth.user.username),
  password = ref(''),
  name = ref('')
async function load() {
  const me = auth.user
  try {
    const [profile, status] = await Promise.all([send('/me'), send('/me/name-request')])
    if (auth.user === me) {
      auth.user = profile
      request.value = status
    }
  } catch (e) {
    warn(e.message)
  }
}
async function update(kind) {
  if (busy.value) return
  busy.value = true
  try {
    if (kind === 'avatar') {
      const file = picker.value.files[0]
      if (!file) return
      if (file.size > 5242880 || !['image/jpeg', 'image/png'].includes(file.type))
        throw Error('请选择 5 MB 以内的 JPG 或 PNG 图片')
      const data = new FormData()
      data.append('file', file)
      await send('/me/avatar', data)
      success('头像已更新')
    } else if (kind === 'name') {
      request.value = await send('/me/name-request', { name: name.value })
      name.value = ''
      success('已提交，等待管理员审核')
    } else {
      username.value = await send('/me/username', {
        username: username.value,
        password: password.value,
        version: auth.user.version,
      })
      success('登录名已更新，下次请使用新登录名')
    }
    await load()
  } catch (e) {
    warn(e.message)
  } finally {
    busy.value = false
    password.value = ''
    if (picker.value) picker.value.value = ''
  }
}
onMounted(() => {
  load()
  window.addEventListener('focus', load)
})
onUnmounted(() => window.removeEventListener('focus', load))
</script>
<template>
  <div class="profile-photo">
    <MediaImage
      v-if="auth.user.avatarId"
      :key="auth.user.avatarId"
      class="user-avatar"
      :path="'/avatars/' + auth.user.avatarId"
      alt="我的头像"
    />
    <UserRound v-else />
    <div>
      <input
        type="file"
        ref="picker"
        hidden
        aria-label="选择头像"
        accept="image/jpeg,image/png"
        @change="update('avatar')"
      />
      <button :disabled="busy" @click="picker.click()"><Camera />上传头像</button>
      <p>JPG / PNG，最多 5 MB，私信中可见</p>
    </div>
  </div>
  <details class="profile-change">
    <summary>登录名　{{ auth.user.username }}</summary>
    <form @submit.prevent="update('username')">
      <label
        >新登录名<input
          required
          v-model.trim="username"
          pattern="[A-Za-z0-9_]{4,32}"
          maxlength="32"
          autocomplete="username"
      /></label>
      <small>4 至 32 位字母、数字或下划线，字母统一转为小写。</small>
      <label
        >当前密码<input required type="password" v-model="password" autocomplete="current-password"
      /></label>
      <button :disabled="busy || username.toLowerCase() === auth.user.username">保存登录名</button>
    </form>
  </details>
  <details class="profile-change">
    <summary>
      姓名认证　{{ auth.user.name }}
      <span class="tag" v-if="request">{{
        { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }[request.status]
      }}</span>
    </summary>
    <p v-if="request?.status === 'REJECTED'">驳回原因　{{ request.reason }}</p>
    <p v-if="request?.status === 'PENDING'">
      申请改为「{{ request.requestedName }}」，等待管理员核验。<button @click="load">刷新状态</button>
    </p>
    <form v-else @submit.prevent="update('name')">
      <label>新姓名<input required maxlength="40" v-model.trim="name" /></label>
      <small>管理员核验通过后生效，登录名保持不变。</small>
      <button :disabled="busy || !name || name === auth.user.name">申请修改姓名</button>
    </form>
  </details>
</template>
<style>
.user-avatar {
  object-fit: cover;
  border-radius: 50%;
}
.identity .user-avatar {
  width: 36px;
  height: 36px;
}
.profile-photo {
  display: flex;
  align-items: center;
  gap: 16px;
}
.profile-photo > img,
.profile-photo > svg {
  width: 76px;
  height: 76px;
  background: var(--tint);
  border-radius: 50%;
  color: var(--accent);
}
.profile-photo > svg {
  padding: 16px;
}
.profile-photo p {
  font-size: 0.87rem;
  margin-top: 6px;
}
.profile-change {
  border-top: 1px solid var(--line);
  overflow-wrap: anywhere;
}
.profile-change summary {
  cursor: pointer;
  padding: 12px 0;
  font-weight: bold;
  color: var(--accent);
}
.profile-change form {
  gap: 10px;
}
@media (prefers-reduced-motion: no-preference) {
  .profile-photo img,
  .profile-change[open] form {
    animation: dm-in 0.25s ease-out;
  }
}
</style>
