<script setup>
import { ref, watch } from 'vue'
import { Moon, Sun, Pause, Play, Store } from 'lucide-vue-next'

defineProps({ market: String })
const night = ref(matchMedia('(prefers-color-scheme: dark)').matches)
const paused = ref(false)
try {
  const saved = JSON.parse(localStorage.getItem('linli.street'))
  if (typeof saved?.night === 'boolean') night.value = saved.night
  if (typeof saved?.paused === 'boolean') paused.value = saved.paused
} catch {
  // The scene also works without persistent preferences.
}
watch([night, paused], ([night, paused]) => {
  try {
    localStorage.setItem('linli.street', JSON.stringify({ night, paused }))
  } catch {
    /* Private browsing */
  }
})
</script>

<template>
  <div class="postcard" :class="{ night, paused }">
    <div class="panorama">
      <svg viewBox="0 0 1000 300" aria-hidden="true" xmlns="http://www.w3.org/2000/svg">
        <defs>
          <g id="camphor">
            <path
              fill="currentColor"
              d="M-1-119c21 0 22 19 29 26 20 18 9 27 14 38 15 35-21 39-41 38-21 2-55 0-43-34 4-12-2-24 13-36 10-9 7-31 28-32Z"
            />
            <path
              fill="#fff7b2"
              opacity=".28"
              d="M-40-60c1-21 9-19 16-36 6-16 16-25 28-22-25 19-16 42-44 58"
            />
            <path
              fill="none"
              stroke="#23574c"
              stroke-width="4"
              stroke-linecap="round"
              d="M0 0v-84m0 51-23-18m23-1 19-18"
            />
          </g>
          <g id="balcony">
            <rect width="27" height="32" rx="3" fill="var(--glass)" />
            <path d="M14 1v30M0 10h27" stroke="#fff2c9" stroke-width="2" />
            <path d="M-2 23h31m-28 0v10m6-10v10m6-10v10m6-10v10m6-10v10" stroke="#387973" fill="none" />
            <path d="M-4 34h35" stroke="#fff8d7" stroke-width="5" />
          </g>
          <g id="cloud">
            <path fill="white" d="M0 28Q3 17 19 17C26-1 47-8 61 11 74 5 83 10 87 20q16-2 22 8Z" />
            <path stroke="white" stroke-linecap="round" stroke-width="4" d="M14 36h37m12 0h5" />
          </g>
          <g id="daisy">
            <path
              stroke="#fff7dd"
              stroke-width="6"
              stroke-linecap="round"
              d="M-5 0H5M0-5V5m-4-9 8 8m-8 0 8-8"
            />
            <circle r="3.2" fill="#ffae34" />
          </g>
          <g id="gull" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round">
            <path d="M0 0q9 0 13 8 2-9 12-11" />
          </g>
          <pattern id="ties" width="21" height="10" patternUnits="userSpaceOnUse">
            <path d="M7 0 3 10" stroke="#6d6058" stroke-width="6" />
          </pattern>
        </defs>

        <!-- Sky and the far shore -->
        <g class="stars" fill="#fff8b4">
          <path
            v-for="i in 24"
            :key="i"
            :transform="'translate(' + (430 + ((i * 137) % 560)) + ' ' + ((i * 61) % 132) + ')'"
            d="M0-4 1-1 4 0 1 1 0 4-1 1-4 0-1-1Z"
          />
        </g>
        <g class="sunlight">
          <circle cx="578" cy="81" r="61" fill="#fff8be" opacity=".36" />
          <circle cx="578" cy="81" r="46" fill="#ffda72" />
        </g>
        <path class="stars" fill="#fff4bc" d="M592 38a42 42 0 1 0 25 67 47 47 0 0 1-25-67" />
        <g class="clouds">
          <use href="#cloud" x="416" y="76" />
          <use href="#cloud" x="763" y="28" />
          <use href="#cloud" transform="translate(375 31) scale(.49)" />
          <use href="#cloud" transform="translate(565 101) scale(.62)" />
        </g>
        <g class="gulls">
          <use href="#gull" x="493" y="40" />
          <use href="#gull" transform="translate(460 57) scale(.68)" />
          <use href="#gull" transform="translate(516 26) scale(.47)" />
        </g>
        <g class="town">
          <path
            fill="#a9d8cb"
            d="M0 177Q46 171 119 206L330 218Q458 188 512 154T640 153Q710 121 781 139L1000 77V249H0Z"
          />
          <path fill="#76bdb0" d="M277 225Q414 188 493 190T640 165Q700 114 805 144L1000 89V250H0Z" />
          <g fill="#fdf2d0">
            <path d="M426 202v-22h16v22h5v-34h17v34h7v-19h23v19h6v-42h15v42h5v-20h31v20Z" />
            <path
              d="M503 169v27m7-26v26m-56-20v18m-21-9v11"
              stroke="#94c9ba"
              stroke-width="4"
              stroke-dasharray="4 4"
            />
          </g>
          <path fill="#74cbd2" d="M0 210Q94 201 249 205L568 200 733 240H0Z" />
          <path
            class="ripples"
            d="M38 217h47m177-4h39m38 9h90m6-13h30m-363 13h40m230-11h18m-195 5h48"
            stroke="#dbf7e6"
            stroke-width="3"
            stroke-linecap="round"
          />
          <path fill="#ffe7ac" d="M0 234h1000v66H0z" />

          <!-- Terraced homes -->
          <path fill="#ffdf9c" d="M583 228v-92h60V98h91v130Z" />
          <path fill="#fff4db" d="M648 99h67v126h-67Z" />
          <path fill="#408a83" d="M640 99v-7h91v7Zm-65 41v-8h70v8Z" />
          <path stroke="#3f7770" fill="none" d="M660 88V66h9m-14 7h21m-16 8h-9m44 10V70h11v21" />
          <use
            v-for="i in 3"
            :key="i"
            href="#balcony"
            :transform="'translate(' + (650 + (i - 1) * 35) + ' 109) scale(.82)'"
          />
          <use href="#balcony" x="599" y="151" />
          <use href="#camphor" transform="translate(560 224) scale(.64)" color="#478d72" />
          <use href="#camphor" transform="translate(613 232) scale(.7)" color="#91bb57" />
          <use href="#camphor" transform="translate(675 222) scale(.8)" color="#509654" />
          <path fill="#f1a168" d="M840 100h132v120H840Z" />
          <path fill="#ffe6ad" d="M878 98h84v112h-84Z" />
          <path fill="#4c8f89" d="M844 101l28-38h64l42 38Z" />
          <path fill="#fff1d0" d="m876 101 42-38 42 38Z" />
          <circle cx="918" cy="89" r="7" fill="#36787b" />
          <use href="#balcony" x="883" y="110" />
          <use href="#balcony" x="923" y="110" />
          <use href="#camphor" transform="translate(980 228) scale(1.42)" color="#388463" />
          <use href="#camphor" transform="translate(932 230) scale(.92)" color="#83b83f" />

          <!-- The striped awning of the corner shop -->
          <path fill="#edac70" d="M721 221v-91h-25l30-47h104l46 47v91Z" />
          <path fill="#fff1c6" d="M754 221V122l54-44 59 44v99Z" />
          <path fill="#e46a44" d="m688 131 32-54h92l69 54h-17l-56-43-53 43Z" />
          <path fill="#f6894a" d="m688 131 32-54h92l-70 54Z" />
          <path
            d="m734 79-36 50m52-50-39 50m54-50-42 50m59-50-47 50"
            stroke="#e4793d"
            stroke-width="3"
          />
          <rect x="710" y="138" width="34" height="71" fill="#327575" />
          <rect x="764" y="149" width="94" height="64" fill="var(--glass)" />
          <path stroke="#faf3c9" stroke-width="5" d="M799 152v63m26-63v63" />
          <path fill="#ee875d" d="M798 214v-33a13 13 0 0 1 26 0v33Z" />
          <circle cx="818" cy="197" r="2" fill="#ffe88b" />
          <g v-for="i in 8" :key="i" :transform="'translate(' + (744 + 16 * i) + ' 139)'">
            <path d="M0 0h15l4 18v4a8 8 0 0 1-16 0v-4Z" :fill="i % 2 ? '#fff9d9' : '#fa7044'" />
          </g>
          <path
            fill="#386f53"
            d="M450 230q7-35 48-20 5-23 34-15 17-20 34-7 23-18 44 16 15-4 26 2 26-40 57-16 40-14 45 20 28 4 42 24h-330ZM848 232c-9-37 35-52 53-29q10-16 23-8 21-37 52-8 28-12 36 12v35Z"
          />
          <path
            fill="#96bf56"
            d="M363 235q26-16 54-10 33-30 69-9 24-20 55-7 29-27 75 12 33-33 78 3l18 14Zm541 0q15-35 43-19 53-47 84 12v10Z"
          />
          <path stroke="#31655b" stroke-width="4" fill="none" d="M0 239h1000M0 220h1000M0 231h1000" />
          <path
            v-for="i in 23"
            :key="i"
            :d="'M' + (i * 45 - 30) + ' 217v23'"
            stroke="#31655b"
            stroke-width="4"
          />
          <path fill="#d1b390" d="M0 253h1000v12H0z" />
          <path fill="url(#ties)" d="M0 254h1000v10H0z" />
          <path stroke="#4f544e" stroke-width="4" d="M0 255h1000M0 264h1000" />
        </g>

        <!-- A two-ended streetcar stops at the market before crossing the waterfront. -->
        <g fill="none" stroke="#365b61">
          <path d="M0 174H1000" stroke-width="1.5" />
          <path
            d="M458 239v-89m-19 22h37l-18-15m445 82v-89m-19 22h37l-18-15"
            stroke-width="4"
            stroke-linejoin="round"
          />
        </g>
        <g class="tram">
          <path
            d="m96 196-17-12 22-10 20 10-22 12m-16-22h37"
            fill="none"
            stroke="#2f4e50"
            stroke-width="3"
          />
          <ellipse cx="109" cy="258" rx="111" ry="5" fill="#332330" opacity=".24" />
          <rect x="13" y="230" width="192" height="21" rx="5" fill="#4f4d42" />
          <circle
            v-for="x in [32, 56, 162, 186]"
            :key="x"
            :cx="x"
            cy="247"
            r="8"
            fill="#9b9784"
            stroke="#303d41"
            stroke-width="5"
          />
          <rect
            x="2"
            y="191"
            width="214"
            height="54"
            rx="10"
            fill="#d44630"
            stroke="#953f2c"
            stroke-width="2"
          />
          <rect x="1" y="196" width="216" height="30" rx="5" fill="#ffefca" />
          <rect x="3" y="188" width="212" height="9" rx="5" fill="#344b4e" />
          <rect x="43" y="184" width="27" height="5" rx="2" fill="#436467" />
          <rect x="147" y="184" width="27" height="5" rx="2" fill="#436467" />
          <path stroke="#ffb65e" d="M2 230h214" />
          <g v-for="x in [9, 57, 78, 99, 120, 141, 190]" :key="x">
            <rect :x="x" y="200" width="17" height="21" rx="3" fill="var(--glass)" />
            <path :d="'M' + (x + 2) + ' 215l10-13h3l-12 16Z'" fill="#fff" opacity=".38" />
          </g>
          <g v-for="x in [31, 163]" :key="x">
            <rect :x="x" y="199" width="22" height="45" rx="2" fill="#ffbd69" stroke="#ac5530" />
            <rect :x="x + 3" y="202" width="16" height="21" rx="2" fill="#405959" />
            <path :d="'M' + (x + 11) + ' 201v42'" stroke="#b27748" />
          </g>
          <rect x="85" y="229" width="46" height="13" rx="4" fill="#fff4c9" />
          <text x="108" y="239" font-size="10" font-weight="800" text-anchor="middle" fill="#973b27">
            邻 里 通
          </text>
          <circle v-for="x in [6, 212]" :key="x" :cx="x" cy="235" r="4" fill="#fff6a1" />
          <path class="stars" fill="#ffec9e" opacity=".4" d="m4 232-61-12v33l61-15Z" />
        </g>
        <g class="verge">
          <path
            fill="#348265"
            d="M0 230q18-29 45-9 27-29 53 13 40-9 47 19 46-14 68 23 38-18 65 5 19-24 73-5 26-19 65-1 35-17 69 7 26-25 79-4 22-19 65-6 34-9 64 9 36-25 71-8 44-19 69 2 28-38 66-22 5-26 45-14 33-29 66-17v90H0Z"
          />
          <path
            fill="#88b94a"
            d="M0 259q13-30 43-14 27-27 59 14 24-3 48 21 28-20 63 9 30-12 53 1 41-27 92 4 54-21 95 0 40-24 100 1 50-23 85-4 28-21 83-3 40-18 94 0 29-34 56-17 54-30 69-7 33-25 60-18v64H0Z"
          />
          <g class="flowers">
            <use
              v-for="(x, i) in [12, 33, 57, 94, 137, 176, 285, 436, 605, 628, 813, 865, 922, 969, 990]"
              :key="x"
              href="#daisy"
              :transform="
                'translate(' +
                x +
                ' ' +
                (288 - Math.max(0, 150 - Math.min(x, 1000 - x)) * 0.23 + ((i % 3) - 1) * 9) +
                ') scale(' +
                ((i % 3) * 0.22 + 0.6) +
                ')'
              "
            />
          </g>
          <path
            stroke="#ffd356"
            stroke-width="8"
            stroke-linecap="round"
            d="M66 277h0m12-15h0m44 4h0m46 20h0m80 0h0m132 1h0m158-5h0m25 8h0m215-9h0m121-8h0m50-7h0m14 17h0"
          />
        </g>
      </svg>
      <RouterLink v-if="market" :to="market" class="market"><Store />闲置小铺</RouterLink>
    </div>
    <div class="sky-controls">
      <button
        class="plain"
        :aria-label="night ? '切换白天街景' : '切换夜晚街景'"
        :title="night ? '切换白天街景' : '切换夜晚街景'"
        @click="night = !night"
      >
        <Sun v-if="night" /><Moon v-else />
      </button>
      <button
        class="plain motion"
        :aria-label="paused ? '播放街景动画' : '暂停街景动画'"
        :title="paused ? '播放街景动画' : '暂停街景动画'"
        @click="paused = !paused"
      >
        <Play v-if="paused" /><Pause v-else />
      </button>
    </div>
    <slot />
  </div>
</template>
<style scoped>
.postcard {
  --glass: #427476;
  position: relative;
  isolation: isolate;
  overflow: hidden;
  color: #133e42;
  background: linear-gradient(165deg, #c5f3f6, #83d2f3 54%, #fff7ca 91%);
}
.postcard::before {
  content: '';
  position: absolute;
  inset: 0;
  background: linear-gradient(165deg, #183055, #354780 52%, #c2859a 94%);
  opacity: 0;
  z-index: -2;
}
.postcard.night {
  --glass: #ffdb84;
  color: #fff8de;
}
.panorama {
  width: 100%;
  position: absolute;
  right: 0;
  bottom: 0;
  z-index: -1;
}
.panorama > svg {
  display: block;
  width: 100%;
  height: auto;
}
.clouds {
  opacity: 0.92;
}
.stars,
.night .sunlight {
  opacity: 0;
}
.night .stars,
.night::before {
  opacity: 1;
}
.night .tram .stars {
  opacity: 0.45;
}
.night .clouds {
  opacity: 0.15;
}
.night .town {
  filter: brightness(0.75) saturate(0.94);
}
.night .verge {
  filter: brightness(0.53);
}
.night .tram {
  filter: drop-shadow(0 0 8px #ffd58988);
}
.sky-controls {
  display: flex;
  position: absolute;
  top: 12px;
  right: 14px;
  color: #153d46;
  border-radius: 32px;
  background: #ffffffad;
  backdrop-filter: blur(12px);
}
.sky-controls button {
  color: inherit;
  border-radius: 50%;
}
.sky-controls button:hover {
  background: #ffffffc9;
}
.sky-controls svg,
.market svg {
  width: 17px;
  height: 17px;
}
.market {
  display: flex;
  position: absolute;
  top: 39%;
  left: 81%;
  translate: -50% -50%;
  min-height: 44px;
  gap: 6px;
  align-items: center;
  white-space: nowrap;
  background: #fffcec;
  border: 2px solid #fff;
  padding: 0 13px;
  border-radius: 50px;
  box-shadow:
    0 5px 0 #86442952,
    0 6px 15px #8e512b55;
  color: #84321b;
  font-size: 0.875rem;
}
.market::after {
  content: '';
  position: absolute;
  width: 10px;
  height: 10px;
  bottom: -6px;
  left: calc(50% - 5px);
  rotate: 45deg;
  background: inherit;
}
.market:hover {
  background: #ffe38a;
}
.tram {
  transform: translateX(505px);
}
@keyframes ride {
  0%,
  7% {
    transform: translateX(505px);
  }
  49% {
    transform: translateX(-235px);
  }
  49.01% {
    transform: translateX(1020px);
  }
  82%,
  100% {
    transform: translateX(505px);
  }
}
@keyframes drift {
  to {
    transform: translateX(42px);
  }
}
@keyframes bob {
  to {
    transform: translateY(-5px);
  }
}
@keyframes flutter {
  to {
    transform: translate(-48px, 10px);
  }
}
@media (prefers-reduced-motion: no-preference) {
  .postcard::before,
  .stars,
  .sunlight,
  .town,
  .verge,
  .clouds,
  .tram {
    transition:
      opacity 0.65s,
      filter 0.65s;
  }
  .tram {
    animation: ride 15s cubic-bezier(0.43, 0, 0.52, 1) infinite;
  }
  .clouds {
    animation: drift 14s ease-in-out infinite alternate;
  }
  .ripples {
    animation: drift 6s ease-in-out infinite alternate;
  }
  .gulls {
    animation: flutter 5s ease-in-out infinite alternate;
  }
  .flowers {
    animation: bob 2.6s ease-in-out infinite alternate;
  }
  .market {
    animation: bob 1.8s ease-in-out infinite alternate;
  }
  .paused *,
  .market:is(:hover, :focus-visible) {
    animation-play-state: paused;
  }
}
@media (prefers-reduced-motion: reduce) {
  .motion {
    display: none;
  }
}
@media (max-width: 48rem) {
  .sky-controls {
    right: 10px;
    top: 10px;
  }
  .panorama {
    width: 155%;
    max-width: 720px;
  }
  .market {
    font-size: 0.8125rem;
    padding-inline: 10px;
    top: 34%;
  }
}
.station .sky-controls {
  top: 20px;
  right: 3%;
}
@media (max-width: 60rem) {
  .station .panorama {
    width: 150%;
    max-width: 900px;
  }
}
</style>
