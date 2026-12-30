<script setup>
import { onMounted, ref, inject } from "vue";
import {
  MessageCircle,
  Wrench,
  MessagesSquare,
  UserRoundPlus,
  CalendarDays,
  Package,
  Megaphone,
  ChevronRight,
  ClipboardList,
} from "lucide-vue-next";
import { useAuth, send, dateTime } from "./api";
import CommunityLinks from './CommunityLinks.vue'
import { label } from "./labels";
const u = useAuth().user,
  staff = u.role === "STAFF";
const date = new Intl.DateTimeFormat("zh-CN", {
  month: "long",
  day: "numeric",
  weekday: "long",
  timeZone: "Asia/Shanghai",
}).format(new Date());
const chat=inject('unreadChat')
const quick = [
  ["便民报修", Wrench, "repairs", "/tickets?kind=REPAIR", "提交维修需求"],
  [
    "投诉建议",
    MessagesSquare,
    "feedback",
    "/tickets?kind=FEEDBACK",
    "反馈社区问题",
  ],
  [
    "访客预约",
    UserRoundPlus,
    "visits",
    "/visits?displayStatus=PENDING",
    "登记来访信息",
  ],
  ...(staff
    ? [["闲置物品", Package, "items", "/items?status=PENDING", "待审核"]]
    : [
        ["社区活动", CalendarDays, "activities", "", "发现身边活动"],
        ["闲置物品", Package, "items", "", "分享闲置好物"],
        ["社区公告", Megaphone, "notices", "", "查看全部通知"],
      ]),
];
function link(k) {
  if (staff)
    return (k === "items" ? "/s/items" : "/s/tasks/" + k) + "?status=PENDING";
  if (k === "notices") return "/r/notices";
  if (["activities", "items"].includes(k)) return "/r/neighbors/" + k;
  return "/r/mine/" + k + "?new=1";
}
const data = ref(null),
  error = ref("");
async function load() {
  error.value = "";
  try {
    const [news, repairs, feedback, ...totals] = await Promise.all([
      send("/notices?status=PUBLISHED&size=4"),
      ...["REPAIR", "FEEDBACK"].map((k) =>
        send("/tickets?size=4&kind=" + k + (staff ? "&status=PROCESSING" : "")),
      ),
      ...(staff
        ? quick.map(([, , k, url]) =>
            send(
              url +
                (url.includes("kind=") ? "&status=PENDING" : "") +
                "&size=1",
            ),
          )
        : []),
    ]);
    const tickets = [...repairs.records, ...feedback.records]
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
      .slice(0, 4);
    data.value = {
      news: news.records,
      tickets,
      counts: totals.map((t) => t.total),
    };
  } catch (e) {
    error.value = e.message;
  }
}
onMounted(load);
</script>
<template>
  <div class="hero">
    <div class="copy">
      <span class="today"><CalendarDays />{{ date }}</span>
      <h1>{{ staff ? "社区工作台" : "你好，" + u.name }}</h1>
      <p>
        {{
          staff
            ? "查看社区待办，跟进居民的每一份诉求。"
            : "查公告、办事务，看看社区里有什么新鲜事。"
        }}
      </p>
      <RouterLink
        class="primary btn"
        :to="staff ? '/s/tasks/repairs' : '/r/mine'"
        >{{ staff ? "进入事项办理" : "查看我的事项" }}<ChevronRight
      /></RouterLink>
    </div>
    <img src="/community.svg?v=sky" alt="" />
  </div>
  <div class="row dashHeading">
    <h2>{{ staff ? "待办事项" : "常用服务" }}</h2>
          <RouterLink class="btn chat-entry" to="/chat"><MessageCircle/>邻里私信 <span v-if="chat" :key="chat">{{chat}} 条未读</span></RouterLink>
  </div>
  <div class="quick" :class="{ four: staff }">
    <RouterLink
      v-for="([name, icon, k, url, hint], i) in quick"
      :to="link(k)"
      class="panel"
    >
      <span class="bubble"><component :is="icon" /></span>
      <h3>{{ name }}</h3>
      <strong v-if="staff"
        >{{ data?.counts[i] ?? "—" }} <small>件</small></strong
      ><small v-else>{{ hint }}</small>
    </RouterLink>
  </div>
  <CommunityLinks />
  <div v-if="error" class="error">
    {{ error }} <button @click="load">重试</button>
  </div>
  <div class="twins" v-else-if="data">
    <section class="panel">
      <div class="row">
        <h3><Megaphone />社区公告</h3>
        <RouterLink :to="staff ? '/s/notices' : '/r/notices'"
          >全部公告 <ChevronRight
        /></RouterLink>
      </div>
      <RouterLink
        class="line"
        v-for="n in data.news"
        :to="(staff ? '/s' : '/r') + '/notices?id=' + n.id"
      >
        <span>{{ n.title }}</span><small>{{
          dateTime(n.publishedAt).slice(5, 10)
        }}</small>
      </RouterLink>
      <p v-if="!data.news.length" class="empty">暂时没有新公告</p>
    </section>
    <section class="panel">
      <div class="row">
        <h3><ClipboardList />{{ staff ? "处理中工单" : "近期办理" }}</h3>
        <RouterLink
          :to="staff ? '/s/tasks/repairs?status=PROCESSING' : '/r/mine'"
          >查看事项 <ChevronRight
        /></RouterLink>
      </div>
      <RouterLink
        class="line"
        v-for="t in data.tickets"
        :to="
          (staff ? '/s/tasks/' : '/r/mine/') +
          (t.kind === 'REPAIR' ? 'repairs' : 'feedback') +
          '?id=' +
          t.id
        "
      >
        <span>{{ t.title }}</span><span class="tag" :class="t.status">{{
          label("repairs", t.status)
        }}</span>
      </RouterLink>
      <p v-if="!data.tickets.length" class="empty">
        {{ staff ? "暂无处理中工单" : "提交报修或意见后，可在这里查看进度" }}
      </p>
    </section>
  </div>
</template>
<style>
.hero {
  position: relative;
  overflow: hidden;
  display: flex;
  align-items: center;
  border-radius: 26px;
  background: var(--sky);
  min-height: 244px;
}
.hero img {
  position: absolute;
  right: 0;
  bottom: 0;
  width: min(51%, 410px);
}
.copy {
  position: relative;
  z-index: 1;
  margin: 30px 4%;
  width: 48%;
}
.copy h1 {
  margin: 10px 0 6px;
  font-size: 2.125rem;
  line-height: 1.25;
}
.copy p {
  font-size: 1rem;
}
.copy a {
  margin-top: 20px;
  font-size: 1rem;
  border-radius: 24px;
}
.today {
  color: var(--accent);
  font-size: 0.9375rem;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 7px;
}
.today svg {
  width: 17px;
}
.dashHeading {
  margin: 28px 0 15px;
}
.quick,
.twins {
  display: grid;
  gap: 16px;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  margin-bottom: 24px;
}
.quick.four {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}
.quick a {
  padding: 20px 10px;
  color: var(--ink);
  text-align: center;
}
@media (hover: hover) {
  .quick a:hover {
    transform: translateY(-3px);
    box-shadow: 0 10px 26px #10549017;
  }
  .twins .line:hover {
    color: var(--accent);
  }
}
.quick h3 {
  margin: 12px 0 4px;
  font-size: 1.0625rem;
}
.quick strong {
  font-size: 1.625rem;
}
.quick small {
  font-weight: 400;
}
.bubble {
  display: inline-grid;
  place-items: center;
  width: 48px;
  height: 48px;
  border-radius: 15px;
  color: white;
  background: linear-gradient(155deg, #479fee, #0065c2);
  box-shadow:
    inset 0 1px 1px #ffffff42,
    0 3px 6px #12355610;
}
.bubble svg {
  width: 26px;
  height: 26px;
  stroke-width: 2;
}
.quick a:nth-child(2) .bubble {
  background: linear-gradient(155deg, #3ebec9, #04798d);
}
.quick a:nth-child(3) .bubble {
  background: linear-gradient(155deg, #7b9cef, #335ec6);
}
.quick a:nth-child(4) .bubble {
  background: linear-gradient(155deg, #ff9e72, #cb5140);
}
.quick a:nth-child(5) .bubble {
  background: linear-gradient(155deg, #4cc3ab, #067e72);
}
.quick a:nth-child(6) .bubble {
  background: linear-gradient(155deg, #49b9f9, #1271bf);
}
.twins {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}
.twins h3,
.twins .row a {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}
.twins .row {
  margin-bottom: 10px;
}
.twins svg {
  color: var(--accent);
}
.twins .row a {
  font-size: 0.9375rem;
  gap: 2px;
  min-height: 44px;
}
.twins .line {
  color: var(--ink);
  font-weight: 500;
  min-height: 44px;
}
.twins .line span:first-child {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
@media (max-width: 62rem) {
  .quick:not(.four) {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .quick a {
    padding: 14px 6px;
  }
}
@media (max-width: 48rem) {
  .hero {
    min-height: 176px;
    border-radius: 20px;
  }
  .copy {
    margin: 20px;
    width: 65%;
  }
  .copy p {
    display: none;
  }
  .copy h1 {
    font-size: 1.4375rem;
  }
  .copy a {
    margin-top: 10px;
    padding: 9px 12px;
    font-size: 0.9375rem;
    gap: 2px;
  }
  .hero img {
    width: min(59%, 300px);
    right: max(-10%, -42px);
  }
  .today {
    font-size: 0.875rem;
  }
  .dashHeading {
    margin: 21px 0 12px;
  }
  .quick {
    gap: 9px;
    margin-bottom: 16px;
  }
  .quick.four {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .quick h3 {
    font-size: 1rem;
    margin: 8px 0 0;
  }
  .quick a > small {
    display: none;
  }
  .twins {
    grid-template-columns: 1fr;
    gap: 14px;
  }
  .twins .row {
    margin-bottom: 4px;
  }
}
</style>
