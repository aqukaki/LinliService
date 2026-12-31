<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useAuth, send, warn, qs, dateTime, timeText } from './api'
import { Plus, CalendarRange, X } from 'lucide-vue-next'
import Editor from './Editor.vue'
import PageList from './PageList.vue'
const role = useAuth().user.role,
  admin = role === 'ADMIN',
  staff = role === 'STAFF'
const facilityId = ref(''),
  date = ref(''),
  mine = ref(useRoute().query.mine === '1'),
  past = ref(false)
const facilities = ref([]),
  list = ref(),
  edit = ref(),
  dialog = ref(),
  people = ref([]),
  current = ref()
const url = computed(
  () =>
    '/facilities/slots?' +
    qs({
      facilityId: facilityId.value,
      mine: mine.value ? 1 : '',
      past: past.value ? 1 : '',
      from: date.value,
      to: date.value,
    }),
)
async function load() {
  try {
    facilities.value = await send('/facilities')
  } catch (e) {
    warn(e.message)
  }
}
function create() {
  edit.value = {
    title: '新增设施',
    url: '/facilities',
    fields: 'name location',
    custom: { name: ['设施名称', 'text', 80], location: ['所在位置', 'text', 100] },
  }
}
function schedule(f) {
  edit.value = {
    title: '开放时段',
    hint: f.name + '。请使用北京时间，每位居民占一个名额。',
    url: '/facilities/' + f.id + '/slots',
    fields: 'startAt endAt capacity',
    initial: { capacity: 1 },
    custom: { capacity: ['名额', 'number', 500] },
  }
}
function change(s, action, title) {
  edit.value = {
    title,
    url: '/facilities/slots/' + s.id + '/' + action,
    hint:
      s.name +
      '：' +
      dateTime(s.startAt) +
      ' 至 ' +
      dateTime(s.endAt) +
      (action === 'pause' ? '，已预约的名额仍然有效。' : ''),
  }
}
function toggle(f) {
  edit.value = {
    title: f.enabled ? '暂停设施' : '启用设施',
    url: '/facilities/' + f.id + '/status',
    fixed: { status: f.enabled ? 'PAUSED' : 'ACTIVE' },
    hint: f.name + '。暂停后停止新预约，已预约的名额仍然有效。',
  }
}
async function roster(s) {
  try {
    people.value = await send('/facilities/slots/' + s.id + '/roster')
    current.value = s
    dialog.value.showModal()
  } catch (e) {
    warn(e.message)
  }
}
function reset() {
  date.value = ''
  facilityId.value = ''
  list.value.load()
}
function done() {
  edit.value = null
  load()
  list.value?.refresh()
}
onMounted(load)
</script>
<template>
  <Teleport to="#page-head" defer>
    <div class="row">
      <h2>{{ admin ? '公共设施管理' : '公共设施预约' }}</h2>
      <button class="primary" v-if="admin" @click="create"><Plus />新增设施</button>
    </div>
  </Teleport>
  <div class="panel listing">
    <p v-if="!facilities.length" class="empty">
      <CalendarRange />{{ admin ? '请先新增社区公共设施' : '暂无设施，请等待管理员添加' }}
    </p>
    <template v-if="admin || staff">
      <div class="line" v-for="f in facilities" :key="f.id">
        <div>
          <h3>{{ f.name }}</h3>
          <p>{{ f.location }}</p>
        </div>
        <div class="actions">
          <span class="tag">{{ f.enabled ? '使用中' : '暂停中' }}</span>
          <button v-if="admin" @click="toggle(f)">{{ f.enabled ? '暂停设施' : '启用设施' }}</button>
          <button v-else-if="f.enabled" @click="schedule(f)">开放时段</button>
        </div>
      </div>
    </template>
    <template v-if="!admin && facilities.length">
      <div class="tabs" v-if="!staff">
        <button :aria-pressed="!mine" @click="mine = false">可选时段</button>
        <button :aria-pressed="mine" @click="mine = true">我的预约</button>
      </div>
      <h3 v-else class="slot-title">开放记录</h3>
      <div class="filters">
        <select v-model="facilityId" aria-label="选择设施">
          <option value="">全部设施</option>
          <option v-for="f in facilities" :value="f.id">{{ f.name }}</option>
        </select>
        <input type="date" v-model="date" aria-label="预约日期" />
        <button v-if="staff" @click="past = !past">{{ past ? '隐藏已结束' : '含已结束' }}</button>
        <button @click="reset">重置</button>
      </div>
      <PageList :url="url" ref="list" v-slot="{ rows }" :empty="mine ? '暂无预约记录' : '暂无开放时段'">
        <div class="line" v-for="s in rows" :key="s.id">
          <div>
            <h3>{{ s.name }}（{{ s.location }}）</h3>
            <p>
              {{ dateTime(s.startAt) }} 至
              {{
                s.startAt.slice(0, 10) === s.endAt.slice(0, 10)
                  ? timeText(s.endAt)
                  : dateTime(s.endAt)
              }}
            </p>
            <small>已预约 {{ s.booked }} / {{ s.capacity }} 人</small>
          </div>
          <div class="actions">
            <span class="tag" v-if="s.ended">已结束</span>
            <span class="tag" v-else-if="s.started">进行中</span>
            <span class="tag" v-else-if="!s.enabled || !s.facilityEnabled">暂停预约</span>
            <span class="tag" v-else-if="s.booked >= s.capacity">已约满</span>
            <template v-if="staff">
              <button @click="roster(s)">预约名单</button>
              <button
                v-if="!s.started"
                @click="s.enabled ? change(s, 'pause', '暂停预约') : change(s, 'resume', '恢复预约')"
              >
                {{ s.enabled ? '暂停预约' : '恢复预约' }}
              </button>
            </template>
            <template v-else-if="s.bookingStatus === 'BOOKED'"
              ><span>已预约</span
              ><button v-if="!s.started" @click="change(s, 'cancel', '取消预约')">取消预约</button></template
            >
            <template v-else>
              <span v-if="mine && s.bookingStatus === 'CANCELLED'">已取消</span>
              <button
                class="primary"
                v-if="s.enabled && s.facilityEnabled && !s.started && s.booked < s.capacity"
                @click="change(s, 'book', '确认预约')"
              >
                立即预约
              </button>
            </template>
          </div>
        </div>
      </PageList>
    </template>
  </div>
  <dialog ref="dialog" class="detail" aria-label="预约名单">
    <div class="row">
      <h2>预约名单（{{ people.length }} 人）</h2>
      <button class="plain" aria-label="关闭名单" @click="dialog.close()"><X /></button>
    </div>
    <p v-if="current">{{ current.name }}，{{ dateTime(current.startAt) }}</p>
    <div v-for="r in people" class="line">
      {{ r.name }} <small>{{ dateTime(r.createdAt) }} 预约</small>
    </div>
  </dialog>
  <Editor v-if="edit" :edit="edit" @close="edit = null" @done="done" @conflict="list?.refresh()" />
</template>
<style>
.slot-title {
  margin: 24px 0 14px;
}
</style>
