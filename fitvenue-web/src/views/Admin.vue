<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  Building2,
  ClipboardList,
  LayoutGrid,
  Plus,
  PlusCircle,
  QrCode,
  ReceiptText,
  Settings2
} from 'lucide-vue-next'
import {
  adminAddCourt,
  adminAddVenue,
  adminUpdateVenue,
  adminUploadVenueImage,
  adminVenueStatus,
  venueCourts,
  venuePage
} from '../api/venue'
import { adminOrderPage, adminVerifyOrder } from '../api/order'
import EmptyState from '../components/EmptyState.vue'
import { timeRangeText } from '../utils/view'
import {
  centsToYuan,
  dateTimeShort,
  orderStatusText,
  orderTypeText,
  SPORT_TYPE_OPTIONS,
  sportName,
  tagsToArray,
  timeShort,
  yuanToCents
} from '../utils/format'

const activeTab = ref('venue')
const headerCellStyle = { background: 'var(--fv-surface-2)', color: 'var(--fv-text-2)', fontWeight: 600 }

/* ================= 场馆管理 ================= */
const vQuery = reactive({ current: 1, size: 10, keyword: '', city: '' })
const vList = ref([])
const vTotal = ref(0)
const vLoading = ref(false)

async function loadVenues() {
  vLoading.value = true
  try {
    const data = await venuePage({
      current: vQuery.current,
      size: vQuery.size,
      keyword: vQuery.keyword || undefined,
      city: vQuery.city || undefined
    })
    vList.value = data?.list || []
    vTotal.value = Number(data?.total) || 0
  } catch {
    vList.value = []
  } finally {
    vLoading.value = false
  }
}

function searchVenues() {
  vQuery.current = 1
  loadVenues()
}

function onVPageChange(current) {
  vQuery.current = current
  loadVenues()
}

async function toggleStatus(row, val) {
  row._switching = true
  try {
    await adminVenueStatus(row.id, val ? 1 : 0)
    ElMessage.success(val ? '已上架' : '已下架')
  } catch {
    /* 错误已统一提示 */
  } finally {
    row._switching = false
    loadVenues()
  }
}

/* ---- 新增/编辑弹窗 ---- */
const vDialog = ref(false)
const vSaving = ref(false)
const vFormRef = ref(null)
const vForm = reactive({
  id: null,
  name: '',
  city: '',
  district: '',
  address: '',
  lng: null,
  lat: null,
  tags: '',
  openTime: '08:00:00',
  closeTime: '22:00:00',
  basePriceYuan: null,
  intro: '',
  cover: ''
})
const vRules = {
  name: [{ required: true, message: '请输入场馆名称', trigger: 'blur' }],
  city: [{ required: true, message: '请输入城市', trigger: 'blur' }],
  address: [{ required: true, message: '请输入详细地址', trigger: 'blur' }],
  lng: [{ required: true, message: '请输入经度', trigger: 'blur' }],
  lat: [{ required: true, message: '请输入纬度', trigger: 'blur' }],
  basePriceYuan: [{ required: true, message: '请输入基础价', trigger: 'blur' }]
}

function openCreate() {
  Object.assign(vForm, {
    id: null,
    name: '',
    city: '',
    district: '',
    address: '',
    lng: null,
    lat: null,
    tags: '',
    openTime: '08:00:00',
    closeTime: '22:00:00',
    basePriceYuan: null,
    intro: '',
    cover: ''
  })
  vDialog.value = true
}

function openEdit(row) {
  Object.assign(vForm, {
    id: row.id,
    name: row.name || '',
    city: row.city || '',
    district: row.district || '',
    address: row.address || '',
    lng: row.lng != null ? Number(row.lng) : null,
    lat: row.lat != null ? Number(row.lat) : null,
    tags: tagsToArray(row.tags).join(','),
    openTime: row.openTime || '',
    closeTime: row.closeTime || '',
    basePriceYuan: row.basePriceCents != null ? Number(row.basePriceCents) / 100 : null,
    intro: row.intro || '',
    cover: row.cover || ''
  })
  vDialog.value = true
}

async function saveVenue() {
  try {
    await vFormRef.value.validate()
  } catch {
    return
  }
  vSaving.value = true
  try {
    const payload = {
      name: vForm.name.trim(),
      city: vForm.city.trim(),
      district: vForm.district.trim(),
      address: vForm.address.trim(),
      lng: Number(vForm.lng),
      lat: Number(vForm.lat),
      tags: vForm.tags.trim() ? vForm.tags.split(/[,，]/).map((s) => s.trim()).filter(Boolean) : [],
      openTime: vForm.openTime,
      closeTime: vForm.closeTime,
      basePriceCents: yuanToCents(vForm.basePriceYuan),
      intro: vForm.intro.trim(),
      cover: vForm.cover.trim()
    }
    if (vForm.id) {
      await adminUpdateVenue(vForm.id, payload)
      ElMessage.success('场馆已更新')
    } else {
      await adminAddVenue(payload)
      ElMessage.success('场馆已创建')
    }
    vDialog.value = false
    loadVenues()
  } catch {
    /* 错误已统一提示 */
  } finally {
    vSaving.value = false
  }
}

const uploading = ref(false)

async function uploadImage({ file }) {
  if (!vForm.id) {
    ElMessage.warning('请先保存场馆信息，再上传图片')
    return
  }
  uploading.value = true
  try {
    const fd = new FormData()
    fd.append('file', file)
    const data = await adminUploadVenueImage(vForm.id, fd)
    const url = typeof data === 'string' ? data : data?.url || ''
    if (url) {
      vForm.cover = url
      ElMessage.success('图片上传成功')
    }
  } catch {
    /* 错误已统一提示 */
  } finally {
    uploading.value = false
  }
}

function beforeUpload(file) {
  const ok = file.type.startsWith('image/')
  if (!ok) ElMessage.error('只能上传图片文件')
  return ok
}

/* ================= 场地管理 ================= */
const venueOptions = ref([])
const courtVenueId = ref(null)
const courts = ref([])
const courtsLoading = ref(false)
const courtForm = reactive({ name: '', sportType: 'BADMINTON' })
const courtSaving = ref(false)

async function loadVenueOptions() {
  try {
    const data = await venuePage({ current: 1, size: 100 })
    venueOptions.value = data?.list || []
  } catch {
    venueOptions.value = []
  }
}

async function loadCourts() {
  if (!courtVenueId.value) {
    courts.value = []
    return
  }
  courtsLoading.value = true
  try {
    courts.value = (await venueCourts(courtVenueId.value)) || []
  } catch {
    courts.value = []
  } finally {
    courtsLoading.value = false
  }
}

async function saveCourt() {
  if (!courtVenueId.value) {
    ElMessage.warning('请先选择场馆')
    return
  }
  if (!courtForm.name.trim()) {
    ElMessage.warning('请输入场地名称')
    return
  }
  courtSaving.value = true
  try {
    await adminAddCourt({
      venueId: courtVenueId.value,
      name: courtForm.name.trim(),
      sportType: courtForm.sportType
    })
    ElMessage.success('场地已添加')
    courtForm.name = ''
    loadCourts()
  } catch {
    /* 错误已统一提示 */
  } finally {
    courtSaving.value = false
  }
}

/* ================= 订单管理 ================= */
const oList = ref([])
const oTotal = ref(0)
const oLoading = ref(false)
const oLoaded = ref(false)
const oPage = reactive({ current: 1, size: 10 })
const verifyCode = ref('')
const verifying = ref(false)

async function loadOrders() {
  oLoading.value = true
  try {
    const data = await adminOrderPage({ current: oPage.current, size: oPage.size })
    oList.value = data?.list || []
    oTotal.value = Number(data?.total) || 0
    oLoaded.value = true
  } catch {
    oList.value = []
  } finally {
    oLoading.value = false
  }
}

function onOPageChange(current) {
  oPage.current = current
  loadOrders()
}

async function doVerify() {
  if (!verifyCode.value.trim()) {
    ElMessage.warning('请输入用户出示的核销码')
    return
  }
  verifying.value = true
  try {
    await adminVerifyOrder(verifyCode.value.trim())
    ElMessage.success('核销成功，订单已完成')
    verifyCode.value = ''
    loadOrders()
  } catch {
    /* 错误已统一提示 */
  } finally {
    verifying.value = false
  }
}

function onTabChange(tab) {
  if (tab === 'court' && !venueOptions.value.length) loadVenueOptions()
  if (tab === 'order' && !oLoaded.value) loadOrders()
}

onMounted(loadVenues)
</script>

<template>
  <div class="admin">
    <header class="page-head">
      <span class="head-icon" aria-hidden="true">
        <Settings2 :size="22" :stroke-width="1.9" />
      </span>
      <div class="head-titles">
        <h2>运营管理后台</h2>
        <p class="head-sub">场馆上下架配置 · 场地资源编排 · 到场订单核销</p>
      </div>
    </header>

    <div class="seg-tabs" role="tablist">
      <button
        v-for="t in [
          { key: 'venue', label: '场馆管理', icon: Building2 },
          { key: 'court', label: '场地管理', icon: LayoutGrid },
          { key: 'order', label: '订单与核销', icon: ReceiptText }
        ]"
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

    <div class="panel fv-card">
      <!-- ============ 场馆管理 ============ -->
      <div v-show="activeTab === 'venue'">
        <div class="toolbar">
          <el-input
            v-model="vQuery.keyword"
            placeholder="场馆名称 / 关键词"
            clearable
            style="width: 210px"
            @keyup.enter="searchVenues"
            @clear="searchVenues"
          />
          <el-input
            v-model="vQuery.city"
            placeholder="城市"
            clearable
            style="width: 140px"
            @keyup.enter="searchVenues"
            @clear="searchVenues"
          />
          <el-button type="primary" @click="searchVenues">查询</el-button>
          <el-button type="primary" plain @click="openCreate">
            <Plus :size="14" :stroke-width="2" style="margin-right: 4px" aria-hidden="true" />
            新增场馆
          </el-button>
        </div>

        <div v-if="vLoading" class="table-skel">
          <div v-for="i in 6" :key="i" class="ts-row fv-skeleton" :style="{ width: 96 - i * 6 + '%' }"></div>
        </div>
        <el-table
          v-else
          class="admin-table"
          style="width: 100%"
          :data="vList"
          :header-cell-style="headerCellStyle"
        >
          <el-table-column prop="name" label="名称" min-width="140" show-overflow-tooltip />
          <el-table-column label="城市 / 区域" min-width="120">
            <template #default="{ row }">{{ row.city }}{{ row.district ? ' · ' + row.district : '' }}</template>
          </el-table-column>
          <el-table-column prop="address" label="地址" min-width="160" show-overflow-tooltip />
          <el-table-column label="基础价" width="100" align="right">
            <template #default="{ row }">
              <span class="fv-mono">¥{{ centsToYuan(row.basePriceCents) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="评分" width="76" align="center">
            <template #default="{ row }">
              <span class="fv-mono">{{ Number(row.avgScore) > 0 ? Number(row.avgScore).toFixed(1) : '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="营业时间" width="118" align="center">
            <template #default="{ row }">
              <span class="fv-mono">{{ timeShort(row.openTime) }}-{{ timeShort(row.closeTime) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="上架" width="80" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="Number(row.status) === 1"
                :disabled="row._switching"
                @change="(val) => toggleStatus(row, val)"
              />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="90" fixed="right">
            <template #default="{ row }">
              <el-button size="small" class="op-btn" @click="openEdit(row)">编辑</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <EmptyState icon="venue" title="暂无场馆" description="点击「新增场馆」录入第一家场馆" />
          </template>
        </el-table>
        <div class="pager">
          <el-pagination
            background
            layout="prev, pager, next, total"
            :total="vTotal"
            :page-size="vQuery.size"
            :current-page="vQuery.current"
            @current-change="onVPageChange"
          />
        </div>
      </div>

      <!-- ============ 场地管理 ============ -->
      <div v-show="activeTab === 'court'">
        <div class="court-panel">
          <div class="court-form">
            <div class="court-form-title">
              <PlusCircle :size="15" :stroke-width="1.9" aria-hidden="true" />
              新增场地
            </div>
            <el-form label-width="72px">
              <el-form-item label="所属场馆">
                <el-select
                  v-model="courtVenueId"
                  placeholder="选择场馆"
                  filterable
                  style="width: 100%"
                  @change="loadCourts"
                >
                  <el-option v-for="v in venueOptions" :key="v.id" :label="v.name" :value="v.id" />
                </el-select>
              </el-form-item>
              <el-form-item label="场地名称">
                <el-input v-model="courtForm.name" maxlength="32" placeholder="如：1号场" />
              </el-form-item>
              <el-form-item label="运动类型">
                <el-select v-model="courtForm.sportType" style="width: 100%">
                  <el-option v-for="o in SPORT_TYPE_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
                </el-select>
              </el-form-item>
              <el-form-item>
                <el-button type="primary" :loading="courtSaving" @click="saveCourt">添加场地</el-button>
              </el-form-item>
            </el-form>
          </div>
          <div class="court-list">
            <div class="court-form-title">
              <ClipboardList :size="15" :stroke-width="1.9" aria-hidden="true" />
              场地下属球场列表
            </div>
            <div v-if="courtsLoading" class="table-skel">
              <div v-for="i in 4" :key="i" class="ts-row fv-skeleton" :style="{ width: 90 - i * 8 + '%' }"></div>
            </div>
            <el-table
              v-else
              class="admin-table"
              style="width: 100%"
              :data="courts"
              size="small"
              :header-cell-style="headerCellStyle"
            >
              <el-table-column prop="name" label="场地名称" min-width="100" />
              <el-table-column label="运动类型" width="110" align="center">
                <template #default="{ row }">
                  <span class="plain-tag">{{ sportName(row.sportType) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="90" align="center">
                <template #default="{ row }">
                  <span class="plain-tag" :class="Number(row.status) === 1 ? 'ok' : 'off'">
                    {{ Number(row.status) === 1 ? '启用' : '停用' }}
                  </span>
                </template>
              </el-table-column>
              <template #empty>
                <EmptyState icon="venue" title="选择场馆后查看其下属场地" />
              </template>
            </el-table>
          </div>
        </div>
      </div>

      <!-- ============ 订单与核销 ============ -->
      <div v-show="activeTab === 'order'">
        <div class="verify-bar">
          <div class="verify-info">
            <div class="verify-title">
              <QrCode :size="16" :stroke-width="2" aria-hidden="true" />
              到场核销台
            </div>
            <div class="verify-sub">输入用户出示的 6 位核销码，验证通过后订单自动完成并增加球友信用分</div>
          </div>
          <div class="verify-row">
            <el-input
              v-model="verifyCode"
              class="verify-input"
              placeholder="6 位核销码"
              maxlength="6"
              @keyup.enter="doVerify"
            />
            <el-button type="success" class="verify-btn" :loading="verifying" @click="doVerify">确认核销</el-button>
          </div>
        </div>

        <div v-if="oLoading" class="table-skel">
          <div v-for="i in 6" :key="i" class="ts-row fv-skeleton" :style="{ width: 94 - i * 5 + '%' }"></div>
        </div>
        <el-table
          v-else
          class="admin-table"
          style="width: 100%"
          :data="oList"
          :header-cell-style="headerCellStyle"
        >
          <el-table-column prop="orderNo" label="订单号" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="fv-mono">{{ row.orderNo }}</span>
            </template>
          </el-table-column>
          <el-table-column label="用户 ID" width="130">
            <template #default="{ row }">
              <span class="fv-mono">{{ row.userId ?? '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="venueName" label="场馆" min-width="130" show-overflow-tooltip />
          <el-table-column label="日期时段" min-width="170">
            <template #default="{ row }">
              <span class="fv-mono">{{ timeRangeText(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="82" align="center">
            <template #default="{ row }">
              <span class="plain-tag" :class="Number(row.type) === 2 ? 'hot' : ''">{{ orderTypeText(row.type) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="实付金额" width="100" align="right">
            <template #default="{ row }">
              <span class="fv-mono">¥{{ centsToYuan(row.payAmountCents ?? row.totalAmountCents) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <span class="plain-tag" :class="Number(row.status) === 3 ? 'ok' : ''">{{ orderStatusText(row.status) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="160">
            <template #default="{ row }">
              <span class="fv-mono">{{ dateTimeShort(row.createdAt) || '-' }}</span>
            </template>
          </el-table-column>
          <template #empty>
            <EmptyState icon="receipt" title="暂无订单记录" />
          </template>
        </el-table>
        <div class="pager">
          <el-pagination
            background
            layout="prev, pager, next, total"
            :total="oTotal"
            :page-size="oPage.size"
            :current-page="oPage.current"
            @current-change="onOPageChange"
          />
        </div>
      </div>
    </div>

    <!-- 场馆新增/编辑弹窗 -->
    <el-dialog v-model="vDialog" :title="vForm.id ? '编辑场馆' : '新增场馆'" width="min(640px, 92vw)" top="6vh">
      <el-form ref="vFormRef" :model="vForm" :rules="vRules" label-width="90px">
        <el-row :gutter="12">
          <el-col :xs="24" :sm="12">
            <el-form-item label="名称" prop="name">
              <el-input v-model="vForm.name" maxlength="64" placeholder="场馆名称" />
            </el-form-item>
          </el-col>
          <el-col :xs="12" :sm="6">
            <el-form-item label="城市" prop="city" label-width="56px">
              <el-input v-model="vForm.city" maxlength="32" placeholder="城市" />
            </el-form-item>
          </el-col>
          <el-col :xs="12" :sm="6">
            <el-form-item label="区域" label-width="56px">
              <el-input v-model="vForm.district" maxlength="32" placeholder="如：海淀区" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="详细地址" prop="address">
          <el-input v-model="vForm.address" maxlength="200" placeholder="街道门牌详细地址" />
        </el-form-item>
        <el-row :gutter="12">
          <el-col :xs="24" :sm="12">
            <el-form-item label="经度" prop="lng">
              <el-input-number
                v-model="vForm.lng"
                :precision="6"
                :step="0.000001"
                :controls="false"
                style="width: 100%"
                placeholder="如 116.397128"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="纬度" prop="lat">
              <el-input-number
                v-model="vForm.lat"
                :precision="6"
                :step="0.000001"
                :controls="false"
                style="width: 100%"
                placeholder="如 39.916527"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="标签">
          <el-input v-model="vForm.tags" maxlength="200" placeholder="逗号分隔，如：羽毛球,灯光,空调" />
        </el-form-item>
        <el-row :gutter="12">
          <el-col :xs="11" :sm="8">
            <el-form-item label="营业时间" label-width="90px">
              <el-time-picker v-model="vForm.openTime" value-format="HH:mm:ss" placeholder="开始" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :xs="2" :sm="2" class="dash">—</el-col>
          <el-col :xs="11" :sm="6">
            <el-form-item label-width="0">
              <el-time-picker v-model="vForm.closeTime" value-format="HH:mm:ss" placeholder="结束" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="基础价" prop="basePriceYuan" label-width="64px">
              <el-input-number
                v-model="vForm.basePriceYuan"
                :min="0"
                :precision="2"
                :controls="false"
                style="width: 100%"
                placeholder="元"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="介绍">
          <el-input
            v-model="vForm.intro"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="场馆简介（选填）"
          />
        </el-form-item>
        <el-form-item label="封面图">
          <div class="cover-row">
            <img v-if="vForm.cover" :src="vForm.cover" class="cover-preview" alt="场馆封面预览" />
            <el-upload
              :show-file-list="false"
              accept="image/*"
              :before-upload="beforeUpload"
              :http-request="uploadImage"
            >
              <el-button type="primary" class="upload-btn" :loading="uploading" :disabled="!vForm.id">
                <Plus v-if="!vForm.id" :size="14" :stroke-width="2" style="margin-right: 4px" aria-hidden="true" />
                {{ vForm.id ? (vForm.cover ? '重新上传' : '上传图片') : '先保存后上传' }}
              </el-button>
            </el-upload>
          </div>
          <div class="field-tip">图片将上传至 MinIO 对象存储，仅编辑已有场馆时可上传</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="vDialog = false">取消</el-button>
        <el-button type="primary" :loading="vSaving" @click="saveVenue">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.panel {
  padding: 20px 22px 24px;
}

.toolbar {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}

.field-tip {
  font-size: 12px;
  color: var(--fv-text-3);
  line-height: 1.6;
}

.admin-table {
  --el-table-border-color: var(--fv-border);
  --el-table-bg-color: transparent;
  --el-table-tr-bg-color: transparent;
  --el-table-header-bg-color: var(--fv-surface-2);
  --el-table-row-hover-bg-color: var(--fv-bg-soft);
  --el-table-header-text-color: var(--fv-text-2);
  --el-table-text-color: var(--fv-text);
  border-radius: var(--fv-radius);
  overflow: hidden;
  border: 1px solid var(--fv-border);
}

.admin-table :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.admin-table :deep(.el-table__cell) {
  padding: 10px 0;
}

.table-skel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 6px 2px 10px;
}

.ts-row {
  height: 22px;
  border-radius: var(--fv-radius-sm);
}

.op-btn {
  border-color: var(--fv-border-strong);
  color: var(--fv-text-2);
  background: transparent;
  font-weight: 600;
}

.op-btn:hover {
  color: var(--fv-primary);
  border-color: var(--fv-primary-tint-border);
  background: var(--fv-primary-tint);
}

.plain-tag {
  display: inline-block;
  padding: 1px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 650;
  color: var(--fv-text-2);
  background: var(--fv-bg-soft);
  border: 1px solid var(--fv-border);
}

.plain-tag.ok {
  color: var(--fv-green);
  background: var(--fv-green-tint);
  border-color: var(--fv-green-border);
}

.plain-tag.hot {
  color: var(--fv-primary);
  background: var(--fv-primary-tint);
  border-color: var(--fv-primary-tint-border);
}

.plain-tag.off {
  color: var(--fv-text-3);
}

.court-panel {
  display: grid;
  grid-template-columns: 340px 1fr;
  gap: 20px;
}

@media (max-width: 900px) {
  .court-panel {
    grid-template-columns: 1fr;
  }
}

.court-form {
  padding: 16px;
  border-radius: var(--fv-radius);
  background: var(--fv-surface-2);
  border: 1px solid var(--fv-border);
  align-self: start;
}

.court-form-title {
  display: flex;
  align-items: center;
  gap: 7px;
  font-weight: 750;
  color: var(--fv-text);
  font-size: 13.5px;
  margin-bottom: 14px;
}

.verify-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding: 16px 20px;
  margin-bottom: 16px;
  border-radius: var(--fv-radius);
  background: var(--fv-primary-tint);
  border: 1px dashed var(--fv-primary-tint-border);
}

.verify-title {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 14.5px;
  font-weight: 800;
  color: var(--fv-text);
}

.verify-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--fv-text-3);
}

.verify-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.verify-input {
  width: 240px;
}

.verify-input :deep(.el-input__wrapper) {
  border-radius: var(--fv-radius);
}

.verify-input :deep(.el-input__inner) {
  font-family: var(--fv-font-mono);
  font-size: 19px;
  font-weight: 700;
  letter-spacing: 6px;
  text-align: center;
  text-transform: uppercase;
}

.verify-input :deep(.el-input__inner)::placeholder {
  font-size: 13px;
  letter-spacing: 0;
  font-weight: 400;
}

.verify-btn {
  height: 40px;
  padding: 0 24px;
  font-weight: 700;
  border-radius: var(--fv-radius);
}

.cover-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.cover-preview {
  width: 120px;
  height: 72px;
  object-fit: cover;
  border-radius: var(--fv-radius-sm);
  border: 1px solid var(--fv-border);
}

.upload-btn {
  border-radius: var(--fv-radius);
  font-weight: 700;
}

.dash {
  text-align: center;
  color: var(--fv-text-3);
  line-height: 32px;
}
</style>
