<script setup>
import { ref, watch } from 'vue'
import { send, warn } from './api'
import { uploadPhotos } from './photos'
import { ImagePlus, X } from 'lucide-vue-next'
import MediaImage from './MediaImage.vue'
const props = defineProps({ path: String })
const info = ref(),
  busy = ref(false),
  picker = ref(),
  preview = ref(),
  large = ref('')
const url = () => '/photos' + props.path
async function load() {
  const path = url()
  try {
    const data = await send(path)
    if (path === url()) info.value = data
  } catch (e) {
    if (e.status !== 404) warn(e.message)
  }
}
watch(
  () => props.path,
  () => {
    info.value = null
    load()
  },
  { immediate: true },
)
async function upload() {
  const files = [...picker.value.files]
  picker.value.value = ''
  if (!files.length) return
  busy.value = true
  const path = url()
  try {
    await uploadPhotos(path,files,info.value.images.filter(x=>x.mine).length)
  } catch (e) {
    warn(e.message)
  } finally {
    await load()
    busy.value = false
  }
}
async function remove(id) {
  if (!window.confirm('删除这张图片？')) return
  try {
    await send(url() + '/' + id, {}, 'DELETE')
    await load()
  } catch (e) {
    warn(e.message)
  }
}
function zoom(src) {
  large.value = src
  preview.value.showModal()
}
</script>
<template>
  <section v-if="info && (info.images.length || info.editable)" class="photos">
    <div class="actions" v-if="info.editable">
      <input
        ref="picker"
        hidden
        type="file"
        accept="image/jpeg,image/png,image/webp"
        multiple
        @change="upload"
        aria-label="选择图片"
      />
      <button :disabled="busy" @click="picker.click()">
        <ImagePlus />{{ busy ? '上传中…' : '添加图片' }}</button
      ><small>每人最多 4 张，单张不超过 5 MB</small>
    </div>
    <div class="photo-strip" v-if="info.images.length">
      <div v-for="(r, i) in info.images" :key="r.id">
        <button class="thumb" @click="zoom(url() + '/' + r.id)">
          <MediaImage :path="url() + '/' + r.id" :alt="'查看图片 ' + (i + 1)" />
        </button>
        <button class="plain" v-if="info.editable && r.mine" @click="remove(r.id)">删除图片</button>
      </div>
    </div>
    <dialog ref="preview" class="photo-preview" aria-label="图片预览">
      <button @click="preview.close()" class="plain" aria-label="关闭预览"><X /></button
      ><MediaImage :path="large" v-if="large" alt="放大图片" />
    </dialog>
  </section>
</template>
<style>
.photos {
  margin-block: 16px;
}
.photos .actions {
  justify-content: flex-start;
}
.photo-strip {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin-block: 12px;
}
.photo-strip > div {
  display: grid;
  justify-items: center;
}
.thumb {
  padding: 0;
  overflow: hidden;
}
.thumb img {
  width: 100px;
  height: 92px;
  object-fit: cover;
}
.photo-preview img {
  display: block;
  max-width: 78vw;
  max-height: 68vh;
}
.photo-preview {
  max-width: 94vw;
  width: fit-content;
}
.photo-preview button {
  margin-left: auto;
  display: flex;
}
</style>
