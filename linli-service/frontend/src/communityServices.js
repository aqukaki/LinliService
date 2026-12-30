import { Search, HandHeart, CalendarRange, Timer } from 'lucide-vue-next'
import { home } from './api'

export function communityServices(role) {
  const staff = role === 'STAFF'
  const root = home[role]
  return [
    {
      to: root + '/lost',
      icon: Search,
      tone: 'cyan',
      name: '失物招领',
      hint: staff ? '核对寻物与招领信息' : '发布寻物、认领物品',
    },
    {
      to: root + '/help',
      icon: HandHeart,
      tone: 'pink',
      name: '邻里互助',
      hint: staff ? '审核求助、跟进进度' : '发起求助、帮助邻居',
    },
    {
      to: root + '/facilities',
      icon: CalendarRange,
      tone: 'teal',
      name: '设施预约',
      hint: staff ? '开放时段、查看名单' : '查空余时段、管理预约',
    },
    ...(staff
      ? [
          {
            to: root + '/tasks/repairs?overdue=1',
            icon: Timer,
            tone: 'orange',
            name: '超时报修',
            hint: '已等待 24 小时以上',
          },
        ]
      : []),
  ]
}
