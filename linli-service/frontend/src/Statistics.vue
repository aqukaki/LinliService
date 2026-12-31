<script setup>
import { onMounted, ref } from "vue";
import {
  Megaphone,
  Wrench,
  MessagesSquare,
  CalendarDays,
  Users,
  Package,
  ArrowRight,
} from "lucide-vue-next";
import { send, qs, dateTime, monthDay } from "./api";
import { label } from "./labels";
const report = ref(),
  error = ref(""),
  from = ref(""),
  to = ref(""),
  loading = ref(false);
const cards = [
  ["notices", "公告发布", Megaphone, "篇"],
  ["repairs", "便民报修", Wrench, "单"],
  ["feedback", "投诉建议", MessagesSquare, "单"],
  ["visits", "访客预约", Users, "次"],
  ["activities", "活动发布", CalendarDays, "场"],
  ["items", "闲置发布", Package, "件"],
];
const blocks = {
  repairs: ["PENDING", "PROCESSING", "COMPLETED", "CANCELLED", "RETURNED"],
  feedback: ["PENDING", "PROCESSING", "COMPLETED", "CANCELLED", "RETURNED"],
  visits: ["PENDING", "APPROVED", "REJECTED", "CANCELLED", "EXPIRED", "ENDED"],
};
async function load() {
  loading.value = true;
  error.value = "";
  try {
    const data = await send(
      "/admin/statistics?" + qs({ from: from.value, to: to.value }),
    );
    report.value = data;
    from.value = data.from;
    to.value = data.to;
  } catch (e) {
    error.value = e.message;
  } finally {
    loading.value = false;
  }
}
onMounted(load);
</script>
<template>
  <Teleport to="#page-head" defer>
    <div class="row">
      <h2>社区业务概览</h2>
      <form class="filters report-range" @submit.prevent="load">
        <input
          type="date"
          aria-label="起始日期"
          v-model="from"
          required
        />至<input type="date" aria-label="结束日期" v-model="to" required />
        <button class="primary" :disabled="loading">查询统计</button>
      </form>
    </div>
  </Teleport>
  <p class="error" v-if="error">{{ error }}</p>
  <section v-if="report">
    <p>
      截至
      {{
        dateTime(report.asOf)
      }}。公告和活动按发布时间，其余业务按首次提交时间统计。
    </p>
    <div class="metrics">
      <div v-for="[key, name, icon, unit] of cards" class="panel">
        <div class="row">{{ name }}<component :is="icon" /></div>
        <strong>{{ report[key].total }}</strong> <small>{{ unit }}</small>
      </div>
    </div>
    <div class="charts">
      <div class="panel" v-for="(states, k) of blocks">
        <div class="row">
          <h3>{{ cards.find((c) => c[0] === k)[1] }}</h3>
          <small v-if="k !== 'visits'"
            >办结率
            {{
              report[k].completionRate == null
                ? "—"
                : report[k].completionRate.toFixed(1) + "%"
            }}</small
          >
        </div>
        <div class="distribution" :class="s" v-for="s of states">
          <span>{{ label(k, s) }}</span>
          <div class="track">
            <div
              :style="{
                width: (100 * report[k][s]) / (report[k].total || 1) + '%',
              }"
            ></div>
          </div>
          <strong>{{ report[k][s] }}</strong>
        </div>
      </div>
    </div>
    <div class="panel row">
      <span
        >有效报名　<strong
          >{{ report.activities.registered }} 人次</strong
        ></span
      ><span
        >取消活动　<strong>{{ report.activities.CANCELLED }} 场</strong></span
      >
      <span
        >在架物品　<strong>{{ report.items.LISTED }} 件</strong></span
      ><span
        >已完成交接　<strong>{{ report.items.COMPLETED }} 件</strong></span
      >
      <RouterLink class="btn" to="/a/users?status=PENDING"
        >核对居民登记 <ArrowRight
      /></RouterLink>
    </div>
    <div class="extra-stats">
      <section class="panel">
        <h3>报修服务质量</h3>
        <div class="line">
          平均受理耗时
          <strong>{{
            report.efficiency.acceptMinutes == null
              ? "—"
              : report.efficiency.acceptMinutes + " 分钟"
          }}</strong>
        </div>
        <div class="line">
          平均办结耗时
          <strong>{{
            report.efficiency.finishMinutes == null
              ? "—"
              : report.efficiency.finishMinutes + " 分钟"
          }}</strong>
        </div>
        <div class="line">
          居民评分
          <strong
            >{{ report.efficiency.rating ?? "—" }} / 5，
            {{ report.efficiency.reviews }} 次评价</strong
          >
        </div>
      </section>
      <section class="panel">
        <h3>报修趋势</h3>
        <small>区间内最近 30 个有提交记录的日期</small>
        <div class="trend" v-if="report.trend.length">
          <div
            v-for="day in [...report.trend].reverse()"
            :key="day.reportDate"
            :title="monthDay(day.reportDate) + '：' + day.amount + ' 单'"
          >
            {{ day.amount
            }}<i
              :style="{
                height:
                  (90 * day.amount) /
                    Math.max(...report.trend.map((d) => d.amount)) +
                  'px',
              }"
            ></i>
            <small>{{ monthDay(day.reportDate) }}</small>
          </div>
        </div>
        <p v-else>区间内暂无报修</p>
      </section>
      <section class="panel">
        <h3>邻里参与</h3>
        <div class="line">
          互助完成 / 发布
          <strong
            >{{ report.community.helpDone }} /
            {{ report.community.helpCount }} 件</strong
          >
        </div>
        <div class="line">
          失物归还 / 发布
          <strong
            >{{ report.community.lostDone }} /
            {{ report.community.lostCount }} 件</strong
          >
        </div>
        <div class="line">
          活动签到 / 有效报名
          <strong
            >{{ report.checked }} /
            {{ report.activities.registered }} 人次</strong
          >
        </div>
      </section>
      <section class="panel">
        <div class="row">
          <h3>设施预约</h3>
          <RouterLink class="btn" to="/a/facilities">管理设施</RouterLink>
        </div>
        <small>按时段开始日，统计预约人数与开放名额</small>
        <div v-for="f in report.facilities" class="line">
          {{ f.name }}
          <strong
            >{{ f.booked }} / {{ f.capacity }}（
            {{ ((100 * f.booked) / f.capacity).toFixed(1) }}%）</strong
          >
        </div>
        <p v-if="!report.facilities.length">区间内暂无开放记录</p>
      </section>
    </div>
  </section>
</template>
<style>
.extra-stats {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  margin-top: 16px;
}
@media (max-width: 52rem) {
  .extra-stats {
    grid-template-columns: 1fr;
  }
}
.extra-stats h3 {
  margin-bottom: 8px;
}
.trend {
  display: flex;
  align-items: end;
  gap: 14px;
  overflow-x: auto;
  padding: 18px 2px;
}
.trend > div {
  text-align: center;
  min-width: 3rem;
  white-space: nowrap;
}
.trend i {
  display: block;
  margin: 4px auto;
  background: var(--accent);
  width: 24px;
  border-radius: var(--r-xs) var(--r-xs) 0 0;
}

.metrics,
.charts {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 15px;
  margin: 22px 0;
}
.metrics .panel {
  padding: 18px;
}
.metrics svg {
  color: var(--accent);
}
.metrics strong {
  font-size: 2rem;
  display: inline-block;
  margin-top: 16px;
}
.charts {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}
.distribution {
  display: grid;
  grid-template-columns: 4.5em minmax(0, 1fr) max-content;
  align-items: center;
  gap: 14px;
  color: var(--muted);
  font-size: 0.9375rem;
  margin-top: 21px;
}
.track {
  height: 9px;
  background: var(--canvas);
  border-radius: 5px;
}
.track div {
  background: var(--accent);
  border-radius: 5px;
  height: 100%;
}
.distribution.PENDING .track div {
  background: var(--warning);
}
.distribution.PROCESSING .track div {
  background: var(--blue);
}
.distribution:is(.CANCELLED, .ENDED, .EXPIRED) .track div {
  background: var(--muted);
}
.distribution:is(.RETURNED, .REJECTED) .track div {
  background: var(--error);
}
.distribution strong {
  text-align: right;
}
@media (max-width: 62rem), (68rem < width < 79rem) {
  .metrics {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .charts {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 38rem) {
  .metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }
}
</style>
