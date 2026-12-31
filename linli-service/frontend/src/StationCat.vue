<script setup>
import { ref } from 'vue'

const props = defineProps({ interactive: Boolean })
const pats = ref(0)
</script>

<template>
  <component
    :is="props.interactive ? 'button' : 'div'"
    class="station-cat"
    :aria-label="interactive ? '摸摸小橘' : undefined"
    :aria-hidden="!interactive"
    @click="interactive && pats++"
  >
    <svg viewBox="0 0 170 102" aria-hidden="true">
      <path
        fill="#9cc7b3"
        opacity=".23"
        d="M5 85q-4-20 11-24c-2-21 16-24 25-14 0-37 37-38 43-14 15-19 45-12 44 13 23-16 44 11 31 39Z"
      />
      <g stroke="#376d55" stroke-width="3" fill="#62aa79" stroke-linejoin="round">
        <path d="M36 66Q4 65 12 44q21 3 24 22Zm0 0q-10-31 3-40 12 14-3 40Zm1 0q2-19 18-22 3 17-18 22Z" />
        <path fill="#f29868" stroke="#af5533" d="m20 63 5 22h23l4-22Z" />
        <path d="M20 66h32" stroke="#fff3bf" />
      </g>
      <g fill="#f7a139" stroke="#683b28" stroke-width="3" stroke-linejoin="round">
        <g class="tail" fill="none" stroke-linecap="round">
          <path d="M124 81q33 2 24-25t8-26" stroke-width="14" />
          <path d="M124 81q33 2 24-25t8-26" stroke="#f7a139" stroke-width="8" />
          <path d="m144 48 6-2m-2 13 6-2" stroke="#c6702f" />
        </g>
        <path d="M76 85q-7-32 34-31t29 31Z" />
        <path d="m117 56-3 9m13-6-4 10" stroke="#c36a21" stroke-width="5" />
        <g class="cat-face">
          <path d="M54 52 56 28Q56 23 71 37q12-4 22 0 15-14 15-8l2 22c13 35-68 35-56 1Z" />
          <path
            d="M59 56q-4 15 21 16t25-16q-12 5-17-3-6-10-12 0-3 8-17 3Z"
            stroke="none"
            fill="#fff3cd"
          />
          <path d="m70 39 4 6m8-9v8m11-5-3 6" stroke="#bc691f" stroke-width="4" />
          <path
            d="M74 61q5 5 8-2 4 7 8 2m-9-4h2l-1 1Z"
            stroke-linecap="round"
            stroke-width="2"
            fill="none"
          />
          <path d="M63 61h-3m40 0h3" stroke="#f78873" stroke-width="4" stroke-linecap="round" />
          <g class="eyes" fill="#43291e" stroke="none">
            <ellipse cx="67" cy="54" rx="2.6" ry="4" />
            <ellipse cx="97" cy="54" rx="2.6" ry="4" />
          </g>
          <path class="smile" d="M62 54q5-8 10 0m20 0q5-8 10 0" fill="none" stroke-linecap="round" />
        </g>
        <path d="M9 86h151" stroke="#ba8254" stroke-width="6" stroke-linecap="round" />
        <path
          fill="#fff2ce"
          d="M60 78q0-11 13-6c6 2 4 16-3 16q-10 1-10-10Zm34 3q0-12 12-8c6 2 4 17-3 17q-9 0-9-9Z"
        />
      </g>
      <path
        v-if="pats"
        :key="pats"
        class="heart"
        fill="#f26455"
        d="M119 15c-14-9-4-18 0-12 8-7 13 5 0 12Z"
      />
    </svg>
  </component>
</template>

<style scoped>
.station-cat {
  display: block;
  width: 126px;
  padding: 0;
  background: none;
  border: none;
}
.station-cat svg {
  display: block;
  width: 100%;
  height: auto;
  opacity: 1;
}
.smile {
  display: none;
}
button.station-cat:is(:hover, :focus-visible) .smile {
  display: block;
}
button.station-cat:is(:hover, :focus-visible) .eyes {
  display: none;
}
@media (prefers-reduced-motion: no-preference) {
  .tail {
    transform-origin: 130px 80px;
    animation: flick 2.6s ease-in-out alternate 2;
  }
  .eyes {
    transform-origin: 82px 54px;
    animation: blink 3.4s 1;
  }
  .cat-face {
    transform-origin: 81px 67px;
    transition: transform 0.35s;
  }
  button.station-cat:is(:hover, :focus-visible) .cat-face {
    transform: translateY(-5px) rotate(-7deg);
  }
  button.station-cat:is(:hover, :focus-visible) .tail {
    animation: flick 0.6s ease-in-out alternate 4;
  }
  .heart {
    animation: purr 1s ease-out forwards;
  }
  @keyframes flick {
    to {
      transform: rotate(-22deg);
    }
  }
  @keyframes blink {
    0%,
    40%,
    46%,
    100% {
      transform: scaleY(1);
    }
    43% {
      transform: scaleY(0.08);
    }
  }
  @keyframes purr {
    from {
      transform: translateY(22px);
    }
    80% {
      opacity: 1;
    }
    to {
      opacity: 0;
    }
  }
}
</style>
