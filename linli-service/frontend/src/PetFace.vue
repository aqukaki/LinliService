<script setup>
defineProps({ kind: String })
</script>

<template>
  <g stroke="#603e32" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round">
    <g v-if="kind === 'cat'" fill="#ffb357">
      <path d="M-31-7Q-32-34-26-32Q-21-32-12-23Q0-26 12-23Q24-35 28-32Q32-30 31-7C50 33-50 33-31-7Z" />
      <path fill="#ff8978" stroke="none" d="M-27-12L-26-26L-17-19ZM27-12L26-26L17-19Z" />
      <path stroke="#dc7738" stroke-width="4" d="M-10-19l2 5M0-21v7M10-19l-2 5" />
      <path fill="#fff6dd" stroke="none" d="M-32 5Q-17 13-7 4Q0-4 7 4Q17 13 32 5C28 27-28 27-32 5" />
      <path stroke-width="1.8" d="M-28 6l-10-2M-27 10l-9 3M28 6l10-2M27 10l9 3" />
    </g>
    <g v-else-if="kind === 'dog'">
      <path fill="#ffce74" d="M-30-3C-30-37 30-37 30-3C45 32-45 32-30-3Z" />
      <path fill="#b97348" d="M-19-19C-33-28-46 5-34 7Q-22 10-19-19ZM19-19C33-28 46 5 34 7Q22 10 19-19Z" />
      <path stroke="#fff1cc" stroke-width="4" d="M-16-12l4-1M16-12l-4-1" />
      <ellipse cy="10" rx="15" ry="11" fill="#fff4d8" stroke="none" />
      <path fill="#ff8b82" stroke-width="2" d="M-5 10v3a5 5 0 0 0 10 0v-3L0 7Z" />
      <path d="M0 10v3" stroke="#d85265" stroke-width="1.5" />
    </g>
    <g v-else-if="kind === 'parrot'">
      <path
        fill="#ffdc67"
        d="M-31 0Q-31-21-8-24C-25-35-11-40-2-30C-6-42 10-39 6-28Q23-38 12-23Q31-19 31 0C36 31-36 31-31 0Z"
      />
      <path fill="#fff3c4" stroke="none" d="M0-8C-22-29-48 20 0 21C48 20 22-29 0-8" />
      <path fill="#ff9040" stroke-width="2" d="M-8 7Q0-6 8 7Q7 14 0 17Q-7 14-8 7Z" />
      <path d="M-6 9Q0 6 6 9" fill="none" stroke-width="1.6" />
    </g>
    <g v-else fill="#edaa71">
      <g v-for="x in [-21, 21]" :key="x">
        <circle :cx="x" cy="-18" r="9" />
        <circle :cx="x" cy="-18" r="5.5" fill="#ffada1" stroke="none" />
      </g>
      <path d="M-28-5C-24-31 24-31 28-5C47 13 25 27 0 22C-25 27-47 13-28-5Z" />
      <path
        fill="#fff6e5"
        stroke="none"
        d="M0-19C-7-17-3 3-19 2C-40-4-38 26 0 20C38 26 40-4 19 2C3 3 7-17 0-19Z"
      />
      <rect x="-3" y="8" width="6" height="7" rx="2" fill="white" stroke-width="1.5" />
    </g>
    <g v-for="x in [-14, 14]" :key="x">
      <g :transform="`translate(${x * 1.5} 8)`">
        <ellipse rx="6" :ry="kind === 'parrot' ? 5 : 3.6" fill="#ff9089" stroke="none" />
        <path d="M-1-1l-1 2m4-2-1 2" stroke="#ffd2bd" stroke-width="1.4" />
      </g>
      <g class="eyes" stroke="none">
        <ellipse :cx="x" cy="-1" rx="5" ry="5.9" fill="#39282b" />
        <ellipse :cx="x" cy="2" rx="3.1" ry="1.6" fill="#855343" />
        <circle :cx="x - 1.5" cy="-3.2" r="2" fill="white" />
        <circle :cx="x + 2" cy="0.6" r="1" fill="#fff6de" />
      </g>
      <path class="smile" :d="`M${x - 5} 0q5-8 10 0`" fill="none" />
    </g>
    <g v-if="kind !== 'parrot'" stroke-width="2">
      <path d="M0 6V8M-7 8Q-4 13 0 8Q4 13 7 8" fill="none" />
      <g v-if="kind === 'dog'" stroke="none">
        <ellipse cy="4" rx="5" ry="3.5" fill="#402d29" />
        <ellipse cx="-1.5" cy="2.8" rx="1.6" ry=".8" fill="#ffebd5" />
      </g>
      <path v-else d="M-3 4Q0 2 3 4L0 6Z" fill="#f98980" stroke="#b85a4e" />
    </g>
  </g>
</template>

<style scoped>
.smile {
  display: none;
}
</style>
