<script setup>
import { ref, computed, watch } from 'vue'
import { pets, pet } from './pet'
import PetFace from './PetFace.vue'

const props = defineProps({ interactive: Boolean, kind: String })
const pats = ref(0)
const kind = computed(() => props.kind || pet.value)
const current = computed(() => pets.find((p) => p.id === kind.value) || pets[0])
watch(kind, () => {
  pats.value = 0
})
</script>

<template>
  <component
    :is="interactive ? 'button' : 'div'"
    class="station-cat"
    :data-kind="kind"
    :aria-label="interactive ? '摸摸' + current.short : undefined"
    :aria-hidden="!interactive"
    @click="interactive && pats++"
  >
    <svg viewBox="0 0 170 102" aria-hidden="true" stroke-linejoin="round" stroke-linecap="round">
      <path fill="#93cfb4" opacity=".25" d="M12 84Q2 46 33 50C36 0 117-6 132 41Q169 36 157 84Z" />
      <path
        fill="#edae4d"
        d="M42 18q1 7 7 8-6 1-7 8-1-7-7-8 6-1 7-8M142 37q1 5 5 6-4 1-5 6-1-5-5-6 4-1 5-6"
      />
      <g stroke="#39795f" stroke-width="2" fill="#89c99b">
        <path d="M31 70Q10 66 11 49Q26 50 31 70Q16 43 30 37Q41 46 31 70Q34 50 46 52Q47 65 31 70Z" />
        <path fill="#ef9d75" stroke="#92503b" d="M17 65h28l-4 20H21Z" />
        <path stroke="#ffdfb1" stroke-width="4" d="M21 70h20" />
      </g>
      <rect x="7" y="83" width="156" height="8" rx="4" fill="#efbf8c" stroke="#946044" stroke-width="2" />
      <path d="M15 86h28m87 0h14" stroke="#ffe0ac" stroke-width="2" />
      <Transition name="swap">
        <g :key="kind" stroke="#603e32" stroke-width="2.6" :fill="current.color">
          <g v-if="kind === 'cat' || kind === 'dog'" class="tail">
            <path d="M111 76Q134 81 137 65C140 48 161 54 152 70Q144 88 111 82Z" />
            <path v-if="kind === 'cat'" d="M134 75l5 6m2-13 8 4" stroke="#d77a3e" stroke-width="4" />
            <path v-else d="M139 63C145 48 159 56 151 69Z" fill="#fff5da" stroke="none" />
          </g>
          <path d="M55 83Q52 52 87 52Q122 52 120 83Z" />
          <path d="M68 82Q87 51 106 82" fill="#fff4da" stroke="none" />
          <g v-if="kind === 'parrot'" fill="#69b894" stroke="#386953">
            <path d="M65 56Q46 59 50 80Q66 82 65 56ZM109 56Q128 59 124 80Q108 82 109 56Z" />
            <path d="M56 73l3-6m59 6-3-6" stroke="#a7e8ae" />
          </g>
          <g v-if="kind === 'cat'">
            <path d="M65 62Q87 68 109 62L105 71Q87 75 69 71Z" fill="#ff8076" />
            <circle cx="87" cy="74" r="5.8" fill="#ffd861" stroke-width="1.8" />
            <path d="M85 75h4m-2 0v3" stroke-width="1.7" />
            <circle cx="85" cy="72" r="1.3" stroke="none" fill="white" />
          </g>
          <path v-if="kind === 'dog'" d="M64 63Q87 71 110 63L108 72L87 80L66 72Z" fill="#60bda5" />
          <path v-if="kind === 'dog'" d="M87 76c-8-5-3-9 0-6 3-3 8 1 0 6Z" fill="#fff9db" stroke="none" />
          <g transform="translate(87 43) scale(1.07 1.04)">
            <g class="pet-face"><PetFace :kind="kind" /></g>
          </g>
          <g :key="pats" :class="{ greeting: pats }">
            <g v-if="kind === 'hamster'">
              <path fill="#be8052" d="M78 76Q87 58 96 76Q96 85 87 89Q78 85 78 76Z" />
              <path d="M87 72q-3 6 0 12" stroke="#ffe0a1" />
            </g>
            <g
              v-for="side in [-1, 1]"
              :key="side"
              :transform="`translate(${87 + side * (kind === 'hamster' ? 14 : 20)} ${kind === 'hamster' ? 79 : 83})`"
            >
              <g :class="{ 'right-paw': side === 1 }">
                <path
                  d="M-10 0C-10-10 10-10 10 0Q10 9 3 7Q0 9-3 7Q-10 9-10 0Z"
                  :fill="kind === 'parrot' ? '#ffad56' : '#fff5df'"
                />
                <path d="M-3 4v2m6-2v2" stroke="#bb886c" stroke-width="1.6" />
              </g>
            </g>
          </g>
        </g>
      </Transition>
      <path
        v-if="pats"
        :key="pats"
        class="heart"
        fill="#f26455"
        d="M126 17c-17-10-5-20 0-13 9-8 16 5 0 13Z"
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
}
button.station-cat:is(:hover, :focus-visible) :deep(.smile) {
  display: block;
}
button.station-cat:is(:hover, :focus-visible) :deep(.eyes) {
  display: none;
}
@media (prefers-reduced-motion: no-preference) {
  .station-cat:is([data-kind='cat'], [data-kind='dog']) .greeting .right-paw {
    animation: wave 0.72s ease-in-out;
  }
  .station-cat:is([data-kind='hamster'], [data-kind='parrot']) .greeting {
    animation: bounce 0.32s ease-in-out 2;
  }
  @keyframes wave {
    30%,
    70% {
      transform: translate(5px, -13px) rotate(22deg);
    }
    50% {
      transform: translate(1px, -14px) rotate(-15deg);
    }
  }
  @keyframes bounce {
    50% {
      transform: translateY(-4px);
    }
  }
  .swap-enter-active,
  .swap-leave-active {
    transform-origin: 87px 84px;
    transition:
      opacity 0.16s ease,
      transform 0.28s cubic-bezier(0.2, 0.8, 0.28, 1.2);
  }
  .swap-enter-active {
    transition-delay: 0.09s;
  }
  .swap-leave-active {
    transition-duration: 0.14s;
  }
  .swap-enter-from,
  .swap-leave-to {
    opacity: 0;
    transform: translateY(6px) scale(0.92);
  }
  .tail {
    transform-origin: 114px 78px;
    animation: flick 2.6s ease-in-out alternate 2;
  }
  :deep(.eyes) {
    transform-box: fill-box;
    transform-origin: center;
    animation: blink 4.6s infinite;
  }
  .pet-face {
    transform-origin: 0 18px;
    transition: transform 0.35s;
  }
  button.station-cat:is(:hover, :focus-visible) .pet-face {
    transform: translateY(-3px) rotate(-7deg);
  }
  button.station-cat:is(:hover, :focus-visible) .tail {
    animation: flick 0.5s ease-in-out alternate 4;
  }
  .heart {
    animation: purr 1s ease-out forwards;
  }
  @keyframes flick {
    to {
      transform: rotate(-19deg);
    }
  }
  @keyframes blink {
    40%,
    46% {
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
