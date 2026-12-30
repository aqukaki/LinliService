<script setup>
import { ref, onMounted, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { RefreshCw } from 'lucide-vue-next'
import { send, success } from './api'
import SeniorMode from './SeniorMode.vue'
const props = defineProps({ initial: String }),
  emit = defineEmits(['reset']),
  router = useRouter()
const method = ref('device'),
  phone = ref(''),
  submitted = ref(false)
function choose(value) {
  method.value = value
  error.value = form.code = form.newPassword = confirm.value = phone.value = ''
  if (submitted.value) refresh()
  submitted.value = false
}
const form = reactive({ username: props.initial, code: '', captcha: '', newPassword: '' })
const confirm = ref(''),
  img = ref(''),
  busy = ref(false),
  error = ref('')
async function refresh() {
  if (busy.value) return
  busy.value = true
  form.captcha = ''
  img.value = ''
  try {
    img.value = await send('/auth/captcha', {})
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
async function reset() {
  if (busy.value) return
  if (method.value !== 'callback' && form.newPassword !== confirm.value) {
    error.value = '两次密码不一致'
    return
  }
  busy.value = true
  try {
    error.value = ''
    if (method.value === 'callback') {
      await send('/auth/callback', { username: form.username, phone: phone.value, captcha: form.captcha })
      submitted.value = true
      return
    }
    await send('/auth/reset', { ...form, method: method.value })
    emit('reset', form.username)
    success('密码已更新，请用新密码登录')
    await router.replace('/login')
  } catch (e) {
    error.value = e.message
    busy.value = false
    await refresh()
  } finally {
    busy.value = false
  }
}
onMounted(refresh)
</script>
<template>
  <form class="auth-form reset-form" @submit.prevent="reset">
    <div class="auth-title">
      <h2>找回密码</h2>
      <SeniorMode />
    </div>
    <div class="ways">
      <button
        v-for="(title, key) in { device: '本机找回', code: '使用恢复码', callback: '申请回电' }"
        type="button"
        :key="key"
        :aria-pressed="method === key"
        :disabled="busy"
        @click="choose(key)"
      >
        {{ title }}
      </button>
    </div>
    <p v-if="method === 'device'">
      适用于最近 30 天内在此浏览器勾选自助找回的居民。未开启或换了设备？可申请社区回电。
    </p>
    <p v-else-if="method === 'code'">输入自己保存的恢复码，或社区核实身份后提供的临时码。</p>
    <p v-else>无需提前联系管理员。请填写已启用账号的登记手机号，社区核实身份后会提供临时恢复码。</p>
    <section v-if="submitted" role="status">
      <p>申请已提交。如信息匹配，社区会拨打登记手机号。请保持电话畅通，切勿透露密码。</p>
      <button type="button" @click="choose('code')">已收到临时码</button>
    </section>
    <template v-else>
      <label
        >登录名<input v-model.trim="form.username" required autocomplete="username" maxlength="32"
      /></label>
      <label v-if="method === 'callback'"
        >登记手机号<input v-model.trim="phone" type="tel" pattern="1[0-9]{10}" required autocomplete="tel"
      /></label>
      <label v-if="method === 'code'"
        >一次性恢复码<input v-model.trim="form.code" required maxlength="64" autocomplete="one-time-code"
      /></label>
      <div class="challenge">
        <label
          >图片验证码<input
            v-model.trim="form.captcha"
            required
            maxlength="5"
            pattern="[0-9]{5}"
            placeholder="5 位数字"
            inputmode="numeric"
            autocomplete="off"
        /></label>
        <button type="button" aria-label="刷新图片验证码" :disabled="busy" @click="refresh">
          <img v-if="img" :src="img" alt="验证码图片" /><RefreshCw />换一张
        </button>
      </div>
      <template v-if="method !== 'callback'">
        <label
          >新密码<input
            type="password"
            minlength="8"
            maxlength="64"
            v-model="form.newPassword"
            required
            autocomplete="new-password"
        /></label>
        <label
          >确认新密码<input
            type="password"
            minlength="8"
            maxlength="64"
            v-model="confirm"
            required
            autocomplete="new-password"
        /></label>
      </template>
      <div v-if="error" role="alert" class="error">{{ error }}</div>
      <button class="primary" :disabled="busy || !img">
        {{ method === 'callback' ? '提交回电申请' : '重置密码' }}
      </button>
    </template>
    <RouterLink class="center" to="/login">返回登录</RouterLink>
  </form>
</template>
<style>
.reset-form .ways {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 4px;
}
.reset-form .ways button {
  padding: 6px 2px;
  font-size: 0.9rem;
}
.reset-form .ways [aria-pressed='true'] {
  background: #115a98;
  color: white;
}
.reset-form {
  gap: 13px;
}
.reset-form p {
  margin: 0;
  font-size: 0.95rem;
}
.challenge {
  display: flex;
  align-items: end;
  flex-wrap: wrap;
  gap: 8px;
}
.challenge label {
  flex: 1 1 7rem;
}
.challenge button {
  font-size: 0.9rem;
  padding: 3px 8px;
  gap: 4px;
}
.challenge img {
  width: 124px;
  border-radius: 9px;
}
.challenge svg {
  width: 16px;
}
</style>
