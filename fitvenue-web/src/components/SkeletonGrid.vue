<script setup>
/** 骨架屏网格：列表加载中的占位卡片，卡片数量由 count 控制（默认 8） */
defineProps({
  count: { type: Number, default: 8 }
})
</script>

<template>
  <div class="skeleton-grid">
    <div v-for="i in count" :key="i" class="sk-card fv-card">
      <div class="sk-cover fv-skeleton"></div>
      <div class="sk-body">
        <div class="sk-line w60 fv-skeleton"></div>
        <div class="sk-line w90 fv-skeleton"></div>
        <div class="sk-line w40 fv-skeleton"></div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.skeleton-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(242px, 1fr));
  gap: 16px;
}
.sk-card {
  overflow: hidden;
  padding-bottom: 14px;
}
.sk-cover {
  height: 132px;
  border-radius: 0;
}
.sk-body {
  padding: 14px 16px 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.sk-line {
  height: 13px;
}
.w60 { width: 60%; }
.w90 { width: 90%; }
.w40 { width: 40%; }
</style>