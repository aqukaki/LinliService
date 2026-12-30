<script setup>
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
  gap: 13px;
  color: var(--ink);
  padding: 17px 16px;
  overflow-wrap: anywhere;
  box-shadow: none;
}
.service-links h3 {
  font-size: 1rem;
  font-weight: 600;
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
  background: color-mix(in srgb, currentColor 11%, var(--surface));
  width: 40px;
  height: 40px;
  border-radius: var(--r-md);
}
.bubble svg {
  width: 22px;
  height: 22px;
  stroke-width: 2;
}
@media (hover: hover) {
  .service-links a:hover {
    background: color-mix(in srgb, var(--tone) 4%, var(--surface));
    border-color: color-mix(in srgb, var(--tone) 36%, var(--line));
    box-shadow: var(--shade-lift);
  }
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
    padding: 12px 3px;
    gap: 7px;
  }
  .service-links small {
    display: none;
  }
}
</style>
