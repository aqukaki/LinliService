<script setup>
import StreetScene from './StreetScene.vue'
import SeniorMode from './SeniorMode.vue'
import Forgot from './Forgot.vue'
import { reactive, ref, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { send, useAuth, home, success } from './api'
import { ArrowRight, UserRound, LockKeyhole, Eye, EyeOff } from 'lucide-vue-next'
const auth = useAuth(),
  router = useRouter(),
  route = useRoute()
const trustDevice = ref(false)
const form = reactive({ username: '', password: '' }),
  houses = ref([]),
  error = ref(''),
  busy = ref(false),
  show = ref(false)
watch(
  () => route.path,
  async (p) => {
    error.value = ''
    form.password = ''
    trustDevice.value = false
    show.value = false
    if (p === '/register')
      try {
        houses.value = await send('/public/houses')
      } catch (e) {
        error.value = e.message
      }
  },
  { immediate: true },
)
async function submit() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    if (route.path === '/register') {
      await send('/auth/register', { ...form, trustDevice: trustDevice.value })
      success('已登记，等待社区核对')
      await router.replace('/login')
    } else {
      auth.user = await send('/auth/login', {
        username: form.username,
        password: form.password,
        trustDevice: trustDevice.value,
      })
      await router.replace(home[auth.user.role])
    }
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <main class="welcome">
    <StreetScene class="station">
      <div class="auth-bar">
        <div class="brand"><img src="/logo.svg?v=garden" alt="" />邻里通</div>
        <SeniorMode />
      </div>
      <div class="auth-body">
        <div class="station-copy">
          <h1>好邻居，常来往。</h1>
          <p>从一声问候，认识住在身边的人。</p>
        </div>
        <div class="auth-wrap">
          <Forgot
            v-if="route.path === '/forgot'"
            :initial="form.username"
            @reset="form.username = $event"
          />
          <form v-else class="auth-form" @submit.prevent="submit">
            <div class="auth-title">
              <h2>{{ $route.path === '/register' ? '居民注册' : '欢迎回来' }}</h2>
            </div>
            <p>
              {{
                $route.path === '/register'
                  ? '登记后，请等待社区管理员核对资料。'
                  : '登录邻里通，查看社区动态与办事进度。'
              }}
            </p>
            <label
              >登录名
              <div class="control">
                <UserRound /><input
                  v-model.trim="form.username"
                  aria-label="登录名"
                  required
                  pattern="[A-Za-z0-9_]{4,32}"
                  placeholder="请输入登录名"
                  autocomplete="username"
                  title="4 至 32 位字母、数字或下划线"
                /></div
            ></label>
            <small v-if="$route.path === '/register'">登录名为 4 至 32 位字母、数字或下划线</small>
            <label
              >密码
              <div class="control">
                <LockKeyhole /><input
                  aria-label="密码"
                  v-model="form.password"
                  :type="show ? 'text' : 'password'"
                  required
                  minlength="8"
                  maxlength="64"
                  :placeholder="$route.path === '/login' ? '请输入密码' : '至少 8 位密码'"
                  :autocomplete="$route.path === '/login' ? 'current-password' : 'new-password'"
                /><button
                  type="button"
                  class="plain"
                  @click="show = !show"
                  aria-label="显示或隐藏密码"
                  :aria-pressed="show"
                >
                  <EyeOff v-if="show" /><Eye v-else />
                </button></div
            ></label>
            <template v-if="$route.path === '/register'">
              <label>姓名<input required maxlength="40" v-model.trim="form.name" /></label>
              <label
                >手机号<input required type="tel" pattern="1[0-9]{10}" v-model.trim="form.phone"
              /></label>
              <label
                >房屋<select required v-model="form.houseId">
                  <option v-for="h in houses" :value="h.id">
                    {{ h.buildingName }} · {{ h.roomNo }} 室
                  </option>
                </select></label
              >
            </template>
            <label
              style="
                display: flex;
                flex-direction: row;
                align-items: center;
                gap: 8px;
                font-size: 0.9rem;
              "
            >
              <input
                type="checkbox"
                style="width: 18px; height: 18px; min-height: 0; flex: none"
                v-model="trustDevice"
              />
              居民在此浏览器启用自助找回（30 天）
            </label>
            <small v-if="trustDevice"
              >仅限私人设备。能使用此浏览器的人可重设密码。每个浏览器只保留最近授权的账号。</small
            >
            <div v-if="error" class="error" role="alert">{{ error }}</div>
            <button class="primary full" :disabled="busy">
              {{ busy ? '请稍候…' : $route.path === '/login' ? '登录' : '提交登记' }} <ArrowRight />
            </button>
            <div class="center" v-if="$route.path === '/login'">
              <RouterLink to="/forgot">忘记密码？</RouterLink>　<RouterLink to="/register"
                >居民注册</RouterLink
              >
            </div>
            <div class="center" v-else><RouterLink to="/login">返回登录</RouterLink></div>
          </form>
        </div>
      </div>
    </StreetScene>
  </main>
</template>
