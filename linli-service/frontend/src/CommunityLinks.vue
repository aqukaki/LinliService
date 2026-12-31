<script setup>
import { ArrowUpRight } from 'lucide-vue-next'
import { useAuth } from './api'
import { communityServices } from './communityServices'

const props = defineProps({ links: Array, quick: Boolean })
const defaults = props.links ? [] : communityServices(useAuth().user.role)
</script>

<template>
  <div class="service-links" :class="quick ? 'quick' : 'community-links'">
    <RouterLink
      v-for="(item, i) in links ?? defaults"
      :key="item.to"
      :to="item.to"
      :style="{ '--order': i, '--tone': 'var(--' + item.tone + ')' }"
      class="panel"
    >
      <span class="bubble"><component :is="item.icon" /></span>
      <div>
        <h3>{{ item.name }}</h3>
        <strong v-if="item.count != null">{{ item.count }} <small>件</small></strong>
        <small v-else>{{ item.hint }}</small>
      </div>
      <span class="stub" aria-hidden="true"><ArrowUpRight /></span>
    </RouterLink>
  </div>
</template>

<style>
.service-links,
.service-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin: 12px 0 24px;
}
.service-grid .service-links {
  display: contents;
}
.service-grid.four {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}
.service-links a {
  display: flex;
  align-items: center;
  position: relative;
  gap: 14px;
  color: var(--ink);
  padding: 16px 40px 16px 17px;
  overflow-wrap: anywhere;
  border-radius: 18px;
  box-shadow: 0 3px 0 color-mix(in srgb, var(--line) 72%, transparent);
}
.service-links h3 {
  font-size: 1.0625rem;
  font-weight: 700;
}
.service-links small {
  display: block;
  font-weight: 400;
  font-size: 0.875rem;
  margin-top: 3px;
}
.service-links strong small {
  display: inline;
}
.bubble {
  display: grid;
  flex: none;
  place-items: center;
  color: var(--tone);
  background: color-mix(in srgb, currentColor 15%, var(--surface));
  width: 49px;
  height: 49px;
  border-radius: 35% 48% 37% 48%;
  rotate: -6deg;
}
.bubble svg {
  width: 26px;
  height: 26px;
  stroke-width: 2;
  fill: color-mix(in srgb, currentColor 17%, var(--surface));
  filter: drop-shadow(0 2px 0 var(--surface));
}
.stub {
  position: absolute;
  right: 0;
  width: 38px;
  inset-block: 10px;
  border-left: 1.5px dashed var(--edge);
  display: grid;
  place-items: center;
  color: var(--muted);
}
.stub svg {
  width: 16px;
  height: 16px;
}
.service-links a::before,
.service-links a::after {
  content: '';
  position: absolute;
  right: 32px;
  width: 10px;
  height: 5px;
  background: var(--canvas);
  border: 1px solid var(--line);
}
.service-links a::before {
  top: -1px;
  border-top: 0;
  border-radius: 0 0 10px 10px;
}
.service-links a::after {
  bottom: -1px;
  border-bottom: 0;
  border-radius: 10px 10px 0 0;
}
@media (prefers-reduced-motion: no-preference) {
  .stub svg {
    transition: transform 0.3s;
  }
  .service-links a:hover .stub svg {
    transform: translate(2px, -3px) scale(1.2);
  }
  .service-links a:hover .bubble {
    rotate: 10deg;
  }
  .bubble {
    transition:
      transform 0.3s,
      rotate 0.4s;
  }
}
@media (hover: hover) {
  .service-links a:hover {
    background: color-mix(in srgb, var(--tone) 7%, var(--surface));
    border-color: color-mix(in srgb, var(--tone) 40%, var(--line));
    box-shadow: 0 5px 0 color-mix(in srgb, var(--tone) 22%, transparent);
  }
  .service-links a:hover .stub {
    color: var(--tone);
  }
}
@media (max-width: 52rem), (min-width: 68rem) and (max-width: 77rem) {
  .service-links a {
    padding-inline: 12px;
  }
  .service-links a::before,
  .service-links a::after,
  .stub {
    display: none;
  }
}
.four .service-links a {
  padding-inline: 12px;
}
:is(.four, html.senior) .service-links a::before,
:is(.four, html.senior) .service-links a::after,
:is(.four, html.senior) .stub {
  display: none;
}
@media (max-width: 52rem) {
  .service-grid,
  .service-links {
    gap: 8px;
  }
  .service-grid.four {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .service-links a {
    flex-direction: column;
    text-align: center;
    padding: 8px 3px;
    gap: 5px;
  }
  .bubble {
    width: 38px;
    height: 38px;
  }
  .bubble svg {
    width: 22px;
    height: 22px;
  }
  .service-links h3 {
    font-size: 0.9375rem;
  }
  .service-links small {
    display: none;
  }
}
</style>
