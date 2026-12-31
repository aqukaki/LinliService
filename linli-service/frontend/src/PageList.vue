<script setup>
import StationCat from './StationCat.vue'
import { ref, watch } from 'vue'
import { send } from './api'
const props = defineProps({ url: String, empty: String })
const data = ref(),
  error = ref(''),
  loading = ref(false)
let seq = 0
async function load(page = 1) {
  const current = ++seq
  loading.value = true
  error.value = ''
  try {
    const result = await send(props.url + (props.url.includes('?') ? '&' : '?') + 'page=' + page)
    if (current !== seq) return
    if (!result.records.length && page > 1) return load(page - 1)
    data.value = result
  } catch (e) {
    if (current === seq) error.value = e.message
  } finally {
    if (current === seq) loading.value = false
  }
}
watch(
  () => props.url,
  () => load(),
  { immediate: true },
)
defineExpose({ load, refresh: () => load(data.value?.page) })
</script>
<template>
  <p class="error" role="alert" v-if="error">{{ error }} <button @click="load()">重试</button></p>
  <p v-else-if="loading" class="empty">正在加载…</p>
  <template v-else-if="data">
    <div v-if="!data.records.length" class="empty"><StationCat />{{ empty || '暂无记录' }}</div>
    <slot :rows="data.records" />
    <div v-if="data.total > data.size" class="pager">
      <button :disabled="data.page === 1" @click="load(data.page - 1)">上一页</button>{{ data.page }} /
      {{ Math.ceil(data.total / data.size)
      }}<button :disabled="data.page * data.size >= data.total" @click="load(data.page + 1)">下一页</button>
    </div>
  </template>
</template>
