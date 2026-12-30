<script setup>
import { onMounted, ref } from 'vue'
import { send, warn, success } from './api'
import Editor from './Editor.vue'
const rows = ref([]),
  edit = ref(),
  emit = defineEmits(['changed'])
async function load() {
  try {
    rows.value = await send('/admin/name-requests')
  } catch (e) {
    warn(e.message)
  }
}
function review(r, pass) {
  edit.value = {
    title: pass ? '通过姓名认证' : '驳回姓名申请',
    hint: r.username + ' · ' + r.originalName + ' → ' + r.requestedName,
    url: '/admin/name-requests/' + r.id,
    fields: pass ? '' : 'reason',
    custom: { reason: ['驳回原因', 'textarea', 300] },
    fixed: { decision: pass ? 'APPROVE' : 'REJECT' },
  }
}
function done() {
  edit.value = null
  load()
  emit('changed')
}
onMounted(load)
</script>
<template>
  <section class="panel name-queue">
    <div class="row">
      <h3>姓名审核 · {{ rows.length }} 项待处理</h3>
      <button @click="load">刷新申请</button>
    </div>
    <div class="line" v-for="r in rows" :key="r.id">
      <div>
        {{ r.originalName }} → <strong>{{ r.requestedName }}</strong>
        <p>{{ r.username }} · #{{ r.userId }}</p>
      </div>
      <div class="actions">
        <button @click="review(r, false)">驳回申请</button
        ><button class="primary" @click="review(r, true)">通过认证</button>
      </div>
    </div>
  </section>
  <Editor v-if="edit" :edit="edit" @close="edit = null" @done="done" @conflict="done" />
</template>
<style>
.name-queue {
  margin-bottom: 16px;
}
</style>
