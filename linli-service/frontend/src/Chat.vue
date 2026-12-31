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
  Smile,
  Trash2,
  Users,
  UserPlus,
  X,
  LogOut,
} from 'lucide-vue-next'
import { send, useAuth, dateTime, dateText, timeText, warn, success } from './api'
import MediaImage from './MediaImage.vue'
const me = useAuth().user,
  total = inject('unreadChat')
const people = ref([]),
  groups = ref([]),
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
  attempts = new Map(),
  lastReadMark = new Map()
const keyOf = (p) => (p ? (p.kind === 'group' ? 'g' : 'd') + p.id : '')
const same = (a, b) => !!a && !!b && a.kind === b.kind && a.id === b.id
const visible = computed(() => {
  const term = search.value.toLowerCase()
  const match = (name) => !term || name.toLowerCase().includes(term)
  const list = []
  if (!role.value || role.value === 'GROUP')
    list.push(...groups.value.filter((g) => match(g.name)))
  if (role.value !== 'GROUP')
    list.push(
      ...people.value.filter((p) => (!role.value || role.value === p.role) && match(p.name)),
    )
  return list
})
const label = (p) => (p.role === 'STAFF' ? '社工' : '居民')
const tip = computed(() => {
  if (search.value) return '搜索结果'
  if (role.value === 'GROUP') return '我加入的社群'
  if (role.value === 'STAFF') return '社区社工'
  if (role.value === 'RESIDENT') return '居民联系人'
  return '社群与最近联系'
})
const emptyText = computed(() => {
  if (search.value) return '没有找到匹配的联系人或社群'
  if (role.value === 'GROUP') return me.role === 'STAFF' ? '还没有社群，点击上方创建' : '还没有加入社群'
  return '输入姓名关键词查找居民'
})
const isOwner = computed(
  () => peer.value?.kind === 'group' && String(peer.value.ownerId) === String(me.id),
)
const emojiOpen = ref(false),
  emojiBox = ref(),
  emojiTab = ref('常用')
const emojiGroups = [
  {
    name: '常用',
    items: ['😀', '😂', '🥰', '😍', '😊', '🤔', '😅', '😭', '😡', '👍', '👏', '🙏', '❤️', '🎉', '🌹', '☕'],
  },
  {
    name: '笑脸',
    items: [
      '😀', '😃', '😄', '😁', '😆', '😅', '🤣', '😂', '🙂', '🙃', '😉', '😊', '😇', '🥰', '😍', '🤩',
      '😘', '😋', '😛', '😜', '🤪', '🤨', '🧐', '🤓', '😎', '🥳', '😏', '😒', '😞', '😔', '😟', '😕',
      '😣', '😖', '😫', '😩', '🥺', '😢', '😭', '😤', '😠', '😡', '🤯', '😳', '🥵', '🥶', '😱', '😨',
      '😰', '😥', '😓', '🤗', '🤔', '🤭', '🤫', '😶', '😐', '😑', '😬', '🙄', '😮', '😲', '🥱', '😴',
      '🤤', '😪', '😵', '🤢', '🤮', '🤧', '😷', '🤒', '🤕', '🤑', '🤠', '😈', '👿', '👻', '💀', '🤖',
    ],
  },
  {
    name: '手势',
    items: [
      '👍', '👎', '👌', '✌️', '🤞', '🤟', '🤘', '🤙', '👈', '👉', '👆', '👇', '☝️', '👋', '🤚', '✋',
      '🤝', '🙏', '👏', '🙌', '👐', '💪', '❤️', '🧡', '💛', '💚', '💙', '💜', '🤍', '💔', '💕', '💖',
      '✨', '🎉', '🎊', '🌹', '🌸', '🌺', '🌻', '🍀',
    ],
  },
  {
    name: '颜文字',
    items: [
      '(＾▽＾)', '(≧▽≦)', '(￣▽￣)', '(๑•̀ㅂ•́)و✧', '(づ｡◕‿‿◕｡)づ', '(｡•́︿•̀｡)', '(╥﹏╥)',
      '(；´д｀)', '(°ロ°)', '(ง •̀_•́)ง', '(ノ◕ヮ◕)ノ*:･ﾟ✧', '(╯°□°）╯︵ ┻━┻',
    ],
  },
]
const emojiItems = computed(
  () => emojiGroups.find((g) => g.name === emojiTab.value)?.items || [],
)
const typing = ref(false),
  loading = ref(false)
let signalled = 0
function signal(state) {
  if (!peer.value || peer.value.kind === 'group') return
  const now = Date.now()
  if (state === 'start' ? now - signalled < 2000 : !signalled) return
  signalled = state === 'start' ? now : 0
  send('/chat/' + peer.value.id + '/typing', { state }).catch(() => {})
}
function previewTime(value) {
  if (!value) return ''
  const day = dateText(value)
  return day === '今天' ? timeText(value) : day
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
    const [data, groupData] = await Promise.all([
      send('/chat/people?name=' + encodeURIComponent(search.value)),
      send('/chat/groups'),
    ])
    if (seq !== directorySeq) return
    people.value = data.map((p) => ({ ...p, kind: 'person' }))
    groups.value = groupData.map((g) => ({ ...g, kind: 'group' }))
    if (peer.value?.kind === 'group') {
      const fresh = groups.value.find((g) => g.id === peer.value.id)
      if (fresh) Object.assign(peer.value, fresh)
    }
    total.value = [...people.value, ...groups.value].reduce(
      (n, p) => n + Number(p.unread || 0),
      0,
    )
    failed.value = false
  } catch {
    if (seq === directorySeq) failed.value = true
  }
}
function greet() {
  drafts.value[keyOf(peer.value)] = '你好，'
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
  emojiOpen.value = false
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
const dissolveDialog = ref()
const leaveDialog = ref()
const dissolving = ref(false)
const leaving = ref(false)
function confirmLeave() {
  membersDialog.value?.close()
  leaveDialog.value?.showModal()
}
async function leaveGroup() {
  const current = peer.value
  if (!current || current.kind !== 'group' || leaving.value) return
  leaving.value = true
  try {
    await send('/chat/groups/' + current.id + '/members/me', {}, 'DELETE')
    leaveDialog.value?.close()
    delete drafts.value[keyOf(current)]
    if (same(peer.value, current)) back()
    success('已退出群聊')
    directory()
  } catch (e) {
    leaveDialog.value?.close()
    warn(e.message)
  } finally {
    leaving.value = false
  }
}
function confirmDissolve() {
  dissolveDialog.value.showModal()
}
async function dissolveGroup() {
  const current = peer.value
  if (!current || current.kind !== 'group' || dissolving.value) return
  dissolving.value = true
  try {
    await send('/chat/groups/' + current.id, {}, 'DELETE')
    dissolveDialog.value?.close()
    delete drafts.value[keyOf(current)]
    if (same(peer.value, current)) back()
    success('社群已解散')
    directory()
  } catch (e) {
    dissolveDialog.value?.close()
    warn(e.message)
  } finally {
    dissolving.value = false
  }
}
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
  const current = peer.value,
    group = current.kind === 'group',
    seq = ++threadSeq
  const path = group ? '/chat/groups/' + current.id : '/chat/' + current.id
  try {
    const page = await send(path + (older ? '?before=' + rows.value[0].id : ''))
    if (seq !== threadSeq) return
    loading.value = false
    if (!group) typing.value = page.typing
    const end = atEnd(),
      height = log.value.scrollHeight
    // A different tab may have cleared part or all of the cached thread.
    if (!group && rows.value.length && BigInt(rows.value[0].id) <= BigInt(page.clearedThrough)) {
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
    if (group) {
      const lastMsg = page.records.at(-1)
      if (
        !older &&
        !document.hidden &&
        atEnd() &&
        lastMsg &&
        BigInt(lastMsg.id) > BigInt(lastReadMark.get(current.id) || 0)
      ) {
        await send(path + '/read', { last: lastMsg.id })
        lastReadMark.set(current.id, lastMsg.id)
        const entry = groups.value.find((g) => g.id === current.id)
        if (entry) entry.unread = 0
        if (peer.value && same(peer.value, current)) peer.value.unread = 0
        directory()
      }
    } else if (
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
      warn(group ? '社群当前不可用' : '联系人当前不可用')
    } else failed.value = true
  }
}
async function submit() {
  if (!peer.value || busy.value) return
  const key = keyOf(peer.value),
    body = drafts.value[key]?.trim()
  if (!body) return
  let attempt = attempts.get(key)
  if (attempt?.body !== body) {
    attempt = { body, requestId: crypto.randomUUID() }
    attempts.set(key, attempt)
  }
  busy.value = true
  emojiOpen.value = false
  signal('stop')
  try {
    await send(peer.value.kind === 'group' ? '/chat/groups/' + peer.value.id : '/chat/' + peer.value.id, attempt)
    attempts.delete(key)
    drafts.value[key] = ''
    if (keyOf(peer.value) === key) {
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
function insertEmoji(text) {
  if (!peer.value) return
  const key = keyOf(peer.value),
    current = drafts.value[key] || '',
    el = input.value,
    start = el?.selectionStart ?? current.length,
    end = el?.selectionEnd ?? current.length,
    next = current.slice(0, start) + text + current.slice(end)
  if (next.length > 1000) {
    warn('单条消息最多 1000 个字符')
    return
  }
  drafts.value[key] = next
  const caret = start + text.length
  nextTick(() => {
    input.value?.focus()
    input.value?.setSelectionRange(caret, caret)
  })
  if (next.trim()) signal('start')
}
function away(e) {
  if (emojiOpen.value && emojiBox.value && !emojiBox.value.contains(e.target)) emojiOpen.value = false
}
const createDialog = ref(),
  createName = ref(''),
  createQuery = ref(''),
  createResults = ref([]),
  createSelected = ref([]),
  creating = ref(false)
let createSeq = 0
async function searchCreate() {
  const seq = ++createSeq
  try {
    const data = await send('/chat/people?name=' + encodeURIComponent(createQuery.value.trim()))
    if (seq === createSeq) createResults.value = data
  } catch (e) {
    warn(e.message)
  }
}
function toggle(list, p) {
  const i = list.findIndex((x) => x.id === p.id)
  if (i >= 0) list.splice(i, 1)
  else list.push(p)
}
function openCreate() {
  createName.value = ''
  createQuery.value = ''
  createResults.value = []
  createSelected.value = []
  createDialog.value.showModal()
  searchCreate()
}
async function createGroup() {
  const name = createName.value.trim()
  if (!name || creating.value) return
  creating.value = true
  try {
    const id = await send('/chat/groups', {
      name,
      members: createSelected.value.map((p) => p.id).join(','),
    })
    createDialog.value.close()
    success('社群已创建')
    await directory()
    const created = groups.value.find((g) => g.id === id)
    if (created) await open(created)
  } catch (e) {
    warn(e.message)
  } finally {
    creating.value = false
  }
}
const membersDialog = ref(),
  memberInfo = ref(null),
  inviteQuery = ref(''),
  inviteResults = ref([]),
  inviteSelected = ref([]),
  inviting = ref(false),
  memberLoading = ref(false)
let inviteSeq = 0
const inviteCandidates = computed(() => {
  const taken = new Set([
    ...(memberInfo.value?.members || []).map((m) => m.id),
    ...inviteSelected.value.map((p) => p.id),
  ])
  return inviteResults.value.filter((p) => !taken.has(p.id))
})
async function loadMembers() {
  if (!peer.value || peer.value.kind !== 'group') return
  memberLoading.value = true
  try {
    const info = await send('/chat/groups/' + peer.value.id + '/members')
    memberInfo.value = info
    const fresh = groups.value.find((g) => g.id === peer.value.id)
    if (fresh && fresh.memberCount !== info.members.length) {
      fresh.memberCount = info.members.length
      if (peer.value) peer.value.memberCount = info.members.length
    }
  } catch (e) {
    warn(e.message)
  } finally {
    memberLoading.value = false
  }
}
async function searchInvite() {
  const seq = ++inviteSeq
  try {
    const data = await send('/chat/people?name=' + encodeURIComponent(inviteQuery.value.trim()))
    if (seq === inviteSeq) inviteResults.value = data
  } catch (e) {
    warn(e.message)
  }
}
async function openMembers() {
  if (!peer.value || peer.value.kind !== 'group') return
  memberInfo.value = { members: [], name: peer.value.name, ownerId: peer.value.ownerId }
  inviteQuery.value = ''
  inviteResults.value = []
  inviteSelected.value = []
  membersDialog.value.showModal()
  await loadMembers()
  if (isOwner.value) searchInvite()
}
function resetInvite() {
  inviteQuery.value = ''
  inviteResults.value = []
  inviteSelected.value = []
}
async function invite() {
  if (!peer.value || !inviteSelected.value.length || inviting.value) return
  inviting.value = true
  try {
    await send('/chat/groups/' + peer.value.id + '/members', {
      members: inviteSelected.value.map((p) => p.id).join(','),
    })
    success('已邀请成员')
    inviteSelected.value = []
    await Promise.all([loadMembers(), directory()])
  } catch (e) {
    warn(e.message)
  } finally {
    inviting.value = false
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
  window.addEventListener('pointerdown', away)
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
  window.removeEventListener('pointerdown', away)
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
          placeholder="输入姓名关键词"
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
            ['GROUP', '社群'],
          ]"
          :aria-pressed="role === k"
          @click="role = k"
        >
          {{ name }}
        </button>
      </div>
      <button v-if="me.role === 'STAFF'" type="button" class="dm-new" @click="openCreate">
        <UserPlus />创建社群
      </button>
      <p class="dm-tip">{{ tip }}</p>
      <div class="dm-list">
        <TransitionGroup name="contact">
          <button
            class="person"
            v-for="p in visible"
            :key="p.kind + '-' + p.id"
            :class="{ chosen: same(peer, p) }"
            @click="open(p)"
          >
            <span v-if="p.kind === 'group'" class="face group">群</span>
            <MediaImage
              v-else-if="p.avatarId"
              class="face user-avatar"
              :path="'/avatars/' + p.avatarId"
              alt=""
            />
            <span v-else class="face" :class="p.role">{{ p.name.slice(0, 1) }}</span>
            <span class="person-text"
              ><strong class="person-name-row"
                ><span class="person-name">{{ p.name }}</span
                ><small v-if="p.kind === 'group'">社群 {{ p.memberCount }} 人</small
                ><span v-else class="dm-role" :class="p.role">{{ label(p) }}</span></strong
              ><small v-if="drafts[keyOf(p)]?.trim() && !same(peer, p)" class="draft"
                ><PencilLine /> 草稿</small
              >
              <small v-else-if="p.kind === 'group'">{{
                p.preview ? (p.senderName ? p.senderName + '：' : '') + p.preview : '还没有消息'
              }}</small>
              <small v-else>{{ p.preview || '发起私信' }}</small></span
            >
            <span class="dm-side"
              ><small>{{ previewTime(p.createdAt) }}</small
              ><b v-if="p.unread" :key="p.unread">{{ p.unread }}</b></span
            >
          </button>
        </TransitionGroup>
        <p v-if="!visible.length" class="empty">
          {{ emptyText }}
        </p>
      </div>
    </aside>
    <div v-if="!peer" class="dm-welcome">
      <div class="dm-art"><MessagesSquare /></div>
      <h2>和邻居、社工聊一聊</h2>
      <p>选择联系人或社群，或用姓名关键词查找居民。</p>
    </div>
    <section v-else class="thread" :key="keyOf(peer)">
      <div class="dm-heading">
        <button @click="back" class="plain" aria-label="返回联系人"><ChevronLeft /></button>
        <template v-if="peer.kind === 'group'">
          <span class="face group">群</span>
          <div>
            <h3>{{ peer.name }}</h3>
            <small>社群 {{ peer.memberCount }} 人</small>
          </div>
          <button class="plain dm-members" aria-label="社群成员" title="社群成员" @click="openMembers">
            <Users />
          </button>
          <button
            v-if="!isOwner"
            class="plain dm-leave"
            aria-label="退出群聊"
            title="退出群聊"
            :disabled="leaving"
            @click="confirmLeave"
          >
            <LogOut />
          </button>
          <button
            v-if="isOwner"
            class="plain dm-dissolve"
            aria-label="解散社群"
            title="解散社群"
            :disabled="dissolving"
            @click="confirmDissolve"
          >
            <Trash2 />
          </button>
        </template>
        <template v-else>
          <MediaImage
            v-if="peer.avatarId"
            class="face user-avatar"
            :path="'/avatars/' + peer.avatarId"
            alt=""
          />
          <span v-else class="face" :class="peer.role">{{ peer.name.slice(0, 1) }}</span>
          <div>
            <h3>{{ peer.name }}</h3>
            <small v-if="typing" class="writing" role="status">对方正在输入<i></i><i></i><i></i></small>
            <small v-else class="dm-role-line"
              ><span class="dm-role" :class="peer.role">{{ label(peer) }}</span></small
            >
          </div>
          <button
            v-if="rows.length"
            class="plain dm-clear"
            aria-label="删除聊天记录"
            title="删除聊天记录"
            :disabled="busy || clearing"
            @click="confirmClear"
          >
            <Trash2 />
          </button>
        </template>
      </div>
      <dialog
        v-if="peer.kind !== 'group'"
        ref="clearDialog"
        aria-labelledby="clear-title"
        @cancel="clearing && $event.preventDefault()"
      >
        <h3 id="clear-title">删除与{{ peer.name }}的聊天记录？</h3>
        <p>删除后，你将无法再查看这些消息。对方仍可查看自己保留的记录。双方都删除的消息会被永久清除。</p>
        <div class="actions">
          <button autofocus :disabled="clearing" @click="clearDialog.close()">取消</button>
          <button class="dm-confirm" :disabled="clearing" @click="clearHistory">{{ clearing ? '删除中…' : '确认删除' }}</button>
        </div>
      </dialog>
      <dialog
        v-if="peer.kind === 'group' && isOwner"
        ref="dissolveDialog"
        aria-labelledby="dissolve-title"
        @cancel="dissolving && $event.preventDefault()"
      >
        <h3 id="dissolve-title">解散社群「{{ peer.name }}」？</h3>
        <p>解散后所有成员将无法继续查看和发送消息，社群内的聊天记录会被永久清除，且无法恢复。</p>
        <div class="actions">
          <button autofocus :disabled="dissolving" @click="dissolveDialog.close()">取消</button>
          <button class="dm-confirm" :disabled="dissolving" @click="dissolveGroup">
            {{ dissolving ? '解散中…' : '确认解散' }}
          </button>
        </div>
      </dialog>
      <dialog
        v-if="peer.kind === 'group' && !isOwner"
        ref="leaveDialog"
        aria-labelledby="leave-title"
        @cancel="leaving && $event.preventDefault()"
      >
        <h3 id="leave-title">退出群聊「{{ peer.name }}」？</h3>
        <p>退出后将不再接收该社群的消息，社群记录也不再可见。其他成员仍可继续查看和发送消息。</p>
        <div class="actions">
          <button autofocus :disabled="leaving" @click="leaveDialog.close()">取消</button>
          <button class="dm-confirm" :disabled="leaving" @click="leaveGroup">
            {{ leaving ? '退出中…' : '确认退出' }}
          </button>
        </div>
      </dialog>
      <div ref="log" role="log" aria-label="聊天记录" class="dm-log" @scroll="atEnd() && (pending = false)">
        <button class="older" v-if="more" @click="sync(false, true)">查看更早消息</button>
        <p v-if="loading" class="empty">正在加载聊天记录…</p>
        <div v-else-if="!rows.length && !failed" class="dm-greeting">
          <ShieldCheck />
          <h3>{{ peer.kind === 'group' ? '在' + peer.name + '里打个招呼' : '和' + peer.name + '打个招呼' }}</h3>
          <small>请勿发送密码、验证码等敏感信息</small>
          <button
            v-if="!drafts[keyOf(peer)]"
            @click="greet"
          >
            写一句问候
          </button>
        </div>
        <div
          v-for="m in rows"
          :key="m.id"
          class="dm-msg"
          :class="{ out: m.senderId === me.id, grouped: peer.kind === 'group' }"
        >
          <template v-if="peer.kind === 'group'">
            <MediaImage
              v-if="m.senderAvatarId"
              class="face user-avatar dm-avatar"
              :path="'/avatars/' + m.senderAvatarId"
              alt=""
            />
            <span v-else class="face dm-avatar" :class="m.senderRole">{{
              m.senderName?.slice(0, 1)
            }}</span>
            <div class="dm-msg-main">
              <small class="dm-sender">{{ m.senderName }}</small>
              <div class="dm-body">{{ m.body }}</div>
              <small>{{ dateTime(m.createdAt) }}</small>
            </div>
          </template>
          <template v-else>
            <div class="dm-body">{{ m.body }}</div>
            <small
              >{{ dateTime(m.createdAt) }}
              <span
                v-if="m.senderId === me.id"
                class="receipt"
                :class="{ seen: m.readAt }"
                :key="m.readAt"
                ><CheckCheck v-if="m.readAt" /><Check v-else />{{ m.readAt ? '已读' : '已发送' }}</span
              ></small
            >
          </template>
        </div>
      </div>
      <button class="jump" v-if="pending" @click="bottom"><ArrowDown />新消息</button>
      <form
        ref="emojiBox"
        class="dm-send"
        @submit.prevent="submit"
        @keydown.esc="emojiOpen = false"
      >
        <textarea
          ref="input"
          v-model="drafts[keyOf(peer)]"
          @input="signal($event.target.value.trim() ? 'start' : 'stop')"
          @blur="signal('stop')"
          :readonly="busy"
          :aria-label="peer.kind === 'group' ? '社群消息' : '私信内容'"
          :placeholder="peer.kind === 'group' ? '输入社群消息…' : '输入消息…'"
          maxlength="1000"
          @keydown="key"
        ></textarea>
        <div class="dm-toolbar">
          <button
            type="button"
            class="plain dm-emoji-toggle"
            :disabled="busy"
            :aria-expanded="emojiOpen"
            aria-label="表情"
            title="表情"
            @click="emojiOpen = !emojiOpen"
          >
            <Smile />
          </button>
          <small
            >{{ drafts[keyOf(peer)]?.length || 0 }} / 1000<span>，Shift + Enter 换行</span></small
          >
          <button class="primary" :disabled="busy || !drafts[keyOf(peer)]?.trim()">
            <Send />{{ busy ? '发送中' : '发送' }}
          </button>
        </div>
        <div v-if="emojiOpen" class="dm-emoji-panel" role="group" aria-label="选择表情">
          <div class="dm-emoji-tabs">
            <button
              v-for="g in emojiGroups"
              :key="g.name"
              type="button"
              :aria-pressed="emojiTab === g.name"
              @click="emojiTab = g.name"
            >
              {{ g.name }}
            </button>
          </div>
          <div class="dm-emoji-grid" :class="{ text: emojiTab === '颜文字' }">
            <button
              v-for="item in emojiItems"
              :key="item"
              type="button"
              :class="{ text: emojiTab === '颜文字' }"
              :aria-label="'插入 ' + item"
              :title="item"
              @mousedown.prevent
              @click="insertEmoji(item)"
            >
              {{ item }}
            </button>
          </div>
        </div>
      </form>
    </section>
  </section>
  <dialog
    ref="createDialog"
    class="dm-dialog"
    aria-labelledby="create-group-title"
    @cancel="creating && $event.preventDefault()"
  >
    <div class="row">
      <h3 id="create-group-title">创建社群</h3>
      <button type="button" class="plain" aria-label="关闭创建社群" @click="createDialog.close()"><X /></button>
    </div>
    <form @submit.prevent="createGroup">
      <label>社群名称<input v-model="createName" maxlength="40" required placeholder="例如：1 栋邻里互助群" /></label>
      <fieldset class="dm-pick">
        <legend>邀请成员（可选）</legend>
        <div v-if="createSelected.length" class="dm-chips">
          <span v-for="p in createSelected" :key="p.id" class="dm-chip"
            >{{ p.name
            }}<button type="button" class="plain" :aria-label="'移除' + p.name" @click="toggle(createSelected, p)"><X /></button></span
          >
        </div>
        <input
          type="search"
          v-model="createQuery"
          placeholder="搜索姓名"
          aria-label="搜索要邀请的成员"
          @input="searchCreate"
        />
        <div class="dm-candidates">
          <button
            type="button"
            class="dm-candidate"
            v-for="p in createResults.filter((p) => !createSelected.some((x) => x.id === p.id))"
            :key="p.id"
            @click="toggle(createSelected, p)"
          >
            <span class="face" :class="p.role">{{ p.name.slice(0, 1) }}</span>
            <span class="dm-person-line"
              ><span class="person-name">{{ p.name }}</span
              ><span class="dm-role" :class="p.role">{{ label(p) }}</span></span
            >
          </button>
          <p v-if="!createResults.length" class="empty">输入姓名关键词搜索可邀请的居民或社工</p>
        </div>
      </fieldset>
      <div class="actions">
        <button type="button" :disabled="creating" @click="createDialog.close()">取消</button>
        <button class="primary" :disabled="creating || !createName.trim()">
          {{ creating ? '创建中…' : '创建' }}
        </button>
      </div>
    </form>
  </dialog>
  <dialog
    ref="membersDialog"
    class="dm-dialog"
    aria-labelledby="members-title"
    @close="resetInvite"
  >
    <div class="row">
      <h3 id="members-title">{{ peer?.name }}的成员</h3>
      <button type="button" class="plain" aria-label="关闭社群成员" @click="membersDialog.close()"><X /></button>
    </div>
    <p v-if="memberLoading && !memberInfo?.members?.length" class="empty">正在加载成员…</p>
    <ul class="dm-member-list">
      <li v-for="m in memberInfo?.members || []" :key="m.id">
        <MediaImage v-if="m.avatarId" class="face user-avatar" :path="'/avatars/' + m.avatarId" alt="" />
        <span v-else class="face" :class="m.role">{{ m.name.slice(0, 1) }}</span>
        <span class="dm-person-line"
          ><span class="person-name">{{ m.name }}</span
          ><span class="dm-role" :class="m.role">{{ label(m) }}</span
          ><small v-if="String(m.id) === String(memberInfo?.ownerId)" class="dm-owner">群主</small></span
        >
      </li>
    </ul>
    <form v-if="isOwner" class="dm-invite" @submit.prevent="invite">
      <h4>邀请成员</h4>
      <p class="dm-note">邀请后对方可在邻里私信中看到并加入交流。</p>
      <div v-if="inviteSelected.length" class="dm-chips">
        <span v-for="p in inviteSelected" :key="p.id" class="dm-chip"
          >{{ p.name
          }}<button type="button" class="plain" :aria-label="'移除' + p.name" @click="toggle(inviteSelected, p)"><X /></button></span
        >
      </div>
      <input
        type="search"
        v-model="inviteQuery"
        placeholder="搜索姓名"
        aria-label="搜索要邀请的成员"
        @input="searchInvite"
      />
      <div class="dm-candidates">
        <button
          type="button"
          class="dm-candidate"
          v-for="p in inviteCandidates"
          :key="p.id"
          @click="toggle(inviteSelected, p)"
        >
          <span class="face" :class="p.role">{{ p.name.slice(0, 1) }}</span>
          <span class="dm-person-line"
            ><span class="person-name">{{ p.name }}</span
            ><span class="dm-role" :class="p.role">{{ label(p) }}</span></span
          >
        </button>
        <p v-if="!inviteCandidates.length" class="empty">没有可邀请的成员</p>
      </div>
      <div class="actions">
        <button type="button" :disabled="inviting" @click="membersDialog.close()">关闭</button>
        <button class="primary" :disabled="inviting || !inviteSelected.length">
          {{ inviting ? '邀请中…' : '邀请' }}
        </button>
      </div>
    </form>
    <div v-else class="actions">
      <button type="button" class="dm-leave" :disabled="leaving" @click="confirmLeave">
        退出群聊
      </button>
      <button type="button" @click="membersDialog.close()">关闭</button>
    </div>
  </dialog>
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
.dm-top h2 small,
.person b {
  background: var(--error);
  color: var(--surface);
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
.person-text strong.person-name-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  text-overflow: clip;
}
.person-name-row > small {
  flex-shrink: 0;
  font-weight: 400;
}
.person-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.dm-person-line {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.dm-role-line {
  display: inline-flex;
  margin-top: 2px;
}
.dm-role {
  display: inline-flex;
  align-items: center;
  flex-shrink: 0;
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--tint);
  box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--accent) 20%, transparent);
  color: var(--accent);
  font-size: 0.75rem;
  font-weight: 650;
  line-height: 1.5;
  letter-spacing: 0.02em;
  white-space: nowrap;
}
.dm-role.STAFF {
  background: var(--accent);
  box-shadow: none;
  color: var(--on-accent);
}
.dm-owner {
  flex-shrink: 0;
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
.face.group {
  border-radius: 14px;
  background: color-mix(in srgb, var(--accent) 16%, var(--surface));
  color: var(--accent);
  font-size: 0.95rem;
}
.dm-new {
  width: 100%;
  margin-bottom: 10px;
  color: var(--accent);
  background: var(--tint);
  border-color: transparent;
}
.dm-new svg {
  width: 18px;
  height: 18px;
}
.dm-members {
  margin-left: auto;
}
.dm-sender {
  padding-inline: 4px;
  font-size: 0.8rem;
  color: var(--muted);
}
.dm-msg.grouped,
.dm-msg.grouped.out {
  flex-direction: row;
  align-items: flex-start;
  gap: 9px;
}
.dm-msg.grouped.out {
  flex-direction: row-reverse;
}
.dm-avatar {
  width: 36px;
  height: 36px;
  font-size: 0.92rem;
  align-self: flex-start;
}
.dm-msg-main {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 5px;
  min-width: 0;
  max-width: calc(100% - 46px);
}
.dm-msg.grouped.out .dm-msg-main {
  align-items: flex-end;
}
.dm-msg-main .dm-body {
  max-width: 100%;
}
.dm-dialog > .row {
  align-items: center;
  justify-content: space-between;
}
.dm-dialog h4 {
  margin: 0 0 4px;
}
.dm-note {
  margin: 0 0 10px;
  color: var(--muted);
  font-size: 0.88rem;
}
.dm-pick {
  border: none;
  padding: 0;
  margin: 16px 0 0;
  min-width: 0;
}
.dm-pick legend {
  padding: 0;
  margin-bottom: 8px;
  font-weight: 600;
}
.dm-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}
.dm-chip {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 2px 4px 2px 10px;
  border-radius: var(--r-md);
  background: var(--tint);
  color: var(--accent);
  font-size: 0.9rem;
}
.dm-chip button {
  min-height: 28px;
  min-width: 28px;
  padding: 2px;
}
.dm-chip svg {
  width: 15px;
  height: 15px;
}
.dm-candidates,
.dm-member-list {
  display: grid;
  gap: 6px;
  max-height: 220px;
  overflow-y: auto;
  margin-top: 8px;
}
.dm-candidate {
  justify-content: flex-start;
  gap: 10px;
  width: 100%;
  padding: 8px 10px;
  font-weight: 500;
  text-align: left;
}
.dm-candidate .face,
.dm-member-list .face {
  width: 34px;
  height: 34px;
  font-size: 0.9rem;
}
.dm-candidate small,
.dm-member-list small {
  color: var(--muted);
  font-weight: 400;
}
.dm-member-list {
  list-style: none;
  padding: 0;
  margin: 0;
}
.dm-member-list li {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 0;
}
.dm-invite {
  border-top: 1px solid var(--line);
  margin-top: 16px;
  padding-top: 14px;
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
.dm-clear, .dm-confirm, .dm-dissolve, .dm-leave {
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
  position: relative;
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
.dm-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
}
.dm-toolbar small {
  margin-right: auto;
}
.dm-emoji-toggle svg {
  width: 20px;
  height: 20px;
}
.dm-emoji-toggle[aria-expanded='true'] {
  background: var(--tint);
  color: var(--accent);
}
.dm-emoji-panel {
  position: absolute;
  left: 18px;
  right: 18px;
  bottom: calc(100% + 8px);
  z-index: 5;
  display: grid;
  gap: 8px;
  max-width: 420px;
  padding: 10px;
  background: var(--surface);
  border: 1px solid var(--edge);
  border-radius: var(--r-md);
  box-shadow: var(--shade-lift);
}
.dm-emoji-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.dm-emoji-tabs button {
  min-width: 0;
  min-height: 32px;
  padding: 4px 10px;
  border-radius: var(--r-sm);
  font-size: 0.86rem;
}
.dm-emoji-tabs button[aria-pressed='true'] {
  background: var(--accent);
  color: var(--on-accent);
  border-color: transparent;
}
.dm-emoji-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(38px, 1fr));
  gap: 2px;
  max-height: 190px;
  overflow-y: auto;
}
.dm-emoji-grid.text {
  grid-template-columns: repeat(auto-fill, minmax(112px, 1fr));
}
.dm-emoji-grid button {
  min-width: 38px;
  min-height: 38px;
  padding: 4px;
  border: none;
  background: none;
  border-radius: var(--r-sm);
  font-size: 1.35rem;
  line-height: 1;
  color: var(--ink);
}
.dm-emoji-grid button.text {
  padding: 4px 6px;
  font-size: 0.8rem;
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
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
  .dm-emoji-panel {
    left: 10px;
    right: 10px;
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
  .dm-top h2 small,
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
