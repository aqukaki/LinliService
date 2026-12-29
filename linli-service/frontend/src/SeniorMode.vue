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
  <button type="button" class="senior-mode" @click="toggle">
    <Undo2 v-if="enabled" aria-hidden="true" />
    <ALargeSmall v-else aria-hidden="true" />
    {{ enabled ? "恢复字号" : "老年人模式" }}
  </button>
</template>

<style>
.senior-mode {
  background: var(--tint);
  border: 1px solid var(--edge);
  padding: 8px 12px;
  border-radius: 24px;
  font-size: 1rem;
  white-space: nowrap;
}
.senior-mode:hover {
  border-color: var(--accent);
}
.bar .senior-mode {
  margin-left: auto;
}
html.senior {
  font-size: 130%;
}
.senior .el-message__content {
  font-size: 1rem;
  line-height: 1.5;
}
.senior :is(button, .btn, input, select, .tabs a) {
  min-height: 50px;
}
.senior .twins .line span:first-child {
  white-space: normal;
}
.senior .auth-form {
  width: 100%;
  max-width: 430px;
}
.senior .auth-wrap {
  padding-inline: 6%;
}
.senior .slogan h1 {
  font-size: 2.4rem;
}
.senior .bar nav a {
  padding-inline: 8px;
}
.senior .bar {
  column-gap: 8px;
}
.senior .bar nav {
  margin-left: 0;
}
.senior .identity span {
  max-width: 5ch;
}
.senior .filters :is(input, select) {
  flex: 1 1 10rem;
  max-width: 100%;
}
.senior .filters input[type="search"] {
  flex-basis: 100%;
}
.senior .line,
.senior .row,
.senior .meta {
  overflow-wrap: anywhere;
}
@media (max-width: 68rem) {
  .senior .bar nav a {
    padding-inline: 2px;
  }
  .senior .content {
    padding-bottom: calc(145px + env(safe-area-inset-bottom));
  }
  html.senior {
    scroll-padding-bottom: 140px;
  }
  .senior .content .quick:not(.four),
  .senior .metrics {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .senior .charts {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 48rem) {
  .senior .slogan h1 {
    font-size: 1.4rem;
  }
  .senior .copy {
    width: 78%;
  }
  .senior .hero img {
    width: 42%;
    right: -5%;
  }
  .senior .tabs a {
    padding-inline: 3px;
  }
  .senior .listing .filters input[type="date"] {
    flex-basis: 100%;
    max-width: 100%;
  }
  .senior .report-range {
    display: grid;
    grid-template-columns: 1fr;
    width: 100%;
    gap: 6px;
  }
  .senior .report-range input[type="date"] {
    width: 100%;
    max-width: 100%;
  }
  .senior .report-range button {
    margin-top: 6px;
  }
  .senior .metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 32rem) {
  .bar nav a {
    flex: 1 1 auto;
  }
  .bar .identity svg {
    display: none;
  }
  .bar .senior-mode {
    padding-inline: 9px;
    gap: 4px;
  }
  .senior .bar .brand,
  .senior .identity {
    font-size: 0.9375rem;
  }
  .senior .bar .brand img {
    display: none;
  }
  .senior .bar .identity span {
    max-width: 24vw;
  }
  .senior .bar {
    column-gap: 4px;
  }
  .senior .bar .senior-mode {
    font-size: 0.9375rem;
  }
  .senior .content .quick:not(.four),
  .senior .tabs:has(a:nth-child(6)) {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .senior .quick a > small {
    display: none;
  }
  .senior .auth-title h2 {
    font-size: 1.45rem;
  }
  .senior .auth-title .senior-mode {
    font-size: 0.9375rem;
    padding-inline: 9px;
  }
  .senior .slogan h1 {
    font-size: 1.25rem;
  }
  .senior .hero .copy {
    margin: 18px;
    width: 90%;
  }
  .senior .hero img {
    width: 36%;
    right: -7%;
  }
}
@media (max-width: 23rem) {
  .bar .brand img,
  .bar .senior-mode svg,
  .senior .senior-mode svg {
    display: none;
  }
  .senior .hero img {
    display: none;
  }
  .senior .art {
    width: 40%;
  }
  .senior .slogan h1 {
    font-size: 1.2rem;
  }
  .senior .metrics {
    grid-template-columns: 1fr;
  }
}
</style>
