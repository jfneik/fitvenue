<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, MapPin, Star } from 'lucide-vue-next'
import SportEmblem from './SportEmblem.vue'
import { centsToYuan, tagsToArray } from '../utils/format'
import { SPORT_LABELS, sportTheme } from '../utils/view'

const props = defineProps({
  venue: { type: Object, required: true },
  rank: { type: Number, default: 0 }
})
const router = useRouter()

const tags = computed(() => tagsToArray(props.venue?.tags))
const sport = computed(() => sportTheme(props.venue?.tags, props.venue?.name))
const sportLabel = computed(() => SPORT_LABELS[sport.value] || SPORT_LABELS.default)
const score = computed(() => Number(props.venue?.avgScore) || 0)
const distance = computed(() => {
  const n = Number(props.venue?.distanceKm)
  return Number.isFinite(n) && n > 0 ? n.toFixed(2) : ''
})
const hasRank = computed(() => props.rank > 0 && props.rank <= 3)

function goDetail() {
  router.push(`/venue/${props.venue.id}`)
}
</script>

<template>
  <article
    class="vcard fv-card"
    role="button"
    tabindex="0"
    :aria-label="`预约 ${venue.name || '未命名场馆'}`"
    @click="goDetail"
    @keydown.enter.prevent="goDetail"
    @keydown.space.prevent="goDetail"
  >
    <div class="cover court-art court-lines fv-noise" :class="[sport, { 'has-rank': hasRank }]">
      <img
        v-if="venue.cover"
        :src="venue.cover"
        :alt="venue.name"
        loading="lazy"
        @error="(e) => (e.target.style.display = 'none')"
      />
      <SportEmblem class="art-emblem" :sport="sport" />
      <span v-if="hasRank" class="rank fv-mono" :class="`r${rank}`">{{ rank }}</span>
      <span v-if="distance" class="dist fv-mono">
        <MapPin :size="11" :stroke-width="2" aria-hidden="true" />
        {{ distance }} km
      </span>
      <span v-else class="sport-badge">{{ sportLabel }}</span>
      <span v-if="score > 0" class="score fv-mono">
        <Star :size="11" :stroke-width="2" fill="currentColor" aria-hidden="true" />
        {{ score.toFixed(1) }}
      </span>
    </div>

    <div class="body">
      <h3 class="name" :title="venue.name">{{ venue.name || '未命名场馆' }}</h3>
      <div class="meta">
        <span class="addr">
          <MapPin :size="12" :stroke-width="1.8" class="addr-ic" aria-hidden="true" />
          {{ venue.city }} · {{ venue.address || '—' }}
        </span>
      </div>
      <div class="tags">
        <span v-for="t in tags.slice(0, 3)" :key="t" class="tag">{{ t }}</span>
      </div>
      <div class="foot">
        <div class="price">
          <span class="cur">¥</span>
          <span class="val fv-mono">{{ centsToYuan(venue.basePriceCents) }}</span>
          <span class="unit">/小时起</span>
        </div>
        <span class="go">
          立即预约
          <ArrowRight :size="13" :stroke-width="2" class="go-arrow" aria-hidden="true" />
        </span>
      </div>
    </div>
  </article>
</template>

<style scoped>
.vcard {
  position: relative;
  overflow: hidden;
  cursor: pointer;
  display: flex;
  flex-direction: column;
}
.vcard:focus-visible {
  outline: 2px solid var(--fv-primary);
  outline-offset: 2px;
}
.vcard::after {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: inherit;
  padding: 1px;
  background: var(--fv-ring-grad);
  -webkit-mask: linear-gradient(var(--fv-on-brand) 0 0) content-box, linear-gradient(var(--fv-on-brand) 0 0);
  -webkit-mask-composite: xor;
  mask: linear-gradient(var(--fv-on-brand) 0 0) content-box, linear-gradient(var(--fv-on-brand) 0 0);
  mask-composite: exclude;
  opacity: 0;
  transition: opacity var(--fv-trans);
  pointer-events: none;
}
.vcard:hover::after,
.vcard:focus-visible::after {
  opacity: 1;
}
.vcard:hover {
  transform: translateY(-5px);
  box-shadow: var(--fv-shadow-lg);
  border-color: var(--fv-primary-tint-border);
}

.cover {
  position: relative;
  height: 138px;
  flex-shrink: 0;
}
.cover img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  z-index: 1;
  transition: transform 0.5s var(--fv-ease);
}
.vcard:hover .cover img {
  transform: scale(1.06);
}
.art-emblem {
  position: absolute;
  inset: 0;
  transition: transform 0.45s var(--fv-ease);
}
.vcard:hover .art-emblem {
  transform: scale(1.04) translateX(-2px);
}

.dist,
.score,
.sport-badge {
  position: absolute;
  top: 10px;
  z-index: 2;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  color: var(--fv-on-dark);
  background: var(--fv-glass-dark);
  border: 1px solid rgba(255, 255, 255, 0.16);
  backdrop-filter: blur(8px);
}
.dist,
.sport-badge {
  left: 10px;
}
.cover.has-rank .dist,
.cover.has-rank .sport-badge {
  left: 42px;
}
.score {
  right: 10px;
  color: var(--fv-gold-soft);
}

.rank {
  position: absolute;
  top: 10px;
  left: 10px;
  z-index: 2;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 800;
  color: var(--fv-on-dark);
  border: 1px solid rgba(255, 255, 255, 0.42);
  box-shadow: 0 2px 8px rgba(15, 27, 45, 0.35);
}
.rank.r1 { background: var(--fv-rank-1); }
.rank.r2 { background: var(--fv-rank-2); }
.rank.r3 { background: var(--fv-rank-3); }

.body {
  padding: 14px 16px 15px;
  display: flex;
  flex-direction: column;
  gap: 7px;
  flex: 1;
}
.name {
  margin: 0;
  font-size: 16px;
  font-weight: 750;
  color: var(--fv-text);
  letter-spacing: -0.01em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.meta .addr {
  color: var(--fv-text-3);
  font-size: 12.5px;
  display: flex;
  align-items: center;
  gap: 4px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.addr-ic {
  flex-shrink: 0;
}
.tags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  min-height: 22px;
}
.tag {
  font-size: 11px;
  padding: 1px 9px;
  border-radius: 999px;
  color: var(--fv-text-2);
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
}

.foot {
  margin-top: auto;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  padding-top: 9px;
  border-top: 1px dashed var(--fv-border);
}
.price {
  color: var(--fv-primary);
  display: flex;
  align-items: baseline;
  gap: 2px;
}
.price .cur {
  font-size: 13px;
  font-weight: 700;
}
.price .val {
  font-size: 22px;
  font-weight: 800;
  letter-spacing: -0.03em;
}
.price .unit {
  font-size: 11.5px;
  color: var(--fv-text-3);
}
.go {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12.5px;
  font-weight: 650;
  color: var(--fv-text-3);
  transition: color var(--fv-trans-fast);
}
.go-arrow {
  transition: transform var(--fv-trans-fast);
}
.vcard:hover .go {
  color: var(--fv-primary);
}
.vcard:hover .go-arrow {
  transform: translateX(3px);
}
</style>
