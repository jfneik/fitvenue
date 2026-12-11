<script setup>
import { computed } from 'vue'
import {
  Building2,
  Calendar,
  MapPin,
  MessageSquare,
  ReceiptText,
  Search,
  Sparkles,
  Ticket,
  Trophy,
  Users,
  Zap
} from 'lucide-vue-next'

const props = defineProps({
  icon: { type: String, default: 'sparkles' },
  title: { type: String, default: '这里空空如也' },
  description: { type: String, default: '' }
})

const ICON_MAP = {
  venue: Building2,
  building: Building2,
  trophy: Trophy,
  map: MapPin,
  users: Users,
  ticket: Ticket,
  receipt: ReceiptText,
  comment: MessageSquare,
  calendar: Calendar,
  search: Search,
  zap: Zap,
  sparkles: Sparkles,
  // 兼容旧字符映射，避免出现裸 Emoji
  '🏀': Building2,
  '🏸': Building2,
  '🏟️': Building2,
  '🏅': Trophy,
  '📍': MapPin,
  '🤝': Users,
  '🎫': Ticket,
  '🎟️': Ticket,
  '🧾': ReceiptText,
  '💬': MessageSquare,
  '📅': Calendar,
  '⚡': Zap
}

const IconComp = computed(() => ICON_MAP[props.icon] || Sparkles)
</script>

<template>
  <div class="empty">
    <div class="empty-art" aria-hidden="true">
      <svg class="empty-rings" viewBox="0 0 84 84" fill="none">
        <circle cx="42" cy="42" r="39" stroke="currentColor" stroke-opacity="0.16" stroke-width="1.2" stroke-dasharray="4 4" />
        <circle cx="42" cy="42" r="28" stroke="currentColor" stroke-opacity="0.24" stroke-width="1.2" />
      </svg>
      <span class="empty-core">
        <component :is="IconComp" :size="24" :stroke-width="1.75" />
      </span>
    </div>
    <div class="title">{{ title }}</div>
    <div v-if="description" class="desc">{{ description }}</div>
    <div v-if="$slots.default" class="action"><slot /></div>
  </div>
</template>

<style scoped>
.empty {
  padding: 46px 18px;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
}
.empty-art {
  position: relative;
  width: 84px;
  height: 84px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--fv-primary);
}
.empty-rings {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}
.empty-core {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--fv-primary-tint);
  border: 1px solid var(--fv-primary-tint-border);
  color: var(--fv-primary);
}
.title {
  margin-top: 14px;
  font-size: 15px;
  font-weight: 700;
  color: var(--fv-text);
}
.desc {
  margin-top: 5px;
  font-size: 12.5px;
  color: var(--fv-text-3);
  max-width: 360px;
}
.action {
  margin-top: 14px;
}
</style>
