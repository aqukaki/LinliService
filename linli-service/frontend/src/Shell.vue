<script setup>
import PetFace from './PetFace.vue'
import StationCat from './StationCat.vue'
import { pets, pet, setPet } from './pet'
import BellLink from './BellLink.vue'
import Chat from './Chat.vue'
import Messages from './Messages.vue'
import Board from './Board.vue'
import Facilities from './Facilities.vue'
import SeniorMode from './SeniorMode.vue'
import ProfileTools from './ProfileTools.vue'
import MediaImage from './MediaImage.vue'
import RecoveryCode from './RecoveryCode.vue'
import { useAuth, roles, send, success, warn, home } from './api'
import { useRouter, useRoute } from 'vue-router'
import { ref, computed, provide } from 'vue'
import { LogOut, UserRound } from 'lucide-vue-next'
import {
  PanelLeftOpen,
  PanelLeftClose,
  House,
  Users,
  ChartColumn,
  Layers,
  ScrollText,
  ClipboardList,
  HeartHandshake,
  Newspaper,
  CalendarDays,
  Package,
} from 'lucide-vue-next'
import Admin from './Admin.vue'
import Statistics from './Statistics.vue'
import Work from './Work.vue'
import Dashboard from './Dashboard.vue'
import './layout.css'
const auth = useAuth(),
  router = useRouter(),
  u = computed(()=>auth.user),
  route = useRoute()
const collapsed = ref(false)
const unreadChat=ref(0)
provide('unreadChat', unreadChat)
const phone = ref(u.value.phone),
  oldPassword = ref(''),
  newPassword = ref('')
const navs = {
  ADMIN: [
    ['/a', '统计', ChartColumn],
    ['/a/users', '账号', Users],
    ['/a/catalog', '基础数据', Layers],
    ['/a/events', '日志', ScrollText],
  ],
  STAFF: [
    ['/s', '工作台', House],
    ['/s/tasks', '事项办理', ClipboardList],
    ['/s/notices', '公告', Newspaper],
    ['/s/activities', '活动', CalendarDays],
    ['/s/items', '物品', Package],
  ],
  RESIDENT: [
    ['/r', '首页', House],
    ['/r/neighbors', '邻里', HeartHandshake],
    ['/r/mine', '我的事项', ClipboardList],
  ],
}
const nav = computed(() => navs[u.value?.role])
const section = computed(() => route.path.split('/')[2] || '')
async function logout() {
  try {
    await auth.logout()
    await router.replace('/login')
  } catch (e) {
    warn(e.message)
  }
}
async function save() {
  try {
    auth.user = await send('/me', { phone: phone.value, version: auth.user.version }, 'PATCH')
    success('联系电话已更新')
  } catch (e) {
    warn(e.message)
  }
}
async function password() {
  try {
    await send('/me/password', { oldPassword: oldPassword.value, newPassword: newPassword.value })
    auth.user = null
    success('密码已更新，请重新登录')
    await router.replace('/login')
  } catch (e) {
    warn(e.message)
  }
}
</script>
<template>
  <button
    class="plain rail-toggle"
    aria-controls="app-sidebar"
    :aria-expanded="!collapsed"
    :aria-label="collapsed ? '展开侧栏' : '收起侧栏'"
    :title="collapsed ? '展开侧栏' : '收起侧栏'"
    @click="collapsed = !collapsed"
  >
    <PanelLeftOpen v-if="collapsed" />
    <PanelLeftClose v-else />
  </button>
  <header id="app-sidebar" :class="{ collapsed }">
    <div class="wrap bar">
      <RouterLink class="brand" :to="home[u.role]"><img src="/logo.svg?v=garden" alt="" />邻里通</RouterLink>
      <nav aria-label="主导航" v-if="!u.mustChangePassword">
        <RouterLink
          v-for="[path, text, icon] of nav"
          :key="path"
          :to="path"
          :title="text"
          :class="{
            active: route.path === path || (path !== home[u.role] && route.path.startsWith(path + '/')),
          }"
          ><component :is="icon" /><span>{{ text }}</span></RouterLink
        >
      </nav>
      <BellLink v-if="!u.mustChangePassword" />
      <div class="pet-box">
        <StationCat interactive />
        <div class="pet-picker" :style="{ '--index': pets.findIndex(p => p.id === pet) }" role="group" aria-label="选择侧栏小伙伴">
          <button
            v-for="p in pets"
            :key="p.id"
            type="button"
            class="plain"
            :class="{ active: pet === p.id }"
            :aria-label="p.label"
            :aria-pressed="pet === p.id"
            :title="'换成' + p.name"
            @click="setPet(p.id)"
          >
            <svg viewBox="-42 -40 84 72" aria-hidden="true"><PetFace :kind="p.id" /></svg>
          </button>
        </div>
      </div>
      <SeniorMode />
      <RouterLink to="/profile" class="identity" title="个人资料" :aria-label="u.name + '，个人资料'"><MediaImage v-if="u.avatarId" class="user-avatar" :path="'/avatars/'+u.avatarId" alt=""/><UserRound v-else/><span>{{ u.name }}</span></RouterLink>
      <button class="plain" @click="logout" aria-label="退出登录" title="退出登录"><LogOut /></button>
    </div>
  </header>
  <main class="wrap content">
    <div class="page-head" id="page-head">
      <div v-if="['/profile', '/password'].includes($route.path)" class="row">
        <h2>{{ u.mustChangePassword ? '请修改初始密码' : '个人资料' }}</h2>
      </div>
    </div>
    <section v-if="['/profile', '/password'].includes($route.path)" class="panel narrow">
      <p>{{ u.name }} · {{ roles[u.role] }}　{{ u.buildingName }} {{ u.roomNo }}</p>
      <ProfileTools v-if="['RESIDENT','STAFF'].includes(u.role)"/>
      <form v-if="!u.mustChangePassword" @submit.prevent="save">
        <label>联系电话<input v-model="phone" type="tel" pattern="1[0-9]{10}" required /></label
        ><button>保存电话</button>
      </form>
      <form @submit.prevent="password">
        <label
          >原密码<input type="password" required v-model="oldPassword" autocomplete="current-password"
        /></label>
        <label
          >新密码<input
            type="password"
            required
            minlength="8"
            v-model="newPassword"
            autocomplete="new-password"
        /></label>
        <button class="primary">修改密码</button>
      </form>
      <RecoveryCode v-if="!u.mustChangePassword"/>
    </section>
    <Chat v-else-if="route.path === '/chat'" />
    <Messages v-else-if="route.path === '/messages'" />
    <Board v-else-if="['help','lost'].includes(section)" :board="section" :key="route.fullPath" />
    <Facilities v-else-if="section==='facilities'" :key="route.fullPath" />
    <Admin v-else-if="u.role === 'ADMIN' && section" :key="route.path" />
    <Statistics v-else-if="u.role === 'ADMIN'" />
    <Work v-else-if="section" :key="$route.fullPath" />
    <Dashboard v-else />
  </main>
</template>
