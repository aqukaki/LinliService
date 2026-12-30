<script setup>
import { ref, watch, onBeforeUnmount } from 'vue'
import { http } from './api'
const props = defineProps({ path: String })
const src = ref('')
function clear() {
  if (src.value) URL.revokeObjectURL(src.value)
  src.value = ''
}
watch(
  () => props.path,
  async (path) => {
    clear()
    if (!path) return
    try {
      const { data } = await http.get(path, { responseType: 'blob' })
      const url = URL.createObjectURL(data)
      if (props.path !== path) {
        URL.revokeObjectURL(url)
        return
      }
      src.value = url
    } catch {
      if (props.path === path) clear()
    }
  },
  { immediate: true },
)
onBeforeUnmount(clear)
</script>
<template>
  <img v-if="src" :src="src" v-bind="$attrs" />
</template>
