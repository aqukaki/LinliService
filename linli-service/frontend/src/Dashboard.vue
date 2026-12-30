<script setup>
import { onMounted, ref, inject, computed } from 'vue'
import {
  MessageCircle,
  Search,
  Wrench,
  MessagesSquare,
  UserRoundPlus,
  CalendarDays,
  Package,
  Megaphone,
  ChevronRight,
  ClipboardList,
} from 'lucide-vue-next'
import { useAuth, send, dateTime } from './api'
import { useRouter } from 'vue-router'
import { communityServices } from './communityServices'
import CommunityLinks from './CommunityLinks.vue'
import { label } from './labels'
const u = useAuth().user,
  staff = u.role === 'STAFF'
const date = new Intl.DateTimeFormat('zh-CN', {
  month: 'long',
  day: 'numeric',
  weekday: 'long',
  timeZone: 'Asia/Shanghai',
}).format(new Date())
const chat = inject('unreadChat')
const quick = [
  ['便民报修', Wrench, 'repairs', '/tickets?kind=REPAIR', '家里或楼道哪里坏了？', '提交维修需求'],
  ['投诉建议', MessagesSquare, 'feedback', '/tickets?kind=FEEDBACK', '说说你的想法', '反馈社区问题'],
  ['访客预约', UserRoundPlus, 'visits', '/visits?displayStatus=PENDING', '给来访的亲友登记', '登记来访信息'],
  ...(staff
    ? [['闲置物品', Package, 'items', '/items?status=PENDING', '待审核']]
    : [
        ['社区活动', CalendarDays, 'activities', '', '和邻居一起参加活动', '发现身边活动'],
        ['闲置物品', Package, 'items', '', '给闲置好物找个新家', '分享闲置好物'],
        ['社区公告', Megaphone, 'notices', '', '看看小区的新消息', '查看全部通知'],
      ]),
]
function link(k) {
  if (staff) return (k === 'items' ? '/s/items' : '/s/tasks/' + k) + '?status=PENDING'
  if (k === 'notices') return '/r/notices'
  if (['activities', 'items'].includes(k)) return '/r/neighbors/' + k
  return '/r/mine/' + k + '?new=1'
}
const query = ref('')
const router = useRouter()
const community = communityServices(u.role)
const tones = {
  repairs: 'blue',
  feedback: 'teal',
  visits: 'violet',
  activities: 'orange',
  items: 'pink',
  notices: 'blue',
}
function matches({ name, hint, keywords = '' }) {
  const term = query.value.trim()
  return [name, hint, keywords].some(text => text.includes(term))
}
const shownQuick = computed(() =>
  quick
    .map(([name, icon, key, , hint, keywords], index) => ({
      name,
      icon,
      hint,
      keywords,
      to: link(key),
      tone: tones[key],
      count: staff ? (data.value?.counts[index] ?? '—') : null,
    }))
    .filter(matches),
)
const shownCommunity = computed(() => community.filter(matches))
const resultCount = computed(() => shownQuick.value.length + shownCommunity.value.length)
function openMatch() {
  if (resultCount.value === 1) router.push((shownQuick.value[0] ?? shownCommunity.value[0]).to)
}
const data = ref(null),
  error = ref('')
async function load() {
  error.value = ''
  try {
    const [news, repairs, feedback, ...totals] = await Promise.all([
      send('/notices?status=PUBLISHED&size=4'),
      ...['REPAIR', 'FEEDBACK'].map((k) =>
        send('/tickets?size=4&kind=' + k + (staff ? '&status=PROCESSING' : '')),
      ),
      ...(staff
        ? quick.map(([, , k, url]) =>
            send(url + (url.includes('kind=') ? '&status=PENDING' : '') + '&size=1'),
          )
        : []),
    ])
    const tickets = [...repairs.records, ...feedback.records]
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
      .slice(0, 4)
    data.value = {
      news: news.records,
      tickets,
      counts: totals.map((t) => t.total),
    }
  } catch (e) {
    error.value = e.message
  }
}
onMounted(load)
</script>
<template>
  <div class="dashboard">
    <div class="row dash-tools">
      <span class="today"><CalendarDays />{{ date }}</span>
      <div class="actions">
        <RouterLink class="chat-entry" to="/chat">
          <MessageCircle />邻里私信 <span v-if="chat" :key="chat">{{ chat }} 条未读</span>
        </RouterLink>
        <RouterLink class="btn primary" :to="staff ? '/s/tasks/repairs' : '/r/mine'">
          {{ staff ? '进入事项办理' : '查看我的事项' }}<ChevronRight />
        </RouterLink>
      </div>
    </div>
    <div class="hero">
      <img src="/neighborhood.svg" alt="" />
      <h1>{{ staff ? '社区工作台' : '欢迎回家，' + u.name }}</h1>
      <form class="service-search" role="search" @submit.prevent="openMatch">
        <Search aria-hidden="true" />
        <input
          v-model="query"
          type="search"
          aria-label="搜索社区服务"
          placeholder="搜索社区服务"
          autocomplete="off"
          @keydown.esc="query = ''"
        />
        <button v-if="resultCount === 1" class="plain" aria-label="打开匹配的服务"><ChevronRight /></button>
      </form>
    </div>
    <h2 class="service-heading" aria-live="polite">
      {{ query.trim() ? '找到 ' + resultCount + ' 项服务' : staff ? '社区待办与服务' : '常用服务' }}
    </h2>
    <div v-if="resultCount" class="service-grid" :class="{ four: staff }">
      <CommunityLinks quick :links="shownQuick" />
      <CommunityLinks :links="shownCommunity" />
    </div>
    <p v-else class="empty">换个关键词试试<button @click="query = ''">查看全部服务</button></p>
    <div v-if="error" class="error">{{ error }} <button @click="load">重试</button></div>
    <div class="twins" v-else-if="data">
      <section class="panel">
        <div class="row">
          <h3><Megaphone />社区公告</h3>
          <RouterLink :to="staff ? '/s/notices' : '/r/notices'">全部公告 <ChevronRight /></RouterLink>
        </div>
        <RouterLink
          class="line"
          v-for="n in data.news"
          :to="(staff ? '/s' : '/r') + '/notices?id=' + n.id"
        >
          <span>{{ n.title }}</span><small>{{ dateTime(n.publishedAt).slice(5, 10) }}</small>
        </RouterLink>
        <p v-if="!data.news.length" class="empty">暂时没有新公告</p>
      </section>
      <section class="panel">
        <div class="row">
          <h3><ClipboardList />{{ staff ? '处理中工单' : '近期办理' }}</h3>
          <RouterLink :to="staff ? '/s/tasks/repairs?status=PROCESSING' : '/r/mine'"
            >查看事项 <ChevronRight
          /></RouterLink>
        </div>
        <RouterLink
          class="line"
          v-for="t in data.tickets"
          :to="
            (staff ? '/s/tasks/' : '/r/mine/') +
            (t.kind === 'REPAIR' ? 'repairs' : 'feedback') +
            '?id=' +
            t.id
          "
        >
          <span>{{ t.title }}</span><span class="tag" :class="t.status">{{
            label('repairs', t.status)
          }}</span>
        </RouterLink>
        <p v-if="!data.tickets.length" class="empty">
          {{ staff ? '暂无处理中工单' : '提交报修或意见后，可在这里查看进度' }}
        </p>
      </section>
    </div>
  </div>
</template>
<style>
.dashboard {
  max-width: 960px;
  margin: auto;
}
.dash-tools,
.dash-tools .actions {
  gap: 10px;
}
.today,
.dash-tools .actions a {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 0.9375rem;
}
.today {
  color: var(--muted);
}
.dash-tools .actions a {
  padding: 8px 14px;
  font-weight: 500;
}
.dash-tools .chat-entry {
  border: none;
  background: transparent;
  color: var(--ink);
}
.dash-tools .chat-entry:hover {
  background: var(--canvas);
}
.dash-tools svg {
  width: 18px;
  height: 18px;
}
.hero {
  position: relative;
  isolation: isolate;
  margin: 20px auto 28px;
  padding: 30px 4%;
  border-radius: 24px;
  background: linear-gradient(110deg, var(--tint), #fff1d6);
}
@media (prefers-color-scheme: dark) {
  .hero {
    background: linear-gradient(110deg, var(--tint), #393728);
  }
  .hero img, .auth-mark {
    filter: brightness(.82);
  }
}
.hero img {
  position: absolute;
  z-index: -1;
  width: 42%;
  bottom: 0;
  right: 1%;
  max-height: 100%;
}
.hero h1 {
  font-size: 1.875rem;
  margin: 0 0 18px;
  max-width: 58%;
  overflow-wrap: anywhere;
}
.service-search {
  display: flex;
  align-items: center;
  gap: 10px;
  background: var(--surface);
  width: 56%;
  padding: 4px 7px 4px 18px;
  border: 1px solid var(--edge);
  border-radius: var(--r-lg);
  box-shadow:
    0 2px 5px #16161608,
    0 5px 18px #16161608;
  color: var(--muted);
  transition:
    border-color 0.18s,
    box-shadow 0.18s;
}
.service-search:focus-within {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--tint);
  color: var(--accent);
}
.service-search input {
  border: 0;
  outline: none;
  padding-inline: 0 8px;
  min-height: 50px;
}
.service-heading {
  font-size: 1rem;
  font-weight: 600;
}
.twins {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 24px;
}
.twins .panel {
  border: 0;
  box-shadow: none;
  padding: 0;
}
.twins h3 {
  font-size: 1rem;
}
.twins .line {
  padding-block: 14px;
}
.twins h3,
.twins .row a {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}
.twins .row {
  margin-bottom: 10px;
}
.twins svg {
  color: var(--accent);
}
.twins .row a {
  font-size: 0.9375rem;
  gap: 2px;
  min-height: 44px;
}
.twins .line {
  color: var(--ink);
  font-weight: 500;
  min-height: 44px;
}
.twins .line span:first-child {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
@media (max-width: 48rem) {
  .hero {
    margin: 14px auto 22px;
    padding: 20px 14px 14px;
  }
  .hero h1 {
    font-size: 1.25rem;
    min-height: 44px;
    margin: 0 0 12px;
    display: flex;
    align-items: center;
  }
  .hero img {
    bottom: 74px;
    max-height: 72px;
  }
  .service-search {
    width: 100%;
  }
  .service-search input {
    min-height: 44px;
  }
  .dash-tools .actions a {
    padding: 7px 10px;
  }
  .dash-tools .actions {
    gap: 4px;
    justify-content: space-between;
    width: 100%;
  }
  .today {
    display: none;
  }
  .twins {
    grid-template-columns: 1fr;
    gap: 14px;
  }
  .twins .row {
    margin-bottom: 4px;
  }
}
</style>
