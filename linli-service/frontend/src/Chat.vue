<script setup>
import { ref, computed, inject, onMounted, onUnmounted, nextTick } from 'vue'
import {
  ChevronLeft,
  Search,
  Send,
  MessagesSquare,
  ArrowDown,
  CheckCheck,
  Check,
  PencilLine,
  ShieldCheck,
  Trash2,
} from 'lucide-vue-next'
import { send, useAuth, dateTime, warn } from './api'
import MediaImage from './MediaImage.vue'
const me = useAuth().user,
  total = inject('unreadChat')
const people = ref([]),
  peer = ref(null),
  rows = ref([]),
  more = ref(false),
  log = ref(),
  input = ref()
const query = ref(''),
  search = ref(''),
  role = ref(''),
  failed = ref(false),
  busy = ref(false),
  pending = ref(false)
const drafts = ref({}),
  attempts = new Map()
const visible = computed(() =>
  people.value.filter((p) => (!role.value || role.value === p.role) && p.name.includes(search.value)),
)
const label = (p) => (p.role === 'STAFF' ? '社工' : '居民')
const typing = ref(false),
  loading = ref(false)
let signalled = 0
function signal(state) {
  if (!peer.value) return
  const now = Date.now()
  if (state === 'start' ? now - signalled < 2000 : !signalled) return
  signalled = state === 'start' ? now : 0
  send('/chat/' + peer.value.id + '/typing', { state }).catch(() => {})
}
function previewTime(value) {
  if (!value) return ''
  const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date())
  return value.startsWith(today) ? value.slice(11, 16) : value.slice(5, 10)
}
function resume() {
  active()
  if (document.hidden) signal('stop')
  else refresh()
}
let directorySeq = 0,
  threadSeq = 0,
  timer,
  lastAction = Date.now()
function active() {
  lastAction = Date.now()
}
async function directory() {
  const seq = ++directorySeq
  try {
    const data = await send('/chat/people?name=' + encodeURIComponent(search.value))
    if (seq !== directorySeq) return
    people.value = data
    total.value = data.reduce((n, p) => n + Number(p.unread), 0)
    failed.value = false
  } catch {
    if (seq === directorySeq) failed.value = true
  }
}
function greet() {
  drafts.value[peer.value.id] = '你好，'
  input.value.focus()
}
function find() {
  search.value = query.value.trim()
  directory()
}
function back() {
  signal('stop')
  typing.value = false
  loading.value = false
  ++threadSeq
  peer.value = null
  rows.value = []
  pending.value = false
  more.value = false
}
async function open(p) {
  back()
  peer.value = p
  loading.value = true
  await sync(true)
}
const clearDialog = ref()
const clearing = ref(false)
let clearLast
function confirmClear() {
  clearLast = rows.value.at(-1).id
  clearDialog.value.showModal()
}
async function clearHistory() {
  const id = peer.value.id
  clearing.value = true
  try {
    await send('/chat/' + id + '/clear', { last: clearLast })
    clearDialog.value?.close()
    if (peer.value?.id === id) back()
    directory()
  } catch (e) {
    clearDialog.value?.close()
    warn(e.message)
  } finally {
    clearing.value = false
  }
}
function atEnd() {
  const el = log.value
  return el && el.scrollHeight - el.clientHeight - el.scrollTop < 60
}
async function bottom() {
  await nextTick()
  if (log.value) log.value.scrollTop = log.value.scrollHeight
  pending.value = false
}
async function sync(force = false, older = false) {
  if (!peer.value) return
  const id = peer.value.id,
    seq = ++threadSeq
  const path = '/chat/' + id
  try {
    const page = await send(path + (older ? '?before=' + rows.value[0].id : ''))
    if (seq !== threadSeq) return
    loading.value = false
    typing.value = page.typing
    const end = atEnd(),
      height = log.value.scrollHeight
    // A different tab may have cleared part or all of the cached thread.
    if (rows.value.length && BigInt(rows.value[0].id) <= BigInt(page.clearedThrough)) {
      rows.value = rows.value.filter(m => BigInt(m.id) > BigInt(page.clearedThrough))
      more.value = false
      pending.value = false
      if (older) return sync(true)
    }
    const changed = rows.value.at(-1)?.id !== page.records.at(-1)?.id
    const all = new Map(rows.value.map((m) => [m.id, m]))
    for (const m of page.records) all.set(m.id, m)
    if (older || !rows.value.length) more.value = page.more
    // When the tab was asleep for more than one page, keep a contiguous history.
    if (!older && page.more && rows.value.length && !rows.value.some((m) => m.id === page.records[0].id)) {
      all.clear()
      for (const m of page.records) all.set(m.id, m)
      more.value = true
    }
    rows.value = [...all.values()].sort((a, b) => Number(a.id) - Number(b.id))
    await nextTick()
    if (seq !== threadSeq) return
    if (older) log.value.scrollTop += log.value.scrollHeight - height
    else if (force || end) await bottom()
    else if (changed && rows.value.length) pending.value = true
    if (
      !document.hidden &&
      (older || atEnd()) &&
      page.records.some((m) => m.senderId !== me.id && !m.readAt)
    ) {
      await send(path + '/read', { first: page.records[0].id, last: page.records.at(-1).id })
      directory()
    }
  } catch (e) {
    if (seq !== threadSeq) return
    loading.value = false
    if (e.status === 404 || e.status === 403) {
      back()
      warn('联系人当前不可用')
    } else failed.value = true
  }
}
async function submit() {
  if (!peer.value || busy.value) return
  const id = peer.value.id,
    body = drafts.value[id]?.trim()
  if (!body) return
  let attempt = attempts.get(id)
  if (attempt?.body !== body) {
    attempt = { body, requestId: crypto.randomUUID() }
    attempts.set(id, attempt)
  }
  busy.value = true
  signal('stop')
  try {
    await send('/chat/' + id, attempt)
    attempts.delete(id)
    drafts.value[id] = ''
    if (peer.value?.id === id) {
      await sync(true)
      input.value?.focus()
    }
    directory()
  } catch (e) {
    warn(e.message)
  } finally {
    busy.value = false
  }
}
function key(e) {
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
    e.preventDefault()
    submit()
  }
}
function refresh() {
  if (!document.hidden) {
    directory()
    sync()
  }
}
onMounted(() => {
  directory()
  timer = setInterval(() => {
    if (Date.now() - lastAction < 300000) refresh()
  }, 2500)
  window.addEventListener('focus', resume)
  document.addEventListener('visibilitychange', resume)
  window.addEventListener('pointerdown', active)
  window.addEventListener('keydown', active)
})
onUnmounted(() => {
  signal('stop')
  clearInterval(timer)
  directorySeq++
  threadSeq++
  window.removeEventListener('focus', resume)
  document.removeEventListener('visibilitychange', resume)
  window.removeEventListener('pointerdown', active)
  window.removeEventListener('keydown', active)
})
</script>
<template>
  <Teleport to="#page-head" defer>
    <div class="dm-top row">
      <h2>
        邻里私信 <small v-if="total">{{ total }} 条未读</small>
      </h2>
      <RouterLink to="/messages">业务通知</RouterLink>
    </div>
  </Teleport>
  <p v-if="failed" role="alert" class="error">同步失败 <button @click="refresh">重试</button></p>
  <section class="dm panel" :class="{ talking: peer }">
    <aside>
      <form class="dm-search" @submit.prevent="find">
        <input
          type="search"
          placeholder="输入完整姓名"
          aria-label="联系人姓名"
          v-model="query"
          @input="!query && find()"
        />
        <button aria-label="查找联系人"><Search /></button>
      </form>
      <div class="dm-roles">
        <button
          v-for="[k, name] in [
            ['', '全部'],
            ['STAFF', '社工'],
            ['RESIDENT', '居民'],
          ]"
          :aria-pressed="role === k"
          @click="role = k"
        >
          {{ name }}
        </button>
      </div>
      <p class="dm-tip">{{ search ? '搜索结果' : '最近联系与社区社工' }}</p>
      <div class="dm-list">
        <TransitionGroup name="contact">
          <button
            class="person"
            v-for="p in visible"
            :key="p.id"
            :class="{ chosen: peer?.id === p.id }"
            @click="open(p)"
          >
            <MediaImage v-if="p.avatarId" class="face user-avatar" :path="'/avatars/'+p.avatarId" alt=""/>
            <span v-else class="face" :class="p.role">{{ p.name.slice(0, 1) }}</span>
            <span class="person-text"
              ><strong
                >{{ p.name }} <small>{{ label(p) }} · {{ p.id }}</small></strong
              ><small v-if="drafts[p.id]?.trim() && peer?.id !== p.id" class="draft"
                ><PencilLine /> 草稿</small
              >
              <small v-else>{{ p.preview || '发起私信' }}</small></span
            >
            <span class="dm-side"
              ><small>{{ previewTime(p.createdAt) }}</small
              ><b v-if="p.unread" :key="p.unread">{{ p.unread }}</b></span
            >
          </button>
        </TransitionGroup>
        <p v-if="!visible.length" class="empty">
          {{ search ? '没有找到联系人，请核对姓名' : '输入完整姓名查找居民' }}
        </p>
      </div>
    </aside>
    <div v-if="!peer" class="dm-welcome">
      <div class="dm-art"><MessagesSquare /></div>
      <h2>和邻居、社工聊一聊</h2>
      <p>选择联系人，或用完整姓名查找居民。</p>
    </div>
    <section v-else class="thread" :key="peer.id">
      <div class="dm-heading">
        <button @click="back" class="plain" aria-label="返回联系人"><ChevronLeft /></button>
        <MediaImage v-if="peer.avatarId" class="face user-avatar" :path="'/avatars/'+peer.avatarId" alt=""/>
        <span v-else class="face" :class="peer.role">{{ peer.name.slice(0, 1) }}</span>
        <div>
          <h3>{{ peer.name }}</h3>
          <small v-if="typing" class="writing" role="status">对方正在输入<i></i><i></i><i></i></small>
          <small v-else>{{ label(peer) }} · {{ peer.id }}</small>
        </div>
        <button v-if="rows.length" class="plain dm-clear" aria-label="删除聊天记录"
          title="删除聊天记录" :disabled="busy || clearing" @click="confirmClear"><Trash2 /></button>
      </div>
      <dialog ref="clearDialog" aria-labelledby="clear-title" @cancel="clearing && $event.preventDefault()">
        <h3 id="clear-title">删除与{{ peer.name }}的聊天记录？</h3>
        <p>删除后，你将无法再查看这些消息。对方仍可查看自己保留的记录。双方都删除的消息会被永久清除。</p>
        <div class="actions">
          <button autofocus :disabled="clearing" @click="clearDialog.close()">取消</button>
          <button class="dm-confirm" :disabled="clearing" @click="clearHistory">{{ clearing ? '删除中…' : '确认删除' }}</button>
        </div>
      </dialog>
      <div ref="log" role="log" aria-label="聊天记录" class="dm-log" @scroll="atEnd() && (pending = false)">
        <button class="older" v-if="more" @click="sync(false, true)">查看更早消息</button>
        <p v-if="loading" class="empty">正在加载聊天记录…</p>
        <div v-else-if="!rows.length && !failed" class="dm-greeting">
          <ShieldCheck />
          <h3>和{{ peer.name }}打个招呼</h3>
          <small>请勿发送密码、验证码等敏感信息</small>
          <button
            v-if="!drafts[peer.id]"
            @click="greet"
          >
            写一句问候
          </button>
        </div>
        <div v-for="m in rows" :key="m.id" class="dm-msg" :class="{ out: m.senderId === me.id }">
          <div class="dm-body">{{ m.body }}</div>
          <small
            >{{ dateTime(m.createdAt).slice(5) }}
            <span v-if="m.senderId === me.id" class="receipt" :class="{ seen: m.readAt }" :key="m.readAt"
              ><CheckCheck v-if="m.readAt" /><Check v-else />{{ m.readAt ? '已读' : '已发送' }}</span
            ></small
          >
        </div>
      </div>
      <button class="jump" v-if="pending" @click="bottom"><ArrowDown />新消息</button>
      <form class="dm-send" @submit.prevent="submit">
        <textarea
          ref="input"
          v-model="drafts[peer.id]"
          @input="signal($event.target.value.trim() ? 'start' : 'stop')"
          @blur="signal('stop')"
          :readonly="busy"
          aria-label="私信内容"
          placeholder="输入消息…"
          maxlength="1000"
          @keydown="key"
        ></textarea>
        <div class="row">
          <small>{{ drafts[peer.id]?.length || 0 }} / 1000 <span> · Shift + Enter 换行</span></small>
          <button class="primary" :disabled="busy || !drafts[peer.id]?.trim()">
            <Send />{{ busy ? '发送中' : '发送' }}
          </button>
        </div>
      </form>
    </section>
  </section>
</template>
<style>
.dm-top {
  margin-bottom: 16px;
}
.chat-entry {
  background: var(--tint);
  border: 1px solid var(--edge);
  border-radius: var(--r-md);
}
.dm-side {
  display: grid;
  justify-items: end;
  gap: 3px;
}
.dm-side small {
  font-size: 0.8rem;
  font-weight: 400;
}
.person-text .draft,
.receipt,
.writing {
  display: inline-flex;
  gap: 4px;
  align-items: center;
}
.person-text .draft,
.writing,
.receipt.seen {
  color: var(--accent);
}
.draft svg {
  width: 15px;
  height: 15px;
}
.writing i {
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: currentColor;
}
.dm-greeting {
  display: grid;
  justify-items: center;
  gap: 10px;
  text-align: center;
  padding: clamp(12px, 6vh, 60px) 4px;
}
.dm-greeting > svg {
  width: 44px;
  height: 44px;
  color: var(--accent);
  stroke-width: 1.4;
}
.dm-greeting button {
  margin-top: 6px;
}
.dm-art {
  display: grid;
  place-items: center;
  width: 124px;
  height: 124px;
  border-radius: var(--r-lg);
  background: var(--surface);
  box-shadow: var(--shade);
  margin-bottom: 15px;
}
.dm-send:focus-within {
  box-shadow: inset 0 2px var(--accent);
}
.dm-send button.primary:enabled {
  box-shadow: 0 4px 12px color-mix(in srgb, var(--accent) 22%, transparent);
}
.dm-msg .receipt {
  min-width: 3.5rem;
}
.dm-log {
  background-image: radial-gradient(
    ellipse at top right,
    color-mix(in srgb, var(--tint) 65%, transparent),
    transparent 68%
  );
}
.dm-top a,
.chat-entry {
  color: var(--accent);
  display: inline-flex;
  align-items: center;
  min-height: 44px;
}
.chat-entry span,
.person b {
  background: var(--accent);
  color: var(--on-accent);
  font-size: 0.84rem;
  border-radius: var(--r-xs);
  padding: 3px 8px;
}
.dm.panel {
  padding: 0;
  display: grid;
  grid-template-columns: minmax(275px, 31%) minmax(0, 1fr);
  height: clamp(430px, calc(100dvh - 215px), 800px);
  overflow: hidden;
}
.dm aside,
.thread {
  display: flex;
  flex-direction: column;
  min-height: 0;
  min-width: 0;
}
.dm aside {
  border-right: 1px solid var(--line);
  padding: 18px 12px 12px;
}
.dm-search,
.dm-roles,
.dm-heading,
.dm-msg small,
.person {
  display: flex;
  align-items: center;
  gap: 8px;
}
.dm-search button {
  padding: 8px;
}
.dm-roles {
  background: var(--canvas);
  border-radius: var(--r-md);
  margin: 12px 0;
  padding: 4px;
}
.dm-roles button {
  border: none;
  background: none;
  flex: 1;
  padding: 6px 0;
  color: var(--muted);
  font-size: 1rem;
}
.dm-roles button[aria-pressed='true'] {
  color: var(--accent);
  background: var(--surface);
  box-shadow: var(--shade);
}
.dm-tip {
  font-size: 0.9rem;
  margin: 0 8px 6px;
}
.dm-list,
.dm-log {
  overflow-y: auto;
  overscroll-behavior: contain;
  min-height: 0;
  flex: 1;
  padding: 6px;
}
.person {
  border: 0;
  width: 100%;
  text-align: left;
  justify-content: flex-start;
  gap: 12px;
  padding: 13px 10px;
}
.person.chosen {
  background: var(--tint);
}
.person-text {
  min-width: 0;
  flex: 1;
}
.person-text > small,
.person-text strong {
  display: block;
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
}
.person-text small {
  font-weight: 400;
}
.face {
  display: grid;
  place-items: center;
  border-radius: 50%;
  width: 44px;
  height: 44px;
  flex-shrink: 0;
  color: var(--accent);
  background: var(--tint);
  font-weight: bold;
}
.face.STAFF {
  background: var(--accent);
  color: var(--on-accent);
}
.dm-welcome {
  display: grid;
  place-content: center;
  justify-items: center;
  text-align: center;
  gap: 10px;
  padding: 20px;
  background: radial-gradient(ellipse at top, var(--tint), var(--canvas) 75%);
}
.dm-welcome svg {
  width: 72px;
  height: 72px;
  color: var(--accent);
  stroke-width: 1.3;
  margin-bottom: 8px;
}
.thread {
  position: relative;
}
.dm-heading {
  border-bottom: 1px solid var(--line);
  padding: 12px;
  gap: 12px;
}
.dm-heading > div {
  min-width: 0;
  overflow-wrap: anywhere;
}
.dm-clear {
  margin-left: auto;
}
.dm-clear, .dm-confirm {
  color: var(--error);
}
.dm-heading h3 {
  max-height: 3em;
  overflow: auto;
}
.dm-log {
  background: var(--canvas);
  padding: 18px;
  overflow-anchor: none;
}
.older {
  display: flex;
  margin: auto;
}
.dm-msg {
  display: flex;
  flex-direction: column;
  align-items: start;
  margin: 10px 0 18px;
  gap: 5px;
}
.dm-msg.out {
  align-items: end;
}
.dm-body {
  padding: 11px 16px;
  border-radius: var(--r-md) var(--r-md) var(--r-md) 4px;
  max-width: 80%;
  background: var(--surface);
  box-shadow: var(--shade);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  user-select: text;
}
.out .dm-body {
  background: var(--accent);
  color: var(--on-accent);
  border-radius: var(--r-md) var(--r-md) 4px var(--r-md);
}
.dm-msg small {
  font-size: 0.82rem;
  gap: 4px;
}
.dm-msg svg {
  width: 16px;
  height: 16px;
}
.dm-send {
  padding: 12px 18px;
  gap: 8px;
  border-top: 1px solid var(--line);
}
.dm-send textarea {
  resize: none;
  min-height: 60px;
  height: 4rem;
  padding: 6px;
  border: none;
}
.jump {
  position: absolute;
  bottom: 10rem;
  align-self: center;
  box-shadow: var(--shade);
}
@media (max-width: 68rem) {
  .dm.panel {
    height: calc(100dvh - 240px);
    min-height: 390px;
  }
}
@media (max-width: 48rem) {
  .dm.panel {
    grid-template-columns: minmax(0, 1fr);
  }
  .dm.talking aside,
  .dm-welcome,
  .dm-send small span {
    display: none;
  }
  .dm-send,
  .dm-heading,
  .dm-log {
    padding: 10px;
  }
  .dm-heading {
    gap: 6px;
  }
  .dm aside {
    border: none;
  }
  .chat-entry {
    padding-inline: 10px;
  }
}
@media (prefers-reduced-motion: no-preference) {
  .writing i {
    animation: writing-dot 1s ease-in-out infinite;
  }
  .writing i:nth-child(2) {
    animation-delay: 0.15s;
  }
  .writing i:nth-child(3) {
    animation-delay: 0.3s;
  }
  .contact-move,
  .contact-enter-active,
  .contact-leave-active {
    transition:
      opacity 0.18s ease,
      transform 0.24s ease;
  }
  .contact-enter-from,
  .contact-leave-to {
    opacity: 0;
    transform: translateX(-8px);
  }
  .dm-art {
    animation: dm-float 3s ease-in-out 2;
  }
  .receipt.seen,
  .dm-greeting,
  .jump {
    animation: dm-in 0.25s ease-out;
  }
  .dm-send button.primary {
    transition:
      opacity 0.2s ease,
      box-shadow 0.2s ease;
  }
  .chat-entry:hover svg {
    animation: dm-pop 0.35s ease;
  }
  .dm-msg,
  .thread,
  .dm-welcome {
    animation: dm-in 0.24s ease-out;
  }
  .bell b,
  .person b,
  .chat-entry span {
    animation: dm-pop 0.32s ease-out;
  }
  @media (hover: hover) {
    .person:hover,
    .community-links a:hover,
    .chat-entry:hover {
      transform: translateY(-2px);
    }
  }
}
@keyframes writing-dot {
  0%,
  60%,
  100% {
    transform: translateY(0);
  }
  30% {
    transform: translateY(-4px);
  }
}
@keyframes dm-float {
  50% {
    transform: translateY(-6px) rotate(-4deg);
  }
}
@keyframes dm-in {
  from {
    opacity: 0;
    transform: translateY(6px);
  }
}
@keyframes dm-pop {
  from {
    transform: scale(0.7);
  }
  65% {
    transform: scale(1.12);
  }
}
</style>
