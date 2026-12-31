<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { send, qs, dateTime, warn, success, useAuth } from './api'
import PageList from './PageList.vue'
import { ChevronRight } from 'lucide-vue-next'
const router = useRouter(),
  list = ref(),
  category = ref(''),
  unread = ref('')
async function read(item) {
  try {
    await send('/messages/read', item ? { id: item.id } : { scope: 'all' })
    window.dispatchEvent(new Event('read-messages'))
    if (item) router.push(item.link)
    else list.value.load()
  } catch (e) {
    warn(e.message)
  }
}
async function remove(item) {
  try {
    await send('/messages/' + item.id, {}, 'DELETE')
    success('消息已删除')
    list.value.refresh()
  } catch (e) {
    warn(e.message)
  }
}
async function removeRead() {
  if (!window.confirm('删除全部已读消息？')) return
  try {
    await send('/messages/read', {}, 'DELETE')
    success('已删除全部已读消息')
    list.value.load()
  } catch (e) {
    warn(e.message)
  }
}
const eligible = useAuth().user.role !== 'ADMIN'
const resident = useAuth().user.role === 'RESIDENT'
</script>
<template>
  <Teleport to="#page-head" defer>
    <div class="row">
      <h2>消息中心</h2>
      <div class="actions">
        <RouterLink v-if="eligible" class="btn primary" to="/chat">邻里私信</RouterLink
        ><button @click="read()">全部已读</button
        ><button @click="removeRead()">删除已读</button>
      </div>
    </div>
  </Teleport>
  <section class="panel listing">
    <div class="filters">
      <select v-model="unread" aria-label="阅读状态">
        <option value="">全部消息</option>
        <option value="1">仅未读</option>
      </select>
      <select v-if="resident" v-model="category" aria-label="消息类型">
        <option value="">所有类型</option>
        <option>业务</option>
        <option>社区</option>
        <option>邻里</option>
      </select>
    </div>
    <PageList
      ref="list"
      :url="'/messages?' + qs({ unread, category })"
      :empty="unread ? '没有未读消息' : '暂无消息'"
      v-slot="{ rows }"
    >
      <div class="line" v-for="r in rows" :key="r.id">
        <div>
          <div class="meta">
            <span class="tag" v-if="!r.readAt">未读</span>
            <span v-if="r.category">{{ r.category }}</span>
            <span>{{ dateTime(r.createdAt) }}</span>
          </div>
          <h3>{{ r.summary }}</h3>
        </div>
        <div class="actions">
          <button v-if="r.readAt" @click="remove(r)">删除</button>
          <button @click="read(r)">查看详情<ChevronRight /></button>
        </div>
      </div>
    </PageList>
  </section>
</template>
