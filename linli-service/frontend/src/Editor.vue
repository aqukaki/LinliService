<script setup>
import { onMounted, ref, reactive } from 'vue'
import { X } from 'lucide-vue-next'
import { fields } from './labels'
import { validatePhotos, uploadPhotos } from './photos'
import { send, stamp, success, warn } from './api'
const props = defineProps({ edit: Object })
const e = props.edit,
  emit = defineEmits(['done', 'close', 'conflict'])
const dialog = ref(null),
  form = reactive({}),
  error = ref(''),
  busy = ref(false),
  attempt = ref(''),
  previous = ref('')
const photos = ref([])
function pickPhotos(event) {
  try {
    const selected = [...event.target.files]
    validatePhotos(selected)
    photos.value = selected
    error.value = ''
  } catch (err) {
    error.value = err.message
    photos.value = []
    event.target.value = ''
  }
}
const keys = (e.fields || '').split(' ').filter(Boolean)
const spec = (k) => e.custom?.[k] || fields[k]
const name = (k) => spec(k)[0]
for (const k of keys) {
  const val = e.initial?.[k] ?? ''
  form[k] = spec(k)[1] === 'datetime-local' ? val.slice(0, 16) : val
}
onMounted(() => dialog.value.showModal())
async function submit() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  const body = { ...e.fixed, ...form }
  try {
    for (const k of keys) if (spec(k)[1] === 'datetime-local') body[k] = stamp(form[k])
    if (e.idempotent && JSON.stringify(body) !== previous.value) {
      previous.value = JSON.stringify(body)
      attempt.value = crypto.randomUUID()
    }
    const result = await send(e.url, body, e.method || 'POST', attempt.value)
    if (e.photos && photos.value.length) {
      try {
        await uploadPhotos('/photos' + e.photos + '/' + result.id, photos.value)
      } catch (error) {
        warn('记录已保存，部分图片上传失败，请在详情中补充。' + error.message)
      }
    }
    success(e.success || '操作成功')
    emit('done', result)
  } catch (err) {
    if (err.status === 409) emit('conflict')
    if (keys.includes(err.field)) {
      error.value = name(err.field) + ' · ' + err.message
      dialog.value.querySelector('[name="' + err.field + '"]')?.focus()
    } else error.value = err.message
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <dialog class="editor" ref="dialog" @cancel.prevent="!busy && emit('close')" :aria-label="e.title">
    <div class="row">
      <h2>{{ e.title }}</h2>
      <button type="button" class="plain" @click="emit('close')" :disabled="busy" aria-label="关闭">
        <X />
      </button>
    </div>
    <p v-if="e.hint">{{ e.hint }}</p>
    <form @submit.prevent="submit">
      <label v-for="k in keys" :key="k"
        >{{ name(k) }}{{ e.optional?.includes(k) ? '（选填）' : '' }}
        <select v-if="spec(k)[1] === 'select'" :name="k" v-model="form[k]" required>
          <option value="" disabled>请选择</option>
          <option v-for="[v, text] in Object.entries(e.options[k])" :value="v">{{ text }}</option>
        </select>
        <textarea
          v-else-if="spec(k)[1] === 'textarea'"
          :name="k"
          :maxlength="spec(k)[2]"
          v-model="form[k]"
          :required="!e.optional?.includes(k)"
        ></textarea>
        <input
          v-else
          :type="spec(k)[1]"
          :name="k"
          :min="k === 'sortNo' ? 0 : 1"
          :max="spec(k)[2]"
          :maxlength="spec(k)[2]"
          :minlength="k === 'password' ? 8 : undefined"
          v-model="form[k]"
          :pattern="spec(k)[1] === 'tel' ? '1[0-9]{10}' : k === 'username' ? '[A-Za-z0-9_]{4,32}' : undefined"
          :required="!e.optional?.includes(k)"
        />
      </label>
      <label v-if="e.photos"
        >添加图片（选填）
        <input
          type="file"
          multiple
          accept="image/png,image/jpeg,image/webp"
          :disabled="busy"
          @change="pickPhotos"
        />
        <small>最多 4 张，单张不超过 5 MB</small>
      </label>
      <div v-if="error" class="error" role="alert">{{ error }}</div>
      <div class="actions">
        <button type="button" :disabled="busy" @click="emit('close')">取消</button
        ><button class="primary" :disabled="busy">{{ busy ? '处理中…' : e.submit || '确认' }}</button>
      </div>
    </form>
  </dialog>
</template>
