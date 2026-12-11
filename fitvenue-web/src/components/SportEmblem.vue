<script setup>
defineProps({
  sport: { type: String, default: 'default' }
})
</script>

<template>
  <svg
    class="sport-emblem"
    viewBox="0 0 180 120"
    fill="none"
    xmlns="http://www.w3.org/2000/svg"
    aria-hidden="true"
  >
    <!-- 底层球场建筑线条 -->
    <g stroke="currentColor" stroke-opacity="0.18" stroke-width="1.2">
      <rect x="14" y="14" width="152" height="92" rx="10" />
      <line x1="90" y1="14" x2="90" y2="106" stroke-dasharray="4 4" />
      <circle cx="90" cy="60" r="24" />
    </g>

    <!-- 羽毛球：战术双层羽球与球拍线网 -->
    <g v-if="sport === 'badminton'" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round">
      <circle cx="122" cy="54" r="32" stroke-opacity="0.16" stroke-width="1.5" />
      <path d="M104 42l22-16 26 26-16 22z" fill="currentColor" fill-opacity="0.12" stroke-opacity="0.45" stroke-width="1.5" />
      <path d="M114 35l20 20M122 29l20 20M111 49l18-13" stroke-opacity="0.32" stroke-width="1.2" />
      <path d="M104 42l-10 10a9 9 0 0 0 12.7 12.7l10-10" stroke-opacity="0.88" stroke-width="2" fill="currentColor" fill-opacity="0.2" />
      <path d="M89 67l-16 16" stroke-opacity="0.6" stroke-width="2.2" />
      <circle cx="148" cy="28" r="3" fill="currentColor" fill-opacity="0.55" stroke="none" />
    </g>

    <!-- 篮球：三分弧与球体双层纹路 -->
    <g v-else-if="sport === 'basketball'" stroke="currentColor" stroke-linecap="round">
      <path d="M150 20a54 54 0 0 0 0 80" stroke-opacity="0.22" stroke-width="1.5" />
      <circle cx="122" cy="60" r="30" fill="currentColor" fill-opacity="0.14" stroke-opacity="0.82" stroke-width="2" />
      <line x1="92" y1="60" x2="152" y2="60" stroke-opacity="0.6" stroke-width="1.6" />
      <line x1="122" y1="30" x2="122" y2="90" stroke-opacity="0.6" stroke-width="1.6" />
      <path d="M102 38c10 12 10 32 0 44" stroke-opacity="0.72" stroke-width="1.6" />
      <path d="M142 38c-10 12-10 32 0 44" stroke-opacity="0.72" stroke-width="1.6" />
    </g>

    <!-- 网球：发球区双线与球体曲线 -->
    <g v-else-if="sport === 'tennis'" stroke="currentColor" stroke-linecap="round">
      <line x1="28" y1="26" x2="152" y2="26" stroke-opacity="0.22" stroke-width="1.3" />
      <line x1="28" y1="94" x2="152" y2="94" stroke-opacity="0.22" stroke-width="1.3" />
      <circle cx="122" cy="60" r="28" fill="currentColor" fill-opacity="0.14" stroke-opacity="0.84" stroke-width="2" />
      <path d="M102 41c13 9 13 29 0 38" stroke-opacity="0.82" stroke-width="2" />
      <path d="M142 41c-13 9-13 29 0 38" stroke-opacity="0.82" stroke-width="2" />
      <circle cx="122" cy="60" r="36" stroke-opacity="0.18" stroke-width="1.2" stroke-dasharray="3 5" />
    </g>

    <!-- 综合运动馆：穹顶架构与跑道弯弧 -->
    <g v-else stroke="currentColor" stroke-linecap="round" stroke-linejoin="round">
      <path d="M88 86V58a34 34 0 0 1 68 0v28" fill="currentColor" fill-opacity="0.12" stroke-opacity="0.78" stroke-width="2" />
      <path d="M100 86V62a22 22 0 0 1 44 0v24" stroke-opacity="0.45" stroke-width="1.5" />
      <line x1="78" y1="86" x2="164" y2="86" stroke-opacity="0.85" stroke-width="2" />
      <line x1="122" y1="24" x2="122" y2="86" stroke-opacity="0.3" stroke-width="1.3" stroke-dasharray="3 3" />
    </g>
  </svg>
</template>

<style scoped>
.sport-emblem {
  display: block;
  width: 100%;
  height: 100%;
  color: var(--fv-on-dark);
  pointer-events: none;
  user-select: none;
}
</style>
