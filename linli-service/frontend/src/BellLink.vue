<script setup>
import { ref, onMounted, onUnmounted, watch, inject } from 'vue'
import { useRoute } from 'vue-router'
import { Bell } from 'lucide-vue-next'
import { send, useAuth } from './api'
const route = useRoute(),
  count = ref(0)
const chat = inject('unreadChat'),
  eligible = useAuth().user.role !== 'ADMIN'
let lastActive = Date.now()
function markActive() {
  lastActive = Date.now()
}
let timer,
  seq = 0
async function refresh() {
  const n = ++seq
  try {
    const c = await send('/messages/count')
    if (n === seq) count.value = c
    if (eligible && route.path !== '/chat') {
      const value = await send('/chat/unread')
      if (n === seq) chat.value = value
    }
  } catch {
    /* Retry on focus. */
  }
}
watch(() => route.fullPath, refresh, { immediate: true })
onMounted(() => {
  timer = setInterval(() => {
    if (!document.hidden && Date.now() - lastActive < 60000) refresh()
  }, 10000)
  window.addEventListener('keydown', markActive)
  window.addEventListener('pointerdown', markActive)
  window.addEventListener('focus', refresh)
  window.addEventListener('read-messages', refresh)
})
onUnmounted(() => {
  clearInterval(timer)
  window.removeEventListener('keydown', markActive)
  window.removeEventListener('pointerdown', markActive)
  window.removeEventListener('focus', refresh)
  window.removeEventListener('read-messages', refresh)
})
</script>
<template>
  <RouterLink class="bell" to="/messages" title="消息中心" :aria-label="'消息中心，' + (count + chat) + ' 条未读'"
    ><Bell /><span>消息中心</span><b v-if="count + chat" :key="count + chat">{{
      count + chat > 99 ? '99+' : count + chat
    }}</b></RouterLink
  >
</template>
<style>
.bell {
  display: grid;
  place-items: center;
  position: relative;
  min-width: 44px;
  height: 44px;
  border-radius: var(--r-md);
}
.bell span { display: none; }
.bell:hover,
.bell.router-link-active {
  background: var(--tint);
}
.bell b {
  position: absolute;
  top: 0;
  right: 0;
  border-radius: var(--r-sm);
  background: var(--error);
  color: var(--surface);
  font-size: 0.75rem;
  line-height: 1.45;
  min-width: 1.45em;
  text-align: center;
}
@media (max-width: 34rem) {
  .bar .identity span {
    display: none;
  }
  .bar .identity svg,
  .senior .bar .identity svg {
    display: block;
  }
  .bar .brand img {
    display: none;
  }
  .bar {
    gap: 2px;
    flex-wrap: wrap;
  }
  .bar .identity {
    min-width: 40px;
    justify-content: center;
  }
  .bar .senior-mode {
    padding-inline: 7px;
    white-space: nowrap;
  }
  .bar .senior-mode svg {
    display: none;
  }
}
</style>
