<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import { send, useAuth, dateTime, warn } from './api'
import { dictMap, paths, title, label, actions } from './labels'
import { X, ChevronRight, Clock3 } from 'lucide-vue-next'
import Listing from './Listing.vue'
import Photos from './Photos.vue'
import CommunityLinks from './CommunityLinks.vue'
import Editor from './Editor.vue'
const u = useAuth().user,
  staff = u.role === 'STAFF',
  route = useRoute()
const section = route.path.split('/')[2]
const tabs =
  {
    mine: ['repairs', 'feedback', 'visits', 'enrollments', 'mine', 'intents'],
    tasks: ['repairs', 'feedback', 'visits'],
    neighbors: ['activities', 'items'],
  }[section] || []
const k = route.path.split('/')[3] || tabs[0] || section
const root = staff ? '/s/' : '/r/'
const tabPath = (t) => root + section + '/' + t
const kind = { mine: 'items', intents: 'items', enrollments: 'activities' }[k] || k
const base = paths[kind] || '/' + kind,
  ticket = base === '/tickets'
const create = staff
  ? { notices: '新建公告', activities: '新建活动' }[k]
  : { repairs: '提交报修', feedback: '提交意见', visits: '预约访客', items: '发布物品', mine: '发布物品' }[k]
const list = ref(),
  edit = ref(),
  dialog = ref(),
  detail = ref(),
  related = ref()
const path = computed(() => base + '/' + detail.value?.id)
const badge = (r) => label(k, r.displayStatus || r.phase || r.status)
const config = {
  items: 'name categoryId conditionText description',
  activities: 'title location capacity deadline startAt endAt description',
  visits: 'visitorName visitorPhone startAt endAt purpose',
  notices: 'categoryId title body',
  feedback: 'categoryId title description phone',
  repairs: 'categoryId title location description phone',
}
let detailRequest = 0
async function show(id) {
  const current = ++detailRequest
  try {
    const r = await send(base + '/' + id)
    if (current !== detailRequest || !dialog.value) return
    related.value = null
    detail.value = r
    if (!dialog.value.open) dialog.value.showModal()
    dialog.value.scrollTop = 0
  } catch (e) {
    warn(e.message)
    list.value?.refresh()
  }
}
function close() {
  detailRequest++
  dialog.value?.close()
  detail.value = null
  related.value = null
}
async function write(existing = false) {
  const r = existing ? detail.value : {}
  try {
    const options = {}
    if (dictMap[kind])
      options.categoryId = Object.fromEntries(
        (await send('/options?groupCode=' + dictMap[kind])).map((x) => [x.id, x.name]),
      )
    const resubmit = kind === 'items' && existing
    edit.value = {
      title: existing ? '编辑' + title[kind] : create,
      url: resubmit ? path.value + '/resubmit' : existing ? path.value : base,
      custom: kind === 'items' ? { name: ['物品名称', 'text', 80] } : {},
      fields: config[kind],
      initial: existing ? r : { phone: u.phone },
      options,
      method: existing && !resubmit ? 'PATCH' : 'POST',
      idempotent: ticket || ['items', 'visits'].includes(kind),
      optional: k === 'feedback' ? ['phone'] : [],
      fixed: existing ? { version: r.version } : ticket ? { kind: dictMap[k] } : {},
      hint:
        kind === 'feedback'
          ? '内容仅本人和社区工作人员可见。'
          : kind === 'visits'
            ? '受访房屋 · ' + u.buildingName + ' ' + u.roomNo + '　请使用北京时间。'
            : null,
      submit: existing ? '保存' : '提交',
      photos: !existing && kind !== 'visits' ? base : null,
      created: !existing,
    }
  } catch (e) {
    warn(e.message)
  }
}
function command(action, text, fields = '', extra = {}) {
  edit.value = {
    title: text,
    url: path.value + '/' + action,
    fields,
    fixed: { version: detail.value.version },
    hint: fields ? '' : '请确认' + text + '。',
    ...extra,
  }
}
function ticketAction(action, text) {
  if (action === 'review')
    command(action, text, 'score comment', {
      options: { score: { 1: '1 星', 2: '2 星', 3: '3 星', 4: '4 星', 5: '5 星' } },
      initial: { score: '5' },
      optional: ['comment'],
    })
  else
    command(action, text, ['accept', 'cancel'].includes(action) ? '' : 'note', {
      custom: { note: [text, 'textarea', 1000] },
    })
}
const ticketLabels = {
  accept: '受理',
  return: '退回',
  progress: '追加进展',
  complete: k === 'feedback' ? '答复并办结' : '填写结果并办结',
  review: '评价本次维修',
  cancel: '撤销申请',
}
function choose(r) {
  command('select', '选定申请人', '', {
    hint: '选定 ' + r.name + ' 后，其他申请将变为未选中。双方可在待交接期间查看对方联系电话。',
    fixed: { version: detail.value.version, intentId: r.id },
  })
}
async function checkin(r) {
  try {
    await send(path.value + '/checkin', { enrollmentId: r.id })
    const page = related.value.page
    await show(detail.value.id)
    await loadRelated(page)
  } catch (e) {
    warn(e.message)
  }
}
async function loadRelated(page = 1) {
  try {
    related.value = await send(
      path.value + (kind === 'activities' ? '/enrollments' : '/intents') + '?page=' + page,
    )
  } catch (e) {
    warn(e.message)
  }
}
function review(pass) {
  command('review', pass ? '审核通过' : '驳回申请', pass ? '' : 'note', {
    fixed: { version: detail.value.version, decision: pass ? 'APPROVE' : 'REJECT' },
  })
}
function refreshConflict() {
  list.value?.refresh()
  if (detail.value) show(detail.value.id)
}
async function done(result) {
  const current = edit.value
  edit.value = null
  list.value?.refresh()
  if (current.close) {
    close()
    return
  }
  await show(current.created ? result.id : detail.value.id)
}
function refreshOnFocus() {
  if (edit.value) return
  list.value?.refresh()
  if (detail.value) show(detail.value.id)
}
onUnmounted(() => window.removeEventListener('focus', refreshOnFocus))
onMounted(() => {
  window.addEventListener('focus', refreshOnFocus)
  if (route.query.id) show(route.query.id)
  if (route.query.new && create) write()
})
</script>
<template>
  <div v-if="tabs.length" class="tabs">
    <RouterLink v-for="t in tabs" :to="tabPath(t)" :class="{ active: k === t }">{{ title[t] }}</RouterLink>
  </div>
  <CommunityLinks v-if="section === 'neighbors'" />
  <div class="panel row" v-if="k === 'repairs' && route.query.overdue === '1'">
    等待超过 24 小时的未办结报修 <RouterLink to="/s/tasks/repairs">全部报修</RouterLink>
  </div>
  <Listing ref="list" :kind="k" :create="create" @create="write()" v-slot="{ rows }">
    <div v-for="r in rows" :key="r.id" class="line">
      <div>
        <h3>{{ r.title || r.visitorName || r.name }}</h3>
        <div class="meta">
          <span v-if="ticket">{{ k === 'repairs' ? 'BX' : 'FK' }}-{{ r.id }}</span
          ><span v-if="r.categoryName">{{ r.categoryName }}</span>
          <span v-if="r.location">{{ r.location }}</span><span>{{
            dateTime(r.startAt || r.publishedAt || r.appliedAt || r.createdAt)
          }}</span>
        </div>
        <p v-if="r.overdue || r.reminders">
          <strong v-if="r.overdue" class="late">已超时　</strong
          ><span v-if="r.reminders">催办 {{ r.reminders }} 次</span>
        </p>
        <p v-if="r.cancelReason || r.offlineReason">{{ r.cancelReason || r.offlineReason }}</p>
        <p v-if="r.contact">交接电话 {{ r.contact }}</p>
      </div>
      <div class="actions">
        <span class="tag" :class="r.status">{{ badge(r) }}</span>
        <span v-if="k === 'intents'">{{ label('items', r.itemStatus) }}</span>
        <button
          v-if="k !== 'intents' || r.itemStatus === 'LISTED'"
          @click="show(r.activityId || r.itemId || r.id)"
        >
          查看详情<ChevronRight />
        </button>
      </div>
    </div>
  </Listing>
  <dialog ref="dialog" class="detail" aria-label="事项详情" @cancel="close">
    <template v-if="detail">
      <div class="row">
        <span class="tag" :class="detail.status">{{ badge(detail) }}</span><button
          class="plain"
          aria-label="关闭详情"
          @click="close"
        >
          <X />
        </button>
      </div>
      <h2>{{ detail.title || detail.name || detail.visitorName }}</h2>
      <p v-if="kind === 'visits'">预约单号 YY-{{ detail.id }}</p>
      <div class="meta">
        {{ detail.ticketNo }} {{ detail.categoryName }}
        <span>{{ dateTime(detail.publishedAt || detail.createdAt) }}</span>
      </div>
      <div class="description" v-if="kind !== 'visits'">
        <p v-if="detail.location">地点　{{ detail.location }}</p>
        <p v-if="detail.phone">联系电话　{{ detail.phone }}</p>
        <article>{{ detail.description || detail.body }}</article>
      </div>
      <Photos v-if="kind !== 'visits'" :key="path + ':' + detail.version" :path="path" />
      <div v-if="staff && kind === 'notices'" class="actions">
        <button v-if="detail.status === 'PUBLISHED'" @click="command('withdraw', '撤下公告')">
          撤下公告
        </button>
        <template v-else>
          <button @click="command('delete', '删除公告', '', { close: true })">删除公告</button>
          <button @click="write(true)">编辑</button>
          <button class="primary" @click="command('publish', '发布公告')">发布公告</button>
        </template>
      </div>
      <section v-if="kind === 'visits'">
        <h3>来访时段</h3>
        <p>{{ dateTime(detail.startAt) }} 至 {{ dateTime(detail.endAt) }}</p>
        <p>受访房屋　{{ detail.addressSnapshot }}</p>
        <p>电话　{{ detail.visitorPhone }}</p>
        <p>事由　{{ detail.purpose }}</p>
        <p v-if="detail.reviewNote">审核意见　{{ detail.reviewNote }}</p>
        <div class="actions">
          <template v-if="detail.allowedActions?.includes('review')">
            <button @click="review(false)">驳回</button
            ><button class="primary" @click="review(true)">审核通过</button>
          </template>
          <button v-if="detail.allowedActions?.includes('cancel')" @click="command('cancel', '取消预约')">
            取消预约
          </button>
        </div>
      </section>
      <section v-if="kind === 'activities'">
        <h3>活动安排</h3>
        <p>{{ dateTime(detail.startAt) }} 至 {{ dateTime(detail.endAt) }}</p>
        <p>报名截止　{{ dateTime(detail.deadline) }}</p>
        <p>已报名 {{ detail.enrolled }} / {{ detail.capacity }} 人 · 剩余 {{ detail.remaining }} 个名额</p>
        <p v-if="detail.attendance">
          已签到 {{ detail.attendance.checked }} 人<span v-if="detail.attendance.reviews">
            · 活动评分 {{ Number(detail.attendance.score).toFixed(1) }} / 5</span
          >
        </p>
        <p v-if="detail.checkin">
          已于 {{ dateTime(detail.checkin.checkedAt) }} 签到
          <span v-if="detail.checkin.score">
            · 我的评价 {{ detail.checkin.score }} 星 {{ detail.checkin.comment }}</span
          >
        </p>
        <button
          v-if="detail.phase === 'ENDED' && detail.checkin && !detail.checkin.score"
          @click="ticketAction('review', '评价活动')"
        >
          评价活动
        </button>
        <p v-if="detail.cancelReason">取消原因　{{ detail.cancelReason }}</p>
        <p v-if="detail.enrollmentStatus">我的报名　{{ label(k, detail.enrollmentStatus) }}</p>
        <div class="actions" v-if="staff">
          <template v-if="detail.status === 'DRAFT'"
            ><button @click="write(true)">编辑</button
            ><button class="primary" @click="command('publish', '发布活动')">发布活动</button></template
          >
          <template v-else
            ><button v-if="detail.canCancel" @click="command('cancel', '取消活动', 'reason')">取消活动</button
            ><button class="primary" @click="loadRelated()">报名名单</button></template
          >
        </div>
        <div class="actions" v-else>
          <button
            v-if="['OPEN', 'FULL'].includes(detail.phase) && detail.enrollmentStatus === 'REGISTERED'"
            @click="
              command('enrollments/me/cancel', '取消报名', '', {
                fixed: { version: detail.enrollmentVersion },
              })
            "
          >
            取消报名
          </button>
          <button
            v-else-if="detail.phase === 'OPEN'"
            class="primary"
            @click="command('enrollments', '报名参加')"
          >
            报名参加
          </button>
        </div>
      </section>
      <section v-if="related" class="related">
        <h3>{{ kind === 'items' ? '意向列表' : '报名名单' }} · {{ related.total }}</h3>
        <div v-for="r in related.records" class="line">
          <div>
            <strong>{{ r.name }}</strong>　<span class="tag">{{
              label(kind === 'items' ? 'intents' : kind, r.status)
            }}</span>
            <p>{{ r.message }} {{ r.contact }}</p>
            <p v-if="r.checkedAt">
              已签到 {{ dateTime(r.checkedAt) }} <span v-if="r.score">{{ r.score }} 星 {{ r.comment }}</span>
            </p>
            <button
              v-if="
                kind === 'activities' &&
                detail.phase === 'ONGOING' &&
                r.status === 'REGISTERED' &&
                !r.checkedAt
              "
              @click="checkin(r)"
            >
              登记签到
            </button>
            <small>{{ dateTime(r.registeredAt || r.appliedAt) }}</small>
          </div>
          <button
            v-if="kind === 'items' && detail.status === 'LISTED' && r.status === 'PENDING'"
            @click="choose(r)"
          >
            选定此人
          </button>
        </div>
        <div class="pager">
          <button v-if="related.page > 1" @click="loadRelated(related.page - 1)">上一页</button
          ><button v-if="related.page * 10 < related.total" @click="loadRelated(related.page + 1)">
            下一页
          </button>
        </div>
      </section>
      <section v-if="kind === 'items'">
        <p>发布者　{{ detail.ownerName }}　·　{{ detail.conditionText }}</p>
        <p v-if="detail.reviewNote">审核说明　{{ detail.reviewNote }}</p>
        <p v-if="detail.offlineReason">下架原因　{{ detail.offlineReason }}</p>
        <div class="actions" v-if="staff">
          <template v-if="detail.status === 'PENDING'"
            ><button @click="review(false)">驳回</button
            ><button class="primary" @click="review(true)">审核通过</button></template
          >
          <button
            v-if="['LISTED', 'RESERVED'].includes(detail.status)"
            @click="command('offline', '强制下架', 'reason')"
          >
            强制下架
          </button>
        </div>
        <div class="actions" v-else-if="detail.mine">
          <button
            v-if="['PENDING', 'LISTED'].includes(detail.status)"
            @click="command('offline', '撤下物品')"
          >
            撤下物品
          </button>
          <button v-if="detail.status === 'REJECTED'" @click="write(true)">修改重提</button>
          <button
            v-if="['LISTED', 'RESERVED', 'COMPLETED', 'OFFLINE'].includes(detail.status)"
            @click="loadRelated()"
          >
            查看意向
          </button>
          <button
            v-if="detail.status === 'RESERVED'"
            class="primary"
            @click="command('complete', '确认交接')"
          >
            确认交接
          </button>
        </div>
        <div class="actions" v-else>
          <button
            v-if="detail.intent?.status === 'PENDING'"
            @click="
              command('intents/me/withdraw', '撤回意向', '', { fixed: { version: detail.intent.version } })
            "
          >
            撤回意向
          </button>
          <button
            v-else
            class="primary"
            @click="command('intents', '申请物品', 'message', { optional: ['message'], fixed: {} })"
          >
            申请物品
          </button>
        </div>
      </section>
      <section v-if="ticket">
        <div v-if="detail.review" class="review">
          居民评价　{{ '★'.repeat(detail.review.score) }} {{ detail.review.comment }}
        </div>
        <section v-if="k === 'repairs' && ['PENDING', 'PROCESSING'].includes(detail.status)">
          <strong class="late" v-if="detail.overdue">已超时 · </strong>已催办 {{ detail.reminders }} 次
          <p v-if="!staff">提交满 2 小时可催办，之后每 12 小时可催办一次。</p>
          <button v-if="detail.canRemind" @click="command('remind', '催办')">催办</button>
        </section>
        <h3>办理进度</h3>
        <div class="timeline" v-for="step in [...detail.history].reverse()">
          <Clock3 />
          <div>
            <strong>{{ step.action === 'REVIEW' ? '评价' : actions[step.action] }}</strong>　<small
              >{{ dateTime(step.eventTime) }} · {{ step.actorRole === 'STAFF' ? '社区工作人员' : '居民' }}
              {{ step.actorId ? '#' + step.actorId : '' }}</small
            >
            <p>{{ step.note }}</p>
          </div>
        </div>
        <div class="actions">
          <button
            v-for="a in detail.allowedActions"
            :class="{ primary: !['return', 'cancel', 'progress'].includes(a) }"
            @click="ticketAction(a, ticketLabels[a])"
          >
            {{ ticketLabels[a] }}
          </button>
        </div>
      </section>
    </template>
  </dialog>
  <Editor v-if="edit" :edit="edit" @done="done" @close="edit = null" @conflict="refreshConflict" />
</template>
<style>
.late {
  color: var(--error);
}
.detail {
  width: min(610px, 94vw);
}
.description {
  margin: 20px 0;
  padding: 17px;
  border-radius: var(--r-md);
  background: var(--canvas);
  line-height: 1.8;
}
article,
.timeline p,
.review,
.description p {
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}
article {
  margin-top: 6px;
}
.timeline {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding-top: 17px;
  font-size: 0.875rem;
}
.timeline svg {
  color: var(--accent);
  width: 16px;
}
.timeline p {
  color: var(--ink);
  margin-top: 4px;
}
.review {
  background: color-mix(in srgb, var(--warning) 14%, var(--surface));
  color: var(--warning);
  border-radius: var(--r-md);
  padding: 15px;
  margin-bottom: 18px;
}
</style>
