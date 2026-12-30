<script setup>
import { ref } from "vue";
import { ALargeSmall, Undo2 } from "lucide-vue-next";

const key = "linli.seniorMode";
const root = document.documentElement;
const enabled = ref(root.classList.contains("senior"));
try {
  enabled.value = localStorage.getItem(key) === "true";
} catch {
  // Storage may be disabled. Keep the preference for this page.
}
root.classList.toggle("senior", enabled.value);

function toggle() {
  enabled.value = !enabled.value;
  root.classList.toggle("senior", enabled.value);
  try {
    localStorage.setItem(key, String(enabled.value));
  } catch {
    // The live setting still works without storage.
  }
}
</script>

<template>
  <button
    type="button"
    class="senior-mode"
    :class="{ active: enabled }"
    :aria-pressed="enabled"
    :title="enabled ? '恢复标准字号和界面' : '放大字号，增强对比度和触控按钮'"
    @click="toggle"
  >
    <Undo2 v-if="enabled" aria-hidden="true" />
    <ALargeSmall v-else aria-hidden="true" />
    {{ enabled ? "恢复字号" : "老年人模式" }}
  </button>
</template>

<style>
.senior-mode {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 44px;
  padding: 8px 14px;
  background: var(--tint);
  border: 1px solid var(--edge);
  border-radius: 24px;
  color: var(--accent);
  font-size: 0.9375rem;
  font-weight: 600;
  white-space: nowrap;
}
.senior-mode svg {
  width: 20px;
  height: 20px;
}
.senior-mode:hover {
  background: color-mix(in srgb, var(--tint), var(--surface) 35%);
  border-color: var(--accent);
}
.senior-mode.active,
html.senior .senior-mode {
  background: var(--accent);
  border-color: var(--accent);
  color: var(--on-accent);
  box-shadow: 0 4px 14px color-mix(in srgb, var(--accent) 28%, transparent);
}
html.senior .senior-mode:hover {
  background: color-mix(in srgb, var(--accent), var(--ink) 12%);
  color: var(--on-accent);
}
.bar .senior-mode {
  margin-left: auto;
}

html.senior {
  font-size: 130%;
  --muted: #33495f;
  --edge: #6f91b2;
  --line: #b8d1e7;
}
@media (prefers-color-scheme: dark) {
  html.senior {
    --muted: #cfe0f0;
    --edge: #9bbad4;
    --line: #3f6484;
  }
}
html.senior body {
  line-height: 1.58;
  letter-spacing: 0.01em;
}
html.senior :is(h1, h2, h3) {
  line-height: 1.3;
}
html.senior :is(p, .meta, small) {
  line-height: 1.6;
}
html.senior small,
html.senior .meta {
  font-size: 0.9375rem;
}
html.senior .el-message__content {
  font-size: 1rem;
  line-height: 1.5;
}
html.senior :focus-visible,
html.senior .control:focus-within {
  outline-width: 4px;
  outline-offset: 3px;
}
html.senior .panel {
  border: 1px solid var(--line);
}

/* 更大的触控与输入区域 */
html.senior :is(button, .btn, .tabs a),
html.senior input:not([type="checkbox"]):not([type="radio"]),
html.senior select {
  min-height: 54px;
}
html.senior :is(button, .btn):not(.plain):not(.senior-mode):not(.thumb):not(.person) {
  padding: 12px 20px;
  border-radius: 16px;
  gap: 9px;
}
html.senior :is(button, .btn) svg {
  width: 22px;
  height: 22px;
}
html.senior :is(input:not([type="checkbox"]):not([type="radio"]):not([type="file"]), select) {
  padding: 12px 14px;
  border-width: 1.5px;
  border-radius: 14px;
}
html.senior textarea {
  padding: 12px 14px;
  border-width: 1.5px;
  border-radius: 14px;
}
html.senior .control {
  border-width: 1.5px;
  border-radius: 16px;
  padding-left: 16px;
}
html.senior .control input {
  min-height: 56px;
}
html.senior .plain {
  min-width: 46px;
  min-height: 46px;
}
html.senior label {
  font-size: 1.0625rem;
  gap: 10px;
}
html.senior form {
  gap: 20px;
}
html.senior input[type="checkbox"] {
  accent-color: var(--accent);
}

/* 首页与社区入口 */
html.senior .hero {
  border: 1px solid var(--line);
}
html.senior .copy h1 {
  line-height: 1.3;
}
html.senior .quick {
  gap: 14px;
}
html.senior .quick a {
  border: 1px solid var(--line);
  padding: 18px 10px;
}
html.senior .bubble {
  width: 56px;
  height: 56px;
  border-radius: 18px;
}
html.senior .bubble svg {
  width: 30px;
  height: 30px;
}
html.senior .quick h3 {
  font-size: 1.0625rem;
  margin: 12px 0 4px;
  line-height: 1.35;
}
html.senior .quick small {
  font-size: 0.875rem;
  line-height: 1.5;
}
html.senior .community-links a {
  border: 1px solid var(--line);
  padding: 18px;
}
html.senior .community-links svg {
  width: 48px;
  height: 48px;
  padding: 11px;
  border-radius: 16px;
}
html.senior .community-links small {
  font-size: 0.875rem;
  line-height: 1.5;
}

/* 列表、标签与表单区 */
html.senior .line {
  padding-block: 20px;
  gap: 14px;
}
html.senior .line h3 {
  font-size: 1.0625rem;
  line-height: 1.45;
}
html.senior .tag {
  font-size: 0.9375rem;
  padding: 6px 12px;
}
html.senior .empty {
  font-size: 1rem;
}
html.senior .twins .row {
  margin-bottom: 14px;
}
html.senior .twins .row a {
  min-height: 48px;
  font-size: 0.9375rem;
}
html.senior .twins .line {
  min-height: 56px;
  padding-block: 16px;
}
html.senior .twins .line span:first-child {
  white-space: normal;
}
html.senior .tabs {
  padding: 6px;
  border-radius: 20px;
  gap: 6px;
}
html.senior .tabs a {
  padding: 12px 16px;
  font-size: 0.9375rem;
}
html.senior .filters {
  gap: 12px;
}
html.senior .filters :is(input, select) {
  flex: 1 1 10rem;
  max-width: 100%;
}
html.senior .filters input[type="search"] {
  flex-basis: 100%;
}
html.senior .auth-form {
  width: 100%;
  max-width: 440px;
}
html.senior .auth-wrap {
  padding-inline: 5%;
}
html.senior .auth-form p {
  line-height: 1.65;
}
html.senior dialog {
  padding: 26px;
  width: min(560px, 94vw);
}
html.senior dialog .actions {
  gap: 10px;
}

/* 顶部导航和登录页封面 */
html.senior .bar {
  column-gap: 8px;
  min-height: 80px;
}
html.senior .bar nav {
  margin-left: 0;
}
html.senior .bar nav a {
  padding-inline: 8px;
  min-height: 54px;
}
html.senior .identity span {
  max-width: 5ch;
}
html.senior .slogan h1 {
  font-size: 2.4rem;
}
html.senior .line,
html.senior .row,
html.senior .meta {
  overflow-wrap: anywhere;
}

/* 邻里私信 */
html.senior .face {
  width: 48px;
  height: 48px;
}
html.senior .person {
  padding: 15px 12px;
}
html.senior .dm-body {
  font-size: 1rem;
  padding: 13px 18px;
  max-width: 86%;
}
html.senior .dm-msg small {
  font-size: 0.875rem;
}
html.senior .dm-send textarea {
  min-height: 64px;
  height: 4.5rem;
  padding: 10px 8px;
  border: none;
}

@media (max-width: 68rem) {
  html.senior nav {
    padding: 10px 4px calc(10px + env(safe-area-inset-bottom));
  }
  html.senior nav a {
    min-height: 68px;
    gap: 5px;
    padding: 8px 4px;
    font-weight: 600;
  }
  html.senior nav a svg {
    width: 26px;
    height: 26px;
  }
  html.senior nav a.active {
    box-shadow: inset 0 0 0 2px
      color-mix(in srgb, var(--accent) 38%, transparent);
  }
  html.senior .bar nav a {
    padding-inline: 4px;
  }
  html.senior .content {
    padding-bottom: calc(128px + env(safe-area-inset-bottom));
  }
  html.senior {
    scroll-padding-bottom: 124px;
  }
  html.senior .metrics {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  html.senior .charts {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 45rem) {
  html.senior .quick,
  html.senior .quick.four,
  html.senior .community-links,
  html.senior .community-links.staff {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 12px;
  }
  html.senior .quick a {
    padding: 16px 8px;
  }
  html.senior .community-links a {
    padding: 14px 8px;
  }
}
@media (max-width: 48rem) {
  html.senior .hero {
    min-height: 0;
  }
  html.senior .hero .copy {
    width: auto;
    margin: 22px;
  }
  html.senior .hero img {
    display: none;
  }
  html.senior .copy h1 {
    font-size: 1.5rem;
    margin: 8px 0 6px;
  }
  html.senior .copy p {
    display: block;
    font-size: 0.9375rem;
    line-height: 1.55;
  }
  html.senior .copy a {
    margin-top: 14px;
    padding: 12px 18px;
    font-size: 1rem;
  }
  html.senior .today {
    font-size: 0.9375rem;
  }
  html.senior .quick h3 {
    font-size: 1rem;
    margin: 8px 0 2px;
  }
  html.senior .quick a > small {
    display: block;
    font-size: 0.875rem;
  }
  html.senior .community-links {
    gap: 10px;
  }
  html.senior .community-links a {
    flex-direction: column;
    text-align: center;
    gap: 8px;
    font-size: 1rem;
  }
  html.senior .community-links small {
    display: none;
  }
  html.senior .twins {
    grid-template-columns: 1fr;
    gap: 14px;
  }
  html.senior .slogan h1 {
    font-size: 1.4rem;
  }
  html.senior .art {
    width: 42%;
  }
  html.senior .tabs a {
    padding-inline: 4px;
  }
  html.senior .listing .filters input[type="date"] {
    flex-basis: 100%;
    max-width: 100%;
  }
  html.senior .report-range {
    display: grid;
    grid-template-columns: 1fr;
    width: 100%;
    gap: 6px;
  }
  html.senior .report-range input[type="date"] {
    width: 100%;
    max-width: 100%;
  }
  html.senior .report-range button {
    margin-top: 6px;
  }
  html.senior .metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 32rem) {
  html.senior nav {
    gap: 2px;
    padding-inline: 2px;
  }
  html.senior .bar nav a {
    padding-inline: 2px;
    letter-spacing: 0;
  }
  html.senior .bar .brand,
  html.senior .identity {
    font-size: 0.9375rem;
  }
  html.senior .bar .brand img {
    display: none;
  }
  html.senior .bar .identity span {
    display: none;
  }
  html.senior .bar {
    column-gap: 4px;
  }
  html.senior .bar .senior-mode {
    font-size: 0.9375rem;
    padding-inline: 10px;
    gap: 5px;
  }
  html.senior .tabs:has(a:nth-child(6)) {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  html.senior .auth-title h2 {
    font-size: 1.45rem;
  }
  html.senior .auth-title .senior-mode {
    font-size: 0.9375rem;
    padding-inline: 10px;
  }
  html.senior .slogan h1 {
    font-size: 1.25rem;
  }
  html.senior .hero .copy {
    margin: 20px;
  }
}
@media (max-width: 24rem) {
  html.senior .bar {
    column-gap: 2px;
  }
  html.senior .bar .brand {
    font-size: 0.875rem;
  }
  html.senior .bar .senior-mode {
    font-size: 0.875rem;
    padding-inline: 8px;
    gap: 4px;
  }
  html.senior .bar .plain {
    min-width: 44px;
    min-height: 44px;
    padding: 5px;
  }
}
@media (max-width: 23rem) {
  .bar .brand img,
  .bar .senior-mode svg,
  .senior .senior-mode svg {
    display: none;
  }
  html.senior .hero img {
    display: none;
  }
  html.senior .art {
    width: 40%;
  }
  html.senior .slogan h1 {
    font-size: 1.2rem;
  }
  html.senior .metrics {
    grid-template-columns: 1fr;
  }
}
</style>
