<script setup>
import StationCat from './StationCat.vue'
import { ref, computed, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Plus, Search, ChevronLeft, ChevronRight, RotateCw } from 'lucide-vue-next'
import { send, qs, useAuth, warn, roles } from './api'
import { dictMap, paths, states, label, title } from './labels'
const props = defineProps({ kind: String, create: String })
defineEmits(['create'])
const route = useRoute(),
  auth = useAuth(),
  staff = auth.user.role === 'STAFF',
  resident = auth.user.role === 'RESIDENT'
const keyword = ref(''),
  status = ref(route.query.status || ''),
  categoryId = ref(''),
  from = ref(''),
  to = ref('')
const page = ref(1),
  size = 10,
  total = ref(0),
  records = ref([]),
  loading = ref(true),
  error = ref(''),
  categories = ref([])
const options = computed(() =>
  states[props.kind] && (!resident || ['repairs', 'feedback', 'visits'].includes(props.kind))
    ? states[props.kind].split(' ')
    : [],
)
const filters = computed(() => !['mine', 'intents', 'enrollments'].includes(props.kind))
const targetType = ref('')
const targetId = ref('')
const role = ref('')
let version = 0
function resetFilters() {
  targetType.value = targetId.value = ''
  role.value = ''
  keyword.value = status.value = categoryId.value = from.value = to.value = ''
  load()
}
async function load(p = 1) {
  const n = ++version
  page.value = p
  loading.value = true
  error.value = ''
  const k = props.kind
  const query = {
    overdue: k === "repairs" ? route.query.overdue : undefined,
    page: p,
    size,
    keyword: keyword.value,
    status: status.value,
    categoryId: categoryId.value,
    from: from.value,
    to: to.value,
  }
  if (['repairs', 'feedback'].includes(k)) query.kind = dictMap[k]
  if (k === 'users') query.role = role.value
  if (k === 'events') {
    query.targetType = targetType.value
    query.targetId = targetId.value
  }
  if (k === 'visits' && staff) query.sort = 'startAt,asc'
  try {
    const data = await send((paths[k] || '/' + k) + '?' + qs(query))
    if (n !== version) return
    if (!data.records.length && p > 1) return load(p - 1)
    total.value = data.total
    records.value = data.records
  } catch (e) {
    error.value = e.message
  } finally {
    if (n === version) loading.value = false
  }
}
watch(
  () => [props.kind, route.query.status],
  async () => {
    status.value = route.query.status || ''
    keyword.value = categoryId.value = from.value = to.value = ''
    categories.value = []
    load()
    const group = dictMap[props.kind]
    if (group)
      try {
        categories.value = await send('/options?groupCode=' + group)
      } catch (e) {
        warn(e.message)
      }
  },
  { immediate: true },
)
defineExpose({ refresh: () => load(page.value) })
</script>
<template>
  <Teleport to="#page-head" defer>
    <div class="row">
      <h2>
        {{ title[kind] }} <small>{{ total }} 条</small>
      </h2>
      <button v-if="create" class="primary" @click="$emit('create')"><Plus />{{ create }}</button>
    </div>
  </Teleport>
  <section class="panel listing">
    <form v-if="filters" class="filters" @submit.prevent="load()">
      <template v-if="kind === 'events'">
        <select v-model="targetType" aria-label="操作对象" @change="load()">
          <option value="">全部对象</option>
          <option value="ACCOUNT">账号</option>
          <option value="BUILDING">楼栋</option>
          <option value="HOUSE">房屋</option>
          <option value="DICTIONARY">分类</option>
            <option value="FACILITY">设施</option>
        </select>
        <input type="search" placeholder="输入对象编号" v-model.trim="targetId" aria-label="对象编号" pattern="[1-9][0-9]*" />
      </template>
      <input v-else type="search" placeholder="输入关键词" v-model.trim="keyword" aria-label="搜索" />
      <select v-if="kind === 'users'" v-model="role" aria-label="筛选角色" @change="load()">
        <option value="">全部角色</option>
        <option v-for="(text, value) in roles" :value="value">{{ text }}</option>
      </select>
      <select v-if="options.length" v-model="status" aria-label="状态" @change="load()">
        <option value="">全部状态</option>
        <option v-for="s in options" :value="s">{{ label(kind, s) }}</option>
      </select>
      <select v-if="categories.length" v-model="categoryId" aria-label="分类" @change="load()">
        <option value="">全部分类</option>
        <option v-for="c in categories" :value="c.id">{{ c.name }}</option>
      </select>
      <template v-if="['repairs', 'feedback', 'visits', 'notices', 'activities', 'events'].includes(kind)"
        ><input aria-label="起始日期" type="date" v-model="from" /><input
          aria-label="结束日期"
          type="date"
          v-model="to"
      /></template>
      <button><Search />查询</button
      ><button
        type="button"
        class="plain"
        aria-label="重置"
        @click="resetFilters"
      >
        <RotateCw />
      </button>
    </form>
    <div v-if="error" class="empty">{{ error }} <button @click="load()">重新加载</button></div>
    <div v-else-if="loading" class="empty">正在加载…</div>
    <div v-else-if="!records.length" class="empty">
      <StationCat /> 暂无{{ keyword || status || categoryId ? '符合条件的' : '' }}记录
    </div>
    <slot v-else :rows="records" />
    <div v-if="total > size" class="pager">
      <button aria-label="上一页" @click="load(page - 1)" :disabled="page === 1"><ChevronLeft /></button>{{ page }} /
      {{ Math.ceil(total / size)
      }}<button aria-label="下一页" @click="load(page + 1)" :disabled="page * size >= total"><ChevronRight /></button>
    </div>
  </section>
</template>
