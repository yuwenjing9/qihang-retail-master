<template>
  <div class="price-tag-page">
    <div class="page-head">
      <div>
        <h2>称重打印价签</h2>
        <p>扫码 / 按类别选择 / 关键词或 AI 识别商品 → 读秤取稳定重量 → 核算总价并打印价签</p>
      </div>
      <el-tag :type="desktop ? 'success' : 'info'">
        {{ desktop ? '桌面端硬件已就绪' : '浏览器模式：可预览价签，打印需在桌面端' }}
      </el-tag>
    </div>

    <div class="main-grid">
      <div class="card">
        <div class="card-header">
          <h3>1. 识别商品</h3>
        </div>
        <el-input ref="barcodeInputRef" v-model="barcode" size="large" clearable placeholder="扫描商品条码或含重量 EAN-13 条码，回车解析"
          @keyup.enter="handleManualScan">
          <template #prefix><el-icon>
              <Box />
            </el-icon></template>
          <template #append>
            <el-button :loading="loading" @click="handleManualScan">解析</el-button>
          </template>
        </el-input>

        <div class="ai-row">
          <el-button type="primary" @click="openPicker('category')">
            <el-icon>
              <Grid />
            </el-icon> 按商品类别选择
          </el-button>
          <el-button @click="openPicker('search')">
            <el-icon>
              <Search />
            </el-icon> 名称 / 关键词 / AI 识别
          </el-button>
          <span class="hint">不用 AI 也能按大类 → 中类或关键词选出商品，再称重核价</span>
        </div>

        <div v-if="goods" class="goods-info">
          <div class="goods-name">{{ goods.goodsName }} <span v-if="goods.skuName">{{ goods.skuName }}</span></div>
          <div class="goods-meta">
            <el-tag size="small" :type="goods.isWeighted ? 'success' : 'info'">
              {{ goods.isWeighted ? '计重商品' : '计件商品' }}
            </el-tag>
            <span>单价：<b>¥{{ Number(goods.retailPrice || 0).toFixed(2) }}</b> / {{ goods.isWeighted ? 'kg' : '件'
              }}</span>
            <span v-if="goods.availableQuantity != null">库存：{{ goods.availableQuantity }}</span>
          </div>
        </div>
      </div>

      <div class="card">
        <div class="card-header">
          <h3>2. 称重与价签信息</h3>
        </div>
        <el-form label-width="96px">
          <el-form-item label="重量(kg)">
            <div class="weight-row">
              <el-input-number v-model="weightKg" :min="0.001" :precision="3" :step="0.1" controls-position="right" />
              <el-button :loading="scaleLoading" @click="handleReadScale" :disabled="!desktop">读取电子秤</el-button>
            </div>
          </el-form-item>
          <el-form-item label="总价(元)">
            <span class="total-price">¥{{ totalPrice.toFixed(2) }}</span>
          </el-form-item>
          <el-form-item label="价签条码">
            <el-input v-model="tagBarcode" placeholder="含重量 EAN-13 条码，留空不打印条码" />
          </el-form-item>
          <el-form-item label="生产日期">
            <el-date-picker v-model="produceDate" type="date" value-format="YYYY-MM-DD" placeholder="可选" />
          </el-form-item>
          <el-form-item label="保质期(天)">
            <el-input-number v-model="shelfLifeDays" :min="0" :max="9999" />
          </el-form-item>
          <el-form-item label="打印份数">
            <el-input-number v-model="copies" :min="1" :max="50" />
          </el-form-item>
        </el-form>
        <el-button class="print-btn" type="primary" size="large" :loading="printing" :disabled="!goods || weightKg <= 0"
          @click="handlePrint">
          打印价签
        </el-button>
      </div>
    </div>

    <div class="card" v-if="goods">
      <div class="card-header">
        <h3>价签预览</h3>
      </div>
      <div class="label-preview">
        <div class="label-shop">邻里鲜仓</div>
        <div class="label-name">{{ goods.goodsName }}</div>
        <div class="label-price-row">
          <div class="label-total">¥{{ totalPrice.toFixed(2) }}</div>
          <div class="label-unit">{{ Number(goods.retailPrice || 0).toFixed(2) }} 元/kg<br>{{ weightKg.toFixed(3) }} kg
          </div>
        </div>
        <div v-if="produceDate" class="label-date">生产日期：{{ produceDate }}<span v-if="shelfLifeDays"> 保质期：{{
        shelfLifeDays
      }}天</span></div>
        <div class="label-barcode">{{ tagBarcode || '（无条码）' }}</div>
      </div>
    </div>

    <PosAiRecognizeDialog v-model="aiDialogVisible" :initial-tab="aiDialogTab" :initial-keyword="aiInitialKeyword"
      :initial-weight="weightKg" confirm-text="选用此商品" @confirm="onGoodsSelected" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Grid, Search, Box } from '@element-plus/icons-vue'
import { hardwareAPI, isElectron } from '@/api/hardware'
import {
  buildWeightedBarcode,
  resolveScanGoods,
  type PosScanGoods
} from '@/api/pos/scan'
import { useBarcodeScanner } from '@/utils/barcodeScanner'
import PosAiRecognizeDialog from '@/views/pos/components/PosAiRecognizeDialog.vue'

const desktop = isElectron()
const barcode = ref('')
const barcodeInputRef = ref<InstanceType<typeof import('element-plus')['ElInput']> | null>(null)
const loading = ref(false)
const scaleLoading = ref(false)
const printing = ref(false)
const aiDialogVisible = ref(false)
const aiDialogTab = ref<'search' | 'category'>('category')
const aiInitialKeyword = ref('')

const goods = ref<PosScanGoods | null>(null)
const weightKg = ref(0.5)
const tagBarcode = ref('')
const produceDate = ref('')
const shelfLifeDays = ref(0)
const copies = ref(1)

const totalPrice = computed(() => {
  const price = Number(goods.value?.retailPrice || 0)
  return Math.round(price * weightKg.value * 100) / 100
})

/** 用 skuCode / goodsId 数字作为 5 位商品码，生成含重量 EAN-13 条码 */
async function refreshTagBarcode() {
  if (!goods.value || weightKg.value <= 0) {
    tagBarcode.value = ''
    return
  }
  const digits = String(goods.value.skuCode || goods.value.goodsId || '').replace(/\D/g, '') || String(goods.value.goodsId)
  try {
    tagBarcode.value = await buildWeightedBarcode(digits, weightKg.value)
  } catch {
    tagBarcode.value = ''
  }
}

watch([() => goods.value, weightKg], () => {
  void refreshTagBarcode()
})

async function handleScan(code: string) {
  const clean = String(code || '').trim()
  if (!clean || loading.value) return
  loading.value = true
  barcode.value = clean
  try {
    const res = await resolveScanGoods(clean)
    goods.value = res
    if (res.weightKg && res.weightKg > 0) weightKg.value = res.weightKg
    if (!res.isWeighted) {
      ElMessage.warning('该商品未标记为称重商品，可在商品管理中开启「是否称重商品」')
    }
    await refreshTagBarcode()
    barcode.value = ''
    barcodeInputRef.value?.focus()
  } catch {
    // 条码无法精确匹配时，自动弹出类别/关键词选择，保证仍能称重核价
    aiInitialKeyword.value = clean
    aiDialogTab.value = 'search'
    aiDialogVisible.value = true
  } finally {
    loading.value = false
  }
}

function handleManualScan() {
  if (barcode.value.trim()) handleScan(barcode.value)
}

function toKg(weight: number, unit: string): number {
  if (unit === 'g') return Number((weight / 1000).toFixed(3))
  if (unit === '斤') return Number((weight / 2).toFixed(3))
  return Number(weight.toFixed(3))
}

async function handleReadScale() {
  scaleLoading.value = true
  try {
    const r = await hardwareAPI.readScale()
    if (r.ok && r.weight) {
      weightKg.value = toKg(r.weight.weight, r.weight.unit)
      ElMessage.success(`已读取稳定重量：${weightKg.value} kg`)
    } else {
      ElMessage.warning(r.reason || '读取电子秤失败')
    }
  } finally {
    scaleLoading.value = false
  }
}

async function handlePrint() {
  if (!goods.value) return
  printing.value = true
  try {
    const r = await hardwareAPI.printPriceTag({
      goodsName: goods.value.goodsName,
      skuName: goods.value.skuName,
      unitPrice: Number(goods.value.retailPrice || 0),
      weightKg: weightKg.value,
      totalPrice: totalPrice.value,
      barcode: tagBarcode.value,
      produceDate: produceDate.value || undefined,
      shelfLifeDays: shelfLifeDays.value || undefined,
      copies: copies.value
    })
    r.ok ? ElMessage.success('价签已发送打印') : ElMessage.warning(r.reason || '价签打印失败')
  } finally {
    printing.value = false
  }
}

function openPicker(tab: 'search' | 'category') {
  aiDialogTab.value = tab
  aiInitialKeyword.value = ''
  aiDialogVisible.value = true
}

function onGoodsSelected(item: {
  goodsId: number
  skuId: string
  name: string
  skuName: string
  price: number
  barCode: string
  isWeighted: boolean
  weight?: number
}) {
  goods.value = {
    goodsId: item.goodsId,
    skuId: Number(item.skuId),
    goodsName: item.name,
    skuName: item.skuName,
    barCode: item.barCode,
    retailPrice: item.price,
    isWeighted: item.isWeighted ? 1 : 0
  }
  if (item.weight && item.weight > 0) weightKg.value = item.weight
  ElMessage.success(`已选择「${item.name}」，当前总价 ¥${totalPrice.value.toFixed(2)}`)
}

useBarcodeScanner((code) => {
  if (barcode.value.trim() === code) return
  handleScan(code)
})
</script>

<style lang="scss" scoped>
.price-tag-page {
  width: 100%;
  max-width: none;
  margin: 0;
}

.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;

  h2 {
    margin: 0 0 4px;
    font-size: 20px;
  }

  p {
    margin: 0;
    color: #909399;
    font-size: 13px;
  }
}

.card {
  background: #fff;
  border-radius: 8px;
  padding: 20px 24px;
  margin-bottom: 16px;
}

.card-header {
  margin-bottom: 14px;

  h3 {
    margin: 0;
    font-size: 16px;
  }
}

.main-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(380px, 0.85fr);
  gap: 16px;
}

.ai-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 14px;
  flex-wrap: wrap;
}

.hint {
  color: #909399;
  font-size: 12px;
}

.ai-row+.el-alert {
  margin-top: 12px;
}

.goods-info {
  margin-top: 16px;
  padding: 12px;
  background: #f5f7fa;
  border-radius: 6px;
}

.goods-name {
  font-size: 16px;
  font-weight: 600;

  span {
    color: #909399;
    font-size: 13px;
    font-weight: 400;
  }
}

.goods-meta {
  display: flex;
  gap: 14px;
  align-items: center;
  margin-top: 8px;
  color: #606266;
  font-size: 13px;
}

.weight-row {
  display: flex;
  gap: 10px;
}

.total-price {
  font-size: 22px;
  font-weight: 700;
  color: #f56c6c;
}

.label-preview {
  width: 220px;
  height: 132px;
  border: 1px dashed #c0c4cc;
  border-radius: 6px;
  padding: 8px 10px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  background: #fff;
}

.label-shop {
  font-size: 10px;
  font-weight: 600;
  text-align: center;
}

.label-name {
  font-size: 13px;
  font-weight: 700;
  white-space: nowrap;
  overflow: hidden;
}

.label-price-row {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
}

.label-total {
  font-size: 24px;
  font-weight: 800;
}

.label-unit {
  font-size: 10px;
  text-align: right;
  line-height: 1.2;
}

.label-date {
  font-size: 9px;
}

.label-barcode {
  font-family: monospace;
  font-size: 9px;
  text-align: center;
  letter-spacing: 0.5px;
}

.print-btn {
  background-color: #B4471D;
  border-color: #B4471D;

  &:hover,
  &:focus {
    background-color: #C55A2A;
    border-color: #C55A2A;
  }

  &:active {
    background-color: #9C3C17;
    border-color: #9C3C17;
  }

  &.is-disabled,
  &.is-disabled:hover,
  &.is-disabled:focus {
    background-color: #E6B8A6;
    border-color: #E6B8A6;
  }
}
</style>
