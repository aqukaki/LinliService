<script setup>
import { home, useAuth } from './api'
import { Search, HandHeart, CalendarRange, Timer } from 'lucide-vue-next'
const role = useAuth().user.role,
  staff = role === 'STAFF'
const services = [
  ['lost', Search, '失物招领', staff ? '核对寻物与招领信息' : '发布寻物、认领物品'],
  ['help', HandHeart, '邻里互助', staff ? '审核求助、跟进进度' : '发起求助、帮助邻居'],
  ['facilities', CalendarRange, '设施预约', staff ? '开放时段、查看名单' : '查空余时段、管理预约'],
  ...(staff ? [['tasks/repairs?overdue=1', Timer, '超时报修', '已等待 24 小时以上']] : []),
]
</script>
<template>
  <div class="community-links" :class="{ staff }">
    <RouterLink
      v-for="[path, icon, name, desc] of services"
      :key="path"
      :to="home[role] + '/' + path"
      class="panel"
      ><component :is="icon" />
      <div>
        {{ name }}<small>{{ desc }}</small>
      </div></RouterLink
    >
  </div>
</template>
<style>
.community-links {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-block: 16px 24px;
}
.community-links.staff {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}
.community-links a {
  display: flex;
  align-items: center;
  gap: 12px;
  color: var(--ink);
  padding: 18px;
  overflow-wrap: anywhere;
}
.community-links a:hover {
  background: var(--tint);
}
.community-links svg {
  background: var(--tint);
  color: var(--accent);
  width: 44px;
  height: 44px;
  padding: 10px;
  border-radius: 15px;
}
.community-links small {
  display: block;
  font-weight: 400;
  margin-top: 3px;
}
@media (max-width: 55rem) {
  .community-links,
  .community-links.staff {
    gap: 8px;
  }
  .community-links.staff {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .community-links a {
    flex-direction: column;
    text-align: center;
    padding: 12px 4px;
    gap: 6px;
    font-size: 1rem;
  }
  .community-links small {
    display: none;
  }
}
</style>
