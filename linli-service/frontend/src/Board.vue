<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { X, Plus, Search } from 'lucide-vue-next'
import { send, qs, dateTime, useAuth, warn } from './api'
import Editor from './Editor.vue'
import Photos from './Photos.vue'
import PageList from './PageList.vue'
const props = defineProps({ board: String }),
  help = props.board === 'help',
  staff = useAuth().user.role === 'STAFF'
const route = useRoute(),
  list = ref(),
  dialog = ref(),
  item = ref(),
  edit = ref()
const keyword = ref(''),
  search = ref(''),
  kind = ref(''),
  status = ref(staff ? 'PENDING' : ''),
  scope = ref('')
const types = { LOST: '寻物启事', FOUND: '拾物招领', HELP: '邻里求助' }
const states = {
  PENDING: '待审核',
  OPEN: '已发布',
  REJECTED: '已驳回',
  MATCHED: help ? '互助中' : '待交接',
  COMPLETED: help ? '互助完成' : '已归还',
  CLOSED: '已关闭',
}
const replies = {
  PENDING: '待确认',
  WITHDRAWN: '已撤回',
  SELECTED: '已选中',
  NOT_SELECTED: '未选中',
  CLOSED: '已关闭',
}
const url = computed(
  () =>
    '/posts?' +
    qs({
      board: props.board,
      scope: scope.value,
      kind: kind.value,
      status: status.value,
      keyword: keyword.value,
    }),
)
async function show(id) {
  try {
    item.value = await send('/posts/' + id)
    if (!dialog.value.open) dialog.value.showModal()
    dialog.value.scrollTop = 0
  } catch (e) {
    warn(e.message)
  }
}
function create(existing = false) {
  const p = existing ? item.value : null
  edit.value = {
    title: p ? '修改后重新提交' : help ? '发布求助' : '发布失物招领',
    fields:
      (help || p ? '' : 'kind ') + 'title category location ' + (help ? '' : 'happenedAt ') + 'description',
    custom: {
      kind: ['发布类型', 'select'],
      title: ['标题', 'text', 80],
      category: [help ? '互助类别' : '物品类别', 'text', 30],
      location: ['大致地点', 'text', 100],
      happenedAt: ['丢失或拾取时间', 'datetime-local'],
      description: ['详细说明', 'textarea', 1000],
    },
    options: { kind: { LOST: types.LOST, FOUND: types.FOUND } },
    initial: p || { kind: 'LOST' },
    fixed: p ? { version: p.version } : help ? { kind: 'HELP' } : {},
    hint: '请勿公开电话或具体门牌。提交后可在详情添加图片，审核通过后公开展示。',
    url: p ? '/posts/' + p.id + '/resubmit' : '/posts',
    idempotent: !p,
    photos: !p ? '/posts' : null,
    created: !p,
  }
}
function act(action, title, fields = '', fixed = {}) {
  edit.value = {
    title,
    url: '/posts/' + item.value.id + '/' + action,
    fields,
    custom: {
      message: [help ? '我可以提供的帮助' : '请描述物品特征或提供线索', 'textarea', 300],
      thanks: ['感谢留言', 'textarea', 300],
    },
    fixed: { version: item.value.version, ...fixed },
    hint:
      action === 'select'
        ? '选定后仅双方能查看彼此的联系电话。其他申请将结束。'
        : fields
          ? ''
          : '确认' + title + '？',
  }
}
async function done(result) {
  const created = edit.value.created
  edit.value = null
  if (created) scope.value = 'mine'
  list.value.load()
  await show(result.id)
}
function refresh() {
  list.value.refresh()
  if (item.value) show(item.value.id)
}
onMounted(() => {
  if (route.query.id) show(route.query.id)
})
</script>
<template>
  <Teleport to="#page-head" defer>
    <div class="row">
      <h2>{{ help ? '邻里互助' : '失物招领' }}</h2>
      <button class="primary" v-if="!staff" @click="create()">
        <Plus />{{ help ? '发布求助' : '发布失物招领' }}
      </button>
    </div>
  </Teleport>
  <section class="panel listing">
    <div class="tabs" v-if="!staff">
      <button
        v-for="[value, label] in [
          ['', '全部发布'],
          ['mine', '我的发布'],
          ['replies', '我的申请'],
        ]"
        :aria-pressed="scope === value"
        @click="scope = value"
      >
        {{ label }}
      </button>
    </div>
    <form class="filters" @submit.prevent="keyword = search.trim()">
      <input type="search" aria-label="搜索标题" placeholder="搜索标题" v-model="search" />
      <select v-if="!help" aria-label="信息类型" v-model="kind">
        <option value="">全部类型</option>
        <option value="LOST">寻物启事</option>
        <option value="FOUND">拾物招领</option>
      </select>
      <select v-if="staff" aria-label="审核状态" v-model="status">
        <option value="">全部状态</option>
        <option v-for="(v, k) in states" :value="k">{{ v }}</option>
      </select>
      <button><Search />查询</button>
    </form>
    <PageList
      ref="list"
      :url="url"
      v-slot="{ rows }"
      :empty="staff && status === 'PENDING' ? '目前没有待审核信息' : '暂无符合条件的记录'"
    >
      <div class="line" v-for="r in rows" :key="r.id">
        <div>
          <h3>
            <span class="tag">{{ types[r.kind] }}</span> {{ r.title }}
          </h3>
          <div class="meta">
            <span>{{ r.category }}</span>
            <span>{{ r.location }}</span>
            <span>{{ dateTime(r.happenedAt || r.createdAt) }}</span>
          </div>
        </div>
        <div class="actions">
          <span class="tag">{{ states[r.status] }}</span><span v-if="r.replyStatus">{{
            replies[r.replyStatus]
          }}</span
          ><button @click="show(r.id)">查看详情</button>
        </div>
      </div>
    </PageList>
  </section>
  <dialog class="detail" ref="dialog" aria-label="邻里信息详情">
    <template v-if="item">
      <div class="row">
        <span class="tag">{{ types[item.kind] }}，{{ states[item.status] }}</span
        ><button class="plain" aria-label="关闭详情" @click="dialog.close()"><X /></button>
      </div>
      <h2>{{ item.title }}</h2>
      <p>{{ item.category }}，{{ item.location }}，{{ dateTime(item.happenedAt || item.createdAt) }}</p>
      <article class="description">{{ item.description }}</article>
      <Photos :key="item.id + ':' + item.version" :path="'/posts/' + item.id" />
      <p v-if="item.reason">处理原因　{{ item.reason }}</p>
      <p v-if="item.reply">我的申请：{{ replies[item.reply.status] }}　{{ item.reply.message }}</p>
      <p v-if="item.phone">对方电话　{{ item.phone }}</p>
      <p v-if="item.status === 'MATCHED'">
        发布人{{ item.ownerDone ? '已' : '未' }}确认，申请人{{ item.partnerDone ? '已' : '未' }}确认
      </p>
      <p v-if="item.thanks">感谢留言　{{ item.thanks }}</p>
      <div class="actions">
        <template v-if="staff">
          <template v-if="item.status === 'PENDING'">
            <button @click="act('reject', '驳回', 'reason')">驳回</button>
            <button class="primary" @click="act('approve', '审核通过')">审核通过</button>
          </template>
          <button
            v-if="['OPEN', 'MATCHED'].includes(item.status)"
            @click="act('close', '关闭发布', 'reason')"
          >
            关闭发布
          </button>
        </template>
        <template v-else-if="item.mine">
          <button
            v-if="['OPEN', 'PENDING', 'REJECTED'].includes(item.status)"
            @click="act('close', '撤下发布')"
          >
            撤下发布
          </button>
          <button v-if="item.status === 'REJECTED'" @click="create(true)">修改重提</button>
          <button
            v-if="help && item.status === 'COMPLETED' && !item.thanks"
            @click="act('thank', '感谢邻居', 'thanks')"
          >
            感谢邻居
          </button>
        </template>
        <template v-else-if="item.status === 'OPEN'">
          <button v-if="item.reply?.status === 'PENDING'" @click="act('withdraw', '撤回申请')">
            撤回申请
          </button>
          <button v-else class="primary" @click="act('apply', '提交申请', 'message')">
            {{ help ? '我来帮忙' : item.kind === 'FOUND' ? '申请认领' : '提供线索' }}
          </button>
        </template>
        <button
          v-if="item.phone && !(item.mine ? item.ownerDone : item.partnerDone)"
          class="primary"
          @click="act('confirm', '确认完成')"
        >
          确认完成
        </button>
        <button v-if="item.status === 'MATCHED' || (item.mine && item.status === 'OPEN')" @click="refresh">
          刷新进度
        </button>
      </div>
      <section v-if="item.replies?.length">
        <h3>申请记录</h3>
        <div v-for="r in item.replies" class="line" :key="r.id">
          <div>
            <strong>{{ r.name }}（{{ replies[r.status] }}）</strong>
            <p>{{ r.message }}</p>
          </div>
          <button
            v-if="item.mine && item.status === 'OPEN' && r.status === 'PENDING'"
            @click="act('select', '选定申请人', '', { replyId: r.id })"
          >
            选定申请人
          </button>
        </div>
      </section>
    </template>
  </dialog>
  <Editor v-if="edit" :edit="edit" @done="done" @close="edit = null" @conflict="refresh" />
</template>
<style>
.tabs button {
  background: transparent;
  border: 0;
  border-radius: var(--r-xs);
  color: var(--muted);
  padding-inline: 12px;
}
.tabs button[aria-pressed='true'] {
  background: var(--surface);
  color: var(--accent);
  font-weight: 650;
  box-shadow:
    0 1px 3px #0f1b2d1f,
    0 0 0 1px var(--line);
}
@media (max-width: 68rem) {
  .tabs:has(button) {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .tabs:has(button:nth-child(3)) {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
@media (max-width: 40rem) {
  .tabs button {
    font-size: 0.875rem;
    padding: 5px 1px;
  }
}
</style>
