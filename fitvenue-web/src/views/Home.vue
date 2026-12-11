<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  Building2,
  Clock,
  Flame,
  LocateFixed,
  MapPin,
  Search,
  Star,
  Ticket,
  Users,
  Zap
} from 'lucide-vue-next'
import SportEmblem from '../components/SportEmblem.vue'
import { venueHot, venueNearby, venuePage } from '../api/venue'
import VenueCard from '../components/VenueCard.vue'
import SkeletonGrid from '../components/SkeletonGrid.vue'
import EmptyState from '../components/EmptyState.vue'

const CITY_OPTIONS = ['北京', '上海', '广州', '深圳', '杭州', '成都', '武汉', '南京']

const TABS = [
  { key: 'all', label: '全部场馆', icon: Building2 },
  { key: 'hot', label: '热门榜单', icon: Flame },
  { key: 'nearby', label: '附近场馆', icon: MapPin }
]

const activeTab = ref('all')
const keyword = ref('')
const city = ref('')

/* ---------- 全部：分页 ---------- */
const allList = ref([])
const allTotal = ref(0)
const allLoading = ref(false)
const page = reactive({ current: 1, size: 8 })

async function loadAll() {
  allLoading.value = true
  try {
    const data = await venuePage({
      current: page.current,
      size: page.size,
      city: city.value || undefined,
      keyword: keyword.value || undefined
    })
    allList.value = data?.list || []
    allTotal.value = Number(data?.total) || 0
  } catch {
    allList.value = []
  } finally {
    allLoading.value = false
  }
}

function onSearch() {
  page.current = 1
  if (activeTab.value === 'all') loadAll()
}

function onCityChange() {
  if (activeTab.value === 'all') onSearch()
}

function onPageChange(current) {
  page.current = current
  loadAll()
}

/* ---------- 热门 ---------- */
const hotList = ref([])
const hotLoading = ref(false)
const hotLoaded = ref(false)

async function loadHot() {
  hotLoading.value = true
  try {
    const data = await venueHot()
    hotList.value = Array.isArray(data) ? data : data?.list || []
    hotLoaded.value = true
  } catch {
    hotList.value = []
  } finally {
    hotLoading.value = false
  }
}

/* ---------- 附近 ---------- */
const nearbyList = ref([])
const nearbyLoading = ref(false)
const nearbyLoaded = ref(false)
const showManual = ref(false)
const lngInput = ref('')
const latInput = ref('')

function locate() {
  if (!navigator.geolocation) {
    ElMessage.warning('当前浏览器不支持定位，请手动输入经纬度查询')
    showManual.value = true
    return
  }
  ElMessage.info('正在定位，请稍候…')
  navigator.geolocation.getCurrentPosition(
    (pos) => {
      showManual.value = false
      loadNearby(pos.coords.longitude, pos.coords.latitude)
    },
    () => {
      ElMessage.warning('定位失败，请手动输入经纬度查询')
      showManual.value = true
    },
    { timeout: 8000 }
  )
}

async function loadNearby(lng, lat) {
  nearbyLoading.value = true
  try {
    const data = await venueNearby({ lng, lat, radiusKm: 5 })
    nearbyList.value = Array.isArray(data) ? data : data?.list || []
    nearbyLoaded.value = true
    if (!nearbyList.value.length) ElMessage.info('附近 5km 内暂无上架场馆')
  } catch {
    nearbyList.value = []
  } finally {
    nearbyLoading.value = false
  }
}

function searchManual() {
  const lng = Number(lngInput.value)
  const lat = Number(latInput.value)
  if (!Number.isFinite(lng) || !Number.isFinite(lat)) {
    ElMessage.warning('请输入正确的经纬度数字，如 116.397 / 39.908')
    return
  }
  loadNearby(lng, lat)
}

function onTabChange(tab) {
  if (tab === 'all' && !allList.value.length) loadAll()
  if (tab === 'hot' && !hotLoaded.value) loadHot()
}

onMounted(loadAll)
</script>

<template>
  <div class="home">
    <!-- ================= Hero：高张力竞技主视觉 ================= -->
    <section class="hero court-lines fv-noise">
      <div class="hero-glow g1" aria-hidden="true"></div>
      <div class="hero-glow g2" aria-hidden="true"></div>

      <div class="hero-inner">
        <div class="hero-copy">
          <div class="hero-eyebrow">
            <span class="eyebrow-dot" aria-hidden="true"></span>
            <span>高峰期秒级锁场 · 实时库存同步</span>
          </div>

          <h1 class="headline">
            把好场地，<span class="grad">抢在别人</span>前面
          </h1>
          <p class="hero-sub">
            羽毛球 · 篮球 · 网球 — Lua 原子防超卖、拼场 AA 自动成团、超时自动释放席位
          </p>

          <div class="search-card">
            <el-select v-model="city" placeholder="全部城市" clearable class="city" @change="onCityChange">
              <el-option label="全部城市" value="" />
              <el-option v-for="c in CITY_OPTIONS" :key="c" :label="c" :value="c" />
            </el-select>
            <div class="divider"></div>
            <el-input
              v-model="keyword"
              placeholder="搜索场馆名称 / 运动项目 / 商圈"
              clearable
              class="kw"
              @keyup.enter="onSearch"
              @clear="onSearch"
            />
            <button type="button" class="search-btn" @click="onSearch">
              <Search :size="15" :stroke-width="2" aria-hidden="true" />
              搜索场馆
            </button>
          </div>

          <div class="hero-feats">
            <span class="feat">
              <Zap :size="13" :stroke-width="2" class="fi" aria-hidden="true" />
              Lua 原子抢场
            </span>
            <span class="feat">
              <Users :size="13" :stroke-width="2" class="fi" aria-hidden="true" />
              拼场自动成团
            </span>
            <span class="feat">
              <Clock :size="13" :stroke-width="2" class="fi" aria-hidden="true" />
              超时自动释放
            </span>
            <span class="feat">
              <Ticket :size="13" :stroke-width="2" class="fi" aria-hidden="true" />
              优惠券秒杀
            </span>
            <span v-if="allTotal > 0" class="feat real fv-mono">
              <Building2 :size="13" :stroke-width="2" class="fi" aria-hidden="true" />
              {{ allTotal }} 家在营场馆
            </span>
          </div>
        </div>

        <!-- 右侧赛事级景深场馆组卡 -->
        <div class="hero-visual" aria-hidden="true">
          <div class="hv-back-card court-art basketball court-lines">
            <SportEmblem sport="basketball" />
          </div>
          <div class="hv-card court-art badminton court-lines">
            <SportEmblem class="hv-emblem" sport="badminton" />
            <div class="hv-info">
              <span class="hv-tag fv-mono">
                <Star :size="11" :stroke-width="2" fill="currentColor" />
                4.9 · 赛事级照明
              </span>
              <div class="hv-name">羽毛球中心 · A 馆</div>
              <div class="hv-price">
                <b class="fv-mono">¥35</b>
                <span>/小时起</span>
              </div>
            </div>
          </div>
          <span class="hv-chip c1">
            <Zap :size="13" :stroke-width="2.2" class="chip-ic" />
            秒级锁场
          </span>
          <span class="hv-chip c2 fv-mono">
            <Users :size="13" :stroke-width="2" class="chip-ic" />
            拼场 3 缺 1
          </span>
        </div>
      </div>
    </section>

    <!-- ================= 分段 Tab ================= -->
    <div class="seg-tabs" role="tablist" aria-label="场馆视图切换">
      <button
        v-for="t in TABS"
        :key="t.key"
        type="button"
        role="tab"
        :aria-selected="activeTab === t.key"
        class="seg-tab"
        :class="{ on: activeTab === t.key }"
        @click="((activeTab = t.key), onTabChange(t.key))"
      >
        <component :is="t.icon" :size="15" :stroke-width="1.9" aria-hidden="true" />
        {{ t.label }}
      </button>
    </div>

    <!-- ================= 全部 ================= -->
    <div v-show="activeTab === 'all'">
      <SkeletonGrid v-if="allLoading" :count="8" />
      <template v-else>
        <div v-if="allList.length" class="card-grid">
          <div v-for="(v, i) in allList" :key="v.id" v-reveal="(i % 4) * 60">
            <VenueCard :venue="v" />
          </div>
        </div>
        <EmptyState v-else icon="venue" title="暂无场馆数据" description="换个关键词或城市再试试" />
      </template>
      <div v-if="allTotal > page.size" class="pager">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :total="allTotal"
          :page-size="page.size"
          :current-page="page.current"
          @current-change="onPageChange"
        />
      </div>
    </div>

    <!-- ================= 热门 ================= -->
    <div v-show="activeTab === 'hot'">
      <SkeletonGrid v-if="hotLoading" :count="4" />
      <template v-else>
        <div v-if="hotList.length" class="card-grid">
          <div v-for="(v, i) in hotList" :key="v.id" v-reveal="(i % 4) * 60">
            <VenueCard :venue="v" :rank="i + 1" />
          </div>
        </div>
        <EmptyState v-else icon="trophy" title="热门榜虚位以待" description="去预约一次支持你的主场吧" />
      </template>
    </div>

    <!-- ================= 附近 ================= -->
    <div v-show="activeTab === 'nearby'">
      <div class="nearby-bar fv-card">
        <button type="button" class="locate-btn" @click="locate">
          <LocateFixed :size="15" :stroke-width="2" aria-hidden="true" />
          定位附近
        </button>
        <template v-if="showManual">
          <el-input v-model="lngInput" placeholder="经度 lng，如 116.397" style="width: 170px" />
          <el-input v-model="latInput" placeholder="纬度 lat，如 39.908" style="width: 170px" />
          <el-button type="primary" plain @click="searchManual">查询</el-button>
        </template>
        <span class="nearby-tip">基于 Redis GEO，检索 5km 内上架场馆并按距离升序排列</span>
      </div>

      <SkeletonGrid v-if="nearbyLoading" :count="4" />
      <template v-else>
        <div v-if="nearbyList.length" class="card-grid">
          <div v-for="(v, i) in nearbyList" :key="v.id" v-reveal="(i % 4) * 60">
            <VenueCard :venue="v" />
          </div>
        </div>
        <EmptyState
          v-else
          icon="map"
          title="尚未查询附近场馆"
          description="点击「定位附近」授权浏览器定位，或手动输入经纬度检索"
        />
      </template>
    </div>
  </div>
</template>

<style scoped>
.hero {
  position: relative;
  border-radius: var(--fv-radius-xl);
  overflow: hidden;
  background: linear-gradient(148deg, var(--fv-ink-2) 0%, var(--fv-ink) 54%, var(--fv-ink-3) 100%);
  color: var(--fv-on-dark);
  margin-bottom: 20px;
}

.hero-glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(8px);
  pointer-events: none;
}

.g1 {
  width: 500px;
  height: 500px;
  right: -140px;
  top: -190px;
  background: radial-gradient(circle, rgba(244, 88, 28, 0.44), transparent 66%);
  animation: drift 9s ease-in-out infinite;
}

.g2 {
  width: 320px;
  height: 320px;
  left: -110px;
  bottom: -150px;
  background: radial-gradient(circle, rgba(18, 183, 106, 0.28), transparent 66%);
  animation: drift 11s ease-in-out infinite reverse;
}

@keyframes drift {
  0%, 100% { transform: translate(0, 0); }
  50% { transform: translate(-22px, 16px); }
}

.hero-inner {
  position: relative;
  padding: 46px 44px 40px;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 36px;
}

.hero-copy {
  flex: 1;
  min-width: 0;
}

.hero-eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 4px 12px;
  margin-bottom: 14px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 650;
  color: var(--fv-on-dark-muted);
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.14);
}

.eyebrow-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--fv-green-bright);
  box-shadow: 0 0 10px var(--fv-green);
}

/* 右侧立体景深赛事卡 */
.hero-visual {
  position: relative;
  flex-shrink: 0;
  width: 316px;
  padding: 12px 6px;
  animation: hv-float 5.5s ease-in-out infinite;
}

.hv-back-card {
  position: absolute;
  inset: 22px 14px 4px 0;
  border-radius: var(--fv-radius-lg);
  transform: rotate(-5deg) translate(-10px, 8px);
  opacity: 0.45;
  filter: saturate(0.85);
}

.hv-card {
  position: relative;
  height: 194px;
  border-radius: var(--fv-radius-lg);
  box-shadow: var(--fv-shadow-xl), 0 18px 40px rgba(0, 0, 0, 0.34);
  transform: rotate(2.5deg);
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
}

.hv-card::after {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: var(--fv-radius-lg);
  padding: 1px;
  background: linear-gradient(140deg, rgba(255, 255, 255, 0.55), rgba(255, 255, 255, 0.06) 50%, rgba(255, 255, 255, 0.22));
  -webkit-mask: linear-gradient(var(--fv-on-dark) 0 0) content-box, linear-gradient(var(--fv-on-dark) 0 0);
  -webkit-mask-composite: xor;
  mask: linear-gradient(var(--fv-on-dark) 0 0) content-box, linear-gradient(var(--fv-on-dark) 0 0);
  mask-composite: exclude;
  pointer-events: none;
}

.hv-emblem {
  position: absolute;
  inset: 0;
}

.hv-info {
  position: absolute;
  left: 18px;
  right: 18px;
  bottom: 16px;
  color: var(--fv-on-dark);
  z-index: 1;
}

.hv-tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  color: var(--fv-gold-soft);
  background: var(--fv-glass-dark);
  border: 1px solid rgba(255, 255, 255, 0.22);
  backdrop-filter: blur(6px);
}

.hv-name {
  margin-top: 8px;
  font-size: 18px;
  font-weight: 800;
  letter-spacing: -0.01em;
}

.hv-price {
  margin-top: 2px;
  color: var(--fv-on-dark-muted);
  font-size: 12px;
  display: flex;
  align-items: baseline;
  gap: 3px;
}

.hv-price b {
  font-size: 24px;
  font-weight: 800;
  color: var(--fv-on-dark);
  letter-spacing: -0.03em;
}

.hv-chip {
  position: absolute;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 14px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
  color: var(--fv-on-dark);
  background: color-mix(in srgb, var(--fv-ink-2) 86%, transparent);
  border: 1px solid rgba(255, 255, 255, 0.22);
  backdrop-filter: blur(10px);
  box-shadow: var(--fv-shadow-md);
}

.chip-ic {
  color: var(--fv-primary-soft);
}

.hv-chip.c1 {
  top: -4px;
  right: -8px;
}

.hv-chip.c2 {
  bottom: -4px;
  left: -14px;
  animation: hv-float 4.2s ease-in-out 0.6s infinite;
}

@keyframes hv-float {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-7px); }
}

@media (max-width: 960px) {
  .hero-visual {
    display: none;
  }
}

.headline {
  margin: 0;
  font-size: var(--fv-fs-display);
  font-weight: 850;
  letter-spacing: -0.025em;
  line-height: 1.18;
}

.headline .grad {
  background: var(--fv-primary-grad-light);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.hero-sub {
  margin: 12px 0 22px;
  color: var(--fv-on-dark-muted);
  font-size: 14px;
}

.search-card {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  max-width: 660px;
  padding: 9px 9px 9px 16px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid transparent;
  backdrop-filter: blur(14px);
  transition: box-shadow var(--fv-trans-fast), background var(--fv-trans-fast);
}

.search-card::after {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: 16px;
  padding: 1px;
  background: linear-gradient(120deg, rgba(255, 255, 255, 0.55), rgba(255, 255, 255, 0.06) 55%, rgba(255, 138, 61, 0.55));
  -webkit-mask: linear-gradient(var(--fv-on-dark) 0 0) content-box, linear-gradient(var(--fv-on-dark) 0 0);
  -webkit-mask-composite: xor;
  mask: linear-gradient(var(--fv-on-dark) 0 0) content-box, linear-gradient(var(--fv-on-dark) 0 0);
  mask-composite: exclude;
  opacity: 0.6;
  transition: opacity var(--fv-trans-fast);
  pointer-events: none;
}

.search-card:focus-within {
  background: rgba(255, 255, 255, 0.14);
  box-shadow: 0 0 0 4px rgba(255, 138, 61, 0.22);
}

.search-card:focus-within::after {
  opacity: 1;
}

.search-card .city {
  width: 124px;
}

.search-card .divider {
  width: 1px;
  height: 22px;
  background: rgba(255, 255, 255, 0.24);
}

.search-card .kw {
  flex: 1;
}

.search-card :deep(.el-input__wrapper) {
  background: transparent;
  box-shadow: none;
}

.search-card :deep(.el-input__inner) {
  color: var(--fv-on-dark);
}

.search-card :deep(.el-input__inner::placeholder) {
  color: var(--fv-on-dark-soft);
}

.search-card :deep(.el-select__wrapper) {
  background: transparent;
  box-shadow: none !important;
}

.search-card :deep(.el-select__placeholder),
.search-card :deep(.el-select__selected-item) {
  color: var(--fv-on-dark-muted);
}

.search-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 40px;
  padding: 0 20px;
  border: none;
  border-radius: 11px;
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  font-family: inherit;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: var(--fv-shadow-primary);
  transition: transform var(--fv-trans-fast), filter var(--fv-trans-fast);
}

.search-btn:hover {
  transform: translateY(-1px);
  filter: brightness(1.06);
}

.hero-feats {
  margin-top: 20px;
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.feat {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 13px;
  border-radius: 999px;
  font-size: 12.5px;
  color: var(--fv-on-dark-muted);
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.15);
}

.feat .fi {
  color: var(--fv-primary-soft);
}

.feat.real {
  color: var(--fv-primary-soft);
  border-color: color-mix(in srgb, var(--fv-primary-soft) 40%, transparent);
  background: color-mix(in srgb, var(--fv-primary-soft) 14%, transparent);
}

.card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(242px, 1fr));
  gap: 16px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 22px;
}

.nearby-bar {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-bottom: 14px;
  padding: 12px 16px;
  flex-wrap: wrap;
}

.locate-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 16px;
  border: none;
  border-radius: 999px;
  background: var(--fv-primary-grad);
  color: var(--fv-on-brand);
  font-family: inherit;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: var(--fv-shadow-primary-sm);
  transition: transform var(--fv-trans-fast);
}

.locate-btn:hover {
  transform: translateY(-1px);
}

.nearby-tip {
  font-size: 12px;
  color: var(--fv-text-3);
}

@media (max-width: 720px) {
  .hero-inner {
    padding: 26px 18px 24px;
  }

  .search-card {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
    padding: 12px;
  }

  .search-card .city,
  .search-card .kw,
  .search-btn {
    width: 100%;
    flex: none;
  }

  .search-card .divider {
    display: none;
  }

  .search-btn {
    justify-content: center;
  }

  .locate-btn {
    flex: 1;
    justify-content: center;
  }
}
</style>
