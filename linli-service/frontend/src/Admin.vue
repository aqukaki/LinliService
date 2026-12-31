<script setup>
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { send, useAuth, roles, dateTime, warn } from './api'
import { title, label, actions, groups } from './labels'
import Listing from './Listing.vue'
import Editor from './Editor.vue'
import NameQueue from './NameQueue.vue'
import RecoveryCode from './RecoveryCode.vue'
const path = useRoute().path,
  kind = path === '/a/catalog' ? 'buildings' : path.split('/').at(-1),
  me = useAuth().user
const list = ref(),
  edit = ref()
const tabs = path.startsWith('/a/users')
  ? ['users', 'roles']
  : path.startsWith('/a/catalog')
    ? ['buildings', 'houses', 'dictionary']
    : []
const tabPath = (t) =>
  ({ users: '/a/users', roles: '/a/users/roles', buildings: '/a/catalog' })[t] || '/a/catalog/' + t
const names = { ACCOUNT: '账号', BUILDING: '楼栋', HOUSE: '房屋', DICTIONARY: '分类', FACILITY: '设施' }
const descriptions = {
  RESIDENT: '查看公告、提交及跟进本人的事项、报名活动、发布和申请物品',
  STAFF: '办理全社区事务、审核访客及物品、维护公告和活动、查看报名名单',
  ADMIN: '管理账号、角色、楼栋房屋和分类，查阅管理日志和汇总统计',
}
const callbacks = ref([])
async function refreshCalls() {
  try {
    callbacks.value = await send('/admin/recovery-callbacks')
  } catch (e) {
    warn(e.message)
  }
}
async function closeCall(id) {
  try {
    await send('/admin/recovery-callbacks/' + id + '/close', {})
    await refreshCalls()
  } catch (e) {
    warn(e.message)
  }
}
onMounted(() => {
  if (kind === 'users') refreshCalls()
})
function done() {
  edit.value = null
  list.value?.refresh()
}
async function open(action, r = {}) {
  const k = kind,
    id = r.id,
    base = '/admin/users' + (id ? '/' + id : '')
  const fixed = id ? { version: r.version } : {}
  const options = { role: { STAFF: roles.STAFF, ADMIN: roles.ADMIN } }
  const config = { options, initial: r, fixed, url: base }
  try {
    if (['buildings', 'houses', 'dictionary'].includes(k)) {
      config.url = '/admin/' + k + (id ? '/' + id : '')
      config.title = { create: '新增', edit: '编辑', enable: '启用', disable: '停用' }[action] + title[k]
      if (id) config.method = 'PATCH'
      config.custom = { name: [k === 'buildings' ? '楼栋名称' : '分类名称', 'text', 50] }
      if (action === 'create') {
        config.fields = {
          buildings: 'code name',
          houses: 'buildingId roomNo',
          dictionary: 'groupCode code name sortNo',
        }[k]
        options.groupCode = { NOTICE: '公告', REPAIR: '报修', ITEM: '物品' }
        config.initial = { sortNo: 0 }
        options.buildingId = {}
        if (k === 'houses') {
          let page = 1,
            result
          do {
            result = await send('/admin/buildings?size=50&page=' + page++)
            for (const b of result.records) if (b.enabled) options.buildingId[b.id] = b.name
          } while ((page - 1) * 50 < result.total)
        }
      } else if (action === 'edit')
        config.fields = { buildings: 'name', houses: 'roomNo', dictionary: 'name sortNo' }[k]
      else {
        config.fixed.enabled = action === 'enable'
        config.hint = '确认变更 ' + (r.name || r.roomNo) + ' 的可用状态？'
      }
      edit.value = config
      return
    }
    if (action === 'create')
      Object.assign(config, {
        title: '创建管理端账号',
        fields: 'username name phone role password',
        hint: '密码至少 8 位。首次登录时需修改。',
      })
    if (action === 'edit') {
      const info = await send(base)
      if (info.role === 'RESIDENT')
        options.houseId = Object.fromEntries(
          (await send('/public/houses')).map((h) => [h.id, h.buildingName + ' ' + h.roomNo + ' 室']),
        )
      Object.assign(config, {
        title: '维护资料',
        method: 'PATCH',
        initial: info,
        fields: 'name phone' + (info.role === 'RESIDENT' ? ' houseId' : ''),
        fixed: { version: info.version },
      })
    }
    if (action === 'approve' || action === 'reject') {
      const info = await send(base)
      const pass = action === 'approve'
      Object.assign(config, {
        url: base + '/review',
        title: pass ? '核对并启用' : '驳回登记',
        hint: info.name + '，' + info.phone + '，' + info.buildingName + ' ' + info.roomNo,
        fields: pass ? '' : 'note',
        fixed: { ...fixed, decision: pass ? 'APPROVE' : 'REJECT' },
      })
    }
    if (['role', 'enable', 'disable'].includes(action))
      Object.assign(config, {
        url: base + '/' + action,
        title: { role: '变更角色', enable: '启用账号', disable: '停用账号' }[action],
        fields: action === 'role' ? 'role' : action === 'disable' ? 'reason' : '',
        hint: r.name + '（' + roles[r.role] + '）。变更后需重新登录。',
      })
    edit.value = config
  } catch (e) {
    warn(e.message)
  }
}
</script>
<template>
  <div v-if="tabs.length" class="tabs">
    <RouterLink v-for="t in tabs" :to="tabPath(t)" :class="{ active: t === kind }">{{ title[t] }}</RouterLink>
  </div>
  <section v-if="kind === 'users'" class="panel callback-panel" style="margin-bottom: 16px">
    <div class="row">
      <h3>密码找回（{{ callbacks.length }} 项待回电）</h3>
      <button @click="refreshCalls">刷新回电</button>
    </div>
    <div class="line" v-for="r in callbacks" :key="r.id">
      <div>
        {{ r.name }}（{{ r.username }}），{{ r.phone }}
        <p>{{ dateTime(r.requestedAt) }}，仅回拨登记号码，核实身份后再签发</p>
      </div>
      <div class="actions">
        <button @click="closeCall(r.id)">结束回电</button
        ><RecoveryCode v-if="r.id !== me.id" :target="r" @issued="refreshCalls" />
      </div>
    </div>
  </section>
  <NameQueue v-if="kind === 'users'" @changed="list?.refresh()" />
  <Teleport v-if="kind === 'roles'" to="#page-head" defer>
    <div class="row">
      <h2>角色权限</h2>
    </div>
  </Teleport>
  <section v-if="kind === 'roles'" class="panel">
    <div class="line" v-for="(text, key) of descriptions">
      <strong>{{ roles[key] }}</strong>
      <p>{{ text }}</p>
    </div>
    <p>在账号管理中为其他管理端账号变更角色。</p>
  </section>
  <Listing
    v-else-if="title[kind]"
    ref="list"
    :kind="kind"
    :create="kind === 'users' ? '创建账号' : kind === 'events' ? '' : '新增' + title[kind]"
    @create="open('create')"
    v-slot="{ rows }"
  >
    <div class="line" v-for="r in rows" :key="r.id">
      <template v-if="kind === 'users'">
        <div>
          <h3>
            {{ r.name }}　<span class="tag" :class="r.status">{{ label(kind, r.status) }}</span>
          </h3>
          <div class="meta">
            <span>{{ roles[r.role] }} #{{ r.id }}</span>
            <span>{{ r.username }}</span>
            <span>{{ r.phone }}</span>
            <span>{{ r.buildingName }} {{ r.roomNo }}</span>
          </div>
        </div>
        <div class="actions">
          <button @click="open('edit', r)">维护资料</button>
          <RecoveryCode
            v-if="r.status === 'ACTIVE' && r.id !== me.id"
            :key="r.id"
            :target="r"
            @issued="refreshCalls"
          />
          <template v-if="['PENDING', 'REJECTED'].includes(r.status)"
            ><button @click="open('reject', r)">驳回</button
            ><button class="primary" @click="open('approve', r)">核对启用</button></template
          >
          <template v-else-if="r.id !== me.id"
            ><button v-if="r.role !== 'RESIDENT'" @click="open('role', r)">变更角色</button
            ><button @click="open(r.status === 'ACTIVE' ? 'disable' : 'enable', r)">
              {{ r.status === 'ACTIVE' ? '停用' : '启用' }}
            </button></template
          >
        </div>
      </template>
      <template v-else-if="kind === 'events'"
        ><div>
          <strong
            >{{ r.actorName }} {{ actions[r.action] || r.action }} {{ names[r.targetType] }} #{{
              r.targetId
            }}</strong
          >
          <div class="meta">{{ r.note }} {{ label('users', r.toStatus) }}</div>
        </div>
        <small>{{ dateTime(r.createdAt) }}</small></template
      >
      <template v-else
        ><div>
          <strong>{{ r.name || r.buildingName + ' ' + r.roomNo }}</strong>　<span
            class="tag"
            :class="{ DISABLED: !r.enabled }"
            >{{ r.enabled ? '已启用' : '已停用' }}</span
          >
          <div class="meta">#{{ r.id }}，{{ groups[r.groupCode] }} {{ r.code }}</div>
        </div>
        <div class="actions">
          <button @click="open('edit', r)">编辑</button
          ><button @click="open(r.enabled ? 'disable' : 'enable', r)">
            {{ r.enabled ? '停用' : '启用' }}
          </button>
        </div>
      </template>
    </div>
  </Listing>
  <Editor v-if="edit" :edit="edit" @done="done" @close="edit = null" @conflict="list.refresh()" />
</template>
