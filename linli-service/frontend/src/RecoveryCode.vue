<script setup>
import { ref } from 'vue'
import { send } from './api'
import { KeyRound, X } from 'lucide-vue-next'
const emit = defineEmits(['issued'])
const props = defineProps({ target: Object })
const dialog = ref(),
  password = ref(''),
  code = ref(''),
  error = ref(''),
  busy = ref(false)
function clear() {
  if (code.value) emit('issued')
  code.value = password.value = error.value = ''
}
async function issue() {
  busy.value = true
  try {
    code.value = await send('/me/recovery', { password: password.value, userId: props.target?.id })
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
    password.value = ''
  }
}
</script>
<template>
  <button @click="dialog.showModal()"><KeyRound />{{ target ? '签发恢复码' : '生成密码恢复码' }}</button>
  <dialog ref="dialog" aria-label="密码恢复码" @close="clear" @cancel="busy && $event.preventDefault()">
    <div class="row">
      <h2>{{ target ? '签发临时恢复码' : '密码恢复码' }}</h2>
      <button class="plain" aria-label="关闭恢复码" :disabled="busy" @click="dialog.close()"><X /></button>
    </div>
    <p v-if="target">
      请先当面或回拨登记手机号核验 {{ target.name }}（{{
        target.username
      }}）的身份，仅将恢复码交给本人。有效期 15 分钟。
    </p>
    <p v-else>忘记密码时可凭此码重置。有效期 180 天，请单独妥善保存。</p>
    <template v-if="code"
      ><p>只显示这一次，使用后即失效。</p>
      <output class="recovery-output">{{ code }}</output><button @click="dialog.close()">
        已保存
      </button></template
    >
    <form v-else @submit.prevent="issue">
      <p>生成后原恢复码失效。</p>
      <label
        >{{ target ? '管理员本人密码' : '确认当前密码'
        }}<input type="password" v-model="password" required autocomplete="current-password"
      /></label>
      <div class="error" v-if="error" role="alert">{{ error }}</div>
      <button class="primary" :disabled="busy">{{ target ? '已核验，签发恢复码' : '确认生成' }}</button>
    </form>
  </dialog>
</template>
<style>
.recovery-output {
  display: block;
  user-select: all;
  overflow-wrap: anywhere;
  font-family: monospace;
  padding: 16px;
  background: var(--tint);
  border-radius: var(--r-sm);
  margin: 16px 0;
}
</style>
