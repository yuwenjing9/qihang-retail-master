<template>
  <el-dialog
    :model-value="modelValue"
    title="选择商品 · 称重核价"
    width="900px"
    top="5vh"
    :close-on-click-modal="false"
    class="pos-ai-dialog"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="ai-body">
      <el-tabs v-model="activeTab" class="mode-tabs" @tab-change="onTabChange">
        <el-tab-pane label="扫码 / 名称 / 关键词 / 图片" name="search" />
        <el-tab-pane label="按商品类别选择" name="category" />
      </el-tabs>

      <template v-if="activeTab === 'search'">
        <div class="ai-search-row">
          <el-input
            v-model="keyword"
            size="large"
            clearable
            placeholder="扫码枪扫描内容 / 商品名称 / 关键词标签（如：苹果、五花肉、矿泉水）"
            @keyup.enter="search()"
          >
            <template #prefix><el-icon><Search /></el-icon></template>
            <template #append>
              <el-button type="primary" :loading="loading" @click="search()">搜索匹配</el-button>
            </template>
          </el-input>
          <label class="image-upload">
            <input type="file" accept="image/*" @change="onImageChange" />
            <el-icon><Camera /></el-icon>
            <span>{{ imageBase64 ? '已选图片' : '图片识别' }}</span>
          </label>
        </div>
      </template>

      <template v-else>
        <div class="category-picker">
          <div class="cat-col">
            <div class="cat-col-title">大类（{{ topCategories.length }}）</div>
            <div class="cat-scroll">
              <div
                v-for="cat in topCategories"
                :key="cat.id"
                class="cat-item"
                :class="{ active: selectedParentId === cat.id }"
                @click="selectParent(cat)"
              >
                <span class="cat-code">{{ cat.number }}</span>
                <span class="cat-name">{{ cat.name }}</span>
              </div>
            </div>
          </div>
          <div class="cat-col">
            <div class="cat-col-title">中类（{{ midCategories.length }}）</div>
            <div class="cat-scroll">
              <div
                v-if="selectedParentId"
                class="cat-item"
                :class="{ active: selectedCategoryId === selectedParentId }"
                @click="selectCategory(selectedParentId)"
              >
                <span class="cat-code">全部</span>
                <span class="cat-name">{{ selectedParentName }} 全部中类</span>
              </div>
              <div
                v-for="cat in midCategories"
                :key="cat.id"
                class="cat-item"
                :class="{ active: selectedCategoryId === cat.id }"
                @click="selectCategory(cat.id)"
              >
                <span class="cat-code">{{ cat.number }}</span>
                <span class="cat-name">{{ cat.name }}</span>
              </div>
              <div v-if="!selectedParentId" class="cat-placeholder">请先在左侧选择大类</div>
            </div>
          </div>
        </div>
        <div class="category-filter">
          <el-input
            v-model="keyword"
            clearable
            placeholder="可再输入商品名称 / 关键词缩小范围（可选）"
            @keyup.enter="search()"
          >
            <template #prefix><el-icon><Search /></el-icon></template>
            <template #append>
              <el-button :loading="loading" @click="search()">筛选</el-button>
            </template>
          </el-input>
        </div>
      </template>

      <div class="ai-tip">
        <el-icon><InfoFilled /></el-icon>
        <span>{{ message || weightHint || '从已录入商品中选择（已入库优先），再称重核算总价（无需 AI 也可操作）' }}</span>
      </div>

      <div v-if="loading" class="ai-loading">
        <el-icon class="is-loading" :size="28" color="#B4471D"><Loading /></el-icon>
        <span>正在查询已录入商品...</span>
      </div>

      <div v-else-if="candidates.length === 0" class="ai-empty">
        <el-icon :size="42" color="#c0c4cc"><Goods /></el-icon>
        <span>{{ activeTab === 'category' ? '该分类下暂无已录入商品，可切换分类，或先到「商品录入」添加' : '没有找到匹配的已录入商品，可切换类别 / 关键词，或先到「商品录入」添加' }}</span>
      </div>

      <template v-else>
        <div class="ai-section-title">
          {{ activeTab === 'category' ? '该分类已录入商品' : '已录入商品' }}（{{ candidates.length }} 个）<span class="ai-engine">匹配引擎：{{ engineText }}</span>
        </div>
        <div class="candidate-list">
          <div
            v-for="item in candidates"
            :key="item.skuId"
            class="candidate-card"
            :class="{ selected: selected?.skuId === item.skuId }"
            @click="selected = item"
          >
            <div class="candidate-img">
              <img v-if="candidateImage(item)" :src="candidateImage(item)" :alt="item.goodsName" />
              <el-icon v-else :size="24"><Goods /></el-icon>
            </div>
            <div class="candidate-main">
              <div class="candidate-name">
                {{ item.goodsName }}
                <span v-if="item.skuName" class="candidate-sku">{{ item.skuName }}</span>
                <el-tag v-if="item.isWeighted === 1" size="small" type="warning" effect="plain">称重</el-tag>
              </div>
              <div class="candidate-meta">
                <span v-if="item.barCode">条码：{{ item.barCode }}</span>
                <span v-if="item.skuCode">编码：{{ item.skuCode }}</span>
                <span>库存：{{ item.availableQuantity ?? 0 }}<em v-if="(item.availableQuantity ?? 0) <= 0" class="not-stocked-tag">未入库</em></span>
              </div>
              <div v-if="item.keywords" class="candidate-tags">
                <el-tag v-for="tag in tagList(item.keywords)" :key="tag" size="small" effect="plain" type="info">
                  {{ tag }}
                </el-tag>
              </div>
              <div class="candidate-match" v-if="item.matchReason">
                匹配度 {{ item.matchScore ?? 0 }}% · {{ item.matchReason }}
              </div>
            </div>
            <div class="candidate-price">
              <span class="price">¥{{ Number(item.retailPrice || 0).toFixed(2) }}</span>
              <span class="price-unit">{{ item.isWeighted === 1 ? '/kg' : '/件' }}</span>
            </div>
          </div>
        </div>

        <div v-if="selected" class="calc-panel">
          <div class="calc-head">
            <span>已选：{{ selected.goodsName }}{{ selected.skuName ? ' ' + selected.skuName : '' }}</span>
            <span class="calc-unit-price">单价 ¥{{ Number(selected.retailPrice || 0).toFixed(2) }}{{ selected.isWeighted === 1 ? '/kg' : '/件' }}</span>
          </div>

          <template v-if="selected.isWeighted === 1">
            <div class="calc-row">
              <label>实际重量(kg)</label>
              <div class="calc-controls">
                <el-input-number
                  v-model="weight"
                  :min="0.001"
                  :max="9999"
                  :precision="3"
                  :step="0.1"
                  controls-position="right"
                />
                <el-button :loading="scaleLoading" @click="readScale">
                  <el-icon><ScaleToOriginal /></el-icon>
                  读取电子秤
                </el-button>
              </div>
            </div>
            <div class="calc-total">
              总价 = ¥{{ Number(selected.retailPrice || 0).toFixed(2) }} × {{ weight || 0 }}kg =
              <strong>¥{{ totalAmount.toFixed(2) }}</strong>
            </div>
          </template>

          <template v-else>
            <div class="calc-row">
              <label>重量(kg) / 数量</label>
              <div class="calc-controls">
                <el-input-number
                  v-model="weight"
                  :min="0.001"
                  :max="9999"
                  :precision="3"
                  :step="0.1"
                  controls-position="right"
                />
                <el-button :loading="scaleLoading" @click="readScale">
                  <el-icon><ScaleToOriginal /></el-icon>
                  读取电子秤
                </el-button>
                <span class="calc-hint">计件商品按数量计价：</span>
                <el-input-number v-model="quantity" :min="1" :max="9999" :step="1" controls-position="right" />
              </div>
            </div>
            <div class="calc-total">
              按重量核价 = ¥{{ Number(selected.retailPrice || 0).toFixed(2) }} × {{ weight || 0 }}kg =
              <strong>¥{{ totalAmount.toFixed(2) }}</strong>
              <span class="calc-hint">（按件：¥{{ Number(selected.retailPrice || 0).toFixed(2) }} × {{ quantity }} = ¥{{ (Number(selected.retailPrice || 0) * quantity).toFixed(2) }}）</span>
            </div>
          </template>
        </div>
      </template>
    </div>

    <template #footer>
      <div class="ai-footer">
        <el-button @click="emit('update:modelValue', false)">取消</el-button>
        <el-button type="primary" :disabled="!selected || totalAmount <= 0" @click="confirm">
          {{ confirmText }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Camera, Goods, InfoFilled, Loading, ScaleToOriginal, Search } from '@element-plus/icons-vue'
import { hardwareAPI, isElectron } from '@/api/hardware'
import {
  listPosCategories,
  matchAiGoods,
  type PosAiCandidate,
  type PosAiMatchResult,
  type PosCategory
} from '@/api/pos/scan'

const props = withDefaults(defineProps<{
  modelValue: boolean
  initialKeyword?: string
  initialWeight?: number
  initialTab?: 'search' | 'category'
  confirmText?: string
}>(), {
  initialTab: 'search',
  confirmText: '加入收银台'
})
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  confirm: [item: {
    goodsId: number
    skuId: string
    name: string
    skuName: string
    price: number
    barCode: string
    quantity: number
    isWeighted: boolean
    weight?: number
  }]
}>()

const activeTab = ref<'search' | 'category'>('search')
const keyword = ref('')
const imageBase64 = ref('')
const loading = ref(false)
const scaleLoading = ref(false)
const message = ref('')
const engine = ref('local-smart-match')
const candidates = ref<PosAiCandidate[]>([])
const selected = ref<PosAiCandidate | null>(null)
const weight = ref(1)
const quantity = ref(1)

const allCategories = ref<PosCategory[]>([])
const selectedParentId = ref<number | null>(null)
const selectedCategoryId = ref<number | null>(null)
const topCategories = computed(() => allCategories.value.filter(c => !c.parentId))
const midCategories = computed(() => allCategories.value.filter(c => c.parentId === selectedParentId.value))
const selectedParentName = computed(() => topCategories.value.find(c => c.id === selectedParentId.value)?.name || '')

const engineText = computed(() => engine.value === 'ai-vision' ? 'AI 视觉识别' : '智能相似匹配')
const weightHint = computed(() =>
  props.initialWeight && props.initialWeight > 0
    ? `已读取重量 ${props.initialWeight}kg，请选择商品后称重核算总价`
    : ''
)
const totalAmount = computed(() => {
  if (!selected.value) return 0
  const price = Number(selected.value.retailPrice || 0)
  return Math.round(price * Number(weight.value || 0) * 100) / 100
})

function tagList(raw: string): string[] {
  return String(raw || '').split(',').map(s => s.trim()).filter(Boolean)
}

function candidateImage(item: PosAiCandidate): string {
  const raw = String(item.colorImage || '').split(',')[0].trim()
  if (!raw) return ''
  if (/^https?:\/\//i.test(raw) || raw.startsWith('data:')) return raw
  return import.meta.env.VITE_APP_BASE_API + (raw.startsWith('/') ? raw : '/' + raw)
}

watch(() => props.modelValue, (open) => {
  if (!open) return
  activeTab.value = props.initialTab || 'search'
  keyword.value = props.initialKeyword || ''
  imageBase64.value = ''
  weight.value = props.initialWeight && props.initialWeight > 0 ? props.initialWeight : 1
  quantity.value = 1
  selected.value = null
  message.value = ''
  void loadCategories()
  search()
})

async function loadCategories() {
  if (allCategories.value.length > 0) return
  try {
    const res = await listPosCategories()
    allCategories.value = Array.isArray(res) ? res : ((res as any)?.data || [])
  } catch {
    allCategories.value = []
  }
}

function onTabChange(tab: string) {
  if (tab === 'category' && allCategories.value.length === 0) void loadCategories()
  selected.value = null
  search()
}

function selectParent(cat: PosCategory) {
  selectedParentId.value = cat.id
  selectedCategoryId.value = cat.id
  void search()
}

function selectCategory(categoryId: number) {
  selectedCategoryId.value = categoryId
  void search()
}

async function search() {
  loading.value = true
  try {
    const res = await matchAiGoods({
      keyword: keyword.value.trim(),
      imageBase64: imageBase64.value || undefined,
      categoryId: activeTab.value === 'category' ? (selectedCategoryId.value ?? undefined) : undefined,
      limit: 30
    })
    const data: PosAiMatchResult = (res as any)?.data || res
    candidates.value = data?.candidates || []
    message.value = data?.message || ''
    engine.value = data?.engine || 'local-smart-match'
    selected.value = candidates.value[0] || null
  } catch (e: any) {
    message.value = e?.message || '查询失败，请重试'
    candidates.value = []
    selected.value = null
  } finally {
    loading.value = false
  }
}

function onImageChange(e: Event) {
  const file = (e.target as HTMLInputElement).files?.[0]
  if (!file) return
  const reader = new FileReader()
  reader.onload = () => {
    const result = String(reader.result || '')
    imageBase64.value = result.includes(',') ? result.split(',')[1] : result
    search()
  }
  reader.readAsDataURL(file)
}

async function readScale() {
  if (!isElectron()) {
    ElMessage.warning('仅桌面端支持读取电子秤，请手动输入重量')
    return
  }
  scaleLoading.value = true
  try {
    const r = await hardwareAPI.readScale()
    if (r.ok && r.weight) {
      let kg = Number(r.weight.weight)
      if (r.weight.unit === 'g') kg = kg / 1000
      else if (r.weight.unit === '斤') kg = kg / 2
      weight.value = Number(kg.toFixed(3))
      ElMessage.success(`已读取稳定重量 ${weight.value}kg`)
    } else {
      ElMessage.warning(r.reason || '未能读取电子秤稳定重量，请手动输入')
    }
  } finally {
    scaleLoading.value = false
  }
}

/** 弹窗已打开时收到扫码枪输入，直接用扫码内容触发相似匹配 */
function scanBarcode(code: string) {
  activeTab.value = 'search'
  keyword.value = String(code || '').trim()
  imageBase64.value = ''
  search()
}

defineExpose({ scanBarcode })

function confirm() {
  const item = selected.value
  if (!item) return
  const isWeighted = item.isWeighted === 1
  if (!weight.value || weight.value <= 0) {
    ElMessage.warning('请输入有效的重量')
    return
  }
  emit('confirm', {
    goodsId: Number(item.goodsId),
    skuId: String(item.skuId),
    name: item.goodsName,
    skuName: item.skuName || '',
    price: Number(item.retailPrice || 0),
    barCode: item.barCode || '',
    quantity: isWeighted ? 1 : quantity.value,
    isWeighted,
    weight: Number(weight.value)
  })
  emit('update:modelValue', false)
}
</script>

<style lang="scss" scoped>
.ai-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.mode-tabs {
  :deep(.el-tabs__header) { margin-bottom: 0; }
}

.ai-search-row {
  display: flex;
  gap: 10px;
  align-items: stretch;

  .el-input {
    flex: 1;
  }
}

.image-upload {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0 16px;
  border: 1px dashed #dcdfe6;
  border-radius: 8px;
  color: #606266;
  font-size: 14px;
  cursor: pointer;
  white-space: nowrap;
  background: #fafbfc;

  &:hover {
    border-color: #B4471D;
    color: #B4471D;
  }

  input {
    display: none;
  }
}

.category-picker {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.cat-col {
  border: 1px solid #e4e7ed;
  border-radius: 8px;
  overflow: hidden;
  background: #fff;
}

.cat-col-title {
  padding: 8px 12px;
  font-size: 13px;
  font-weight: 600;
  color: #303133;
  background: #f5f7fa;
  border-bottom: 1px solid #e4e7ed;
}

.cat-scroll {
  max-height: 210px;
  overflow-y: auto;
  padding: 4px;
}

.cat-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 10px;
  border-radius: 6px;
  cursor: pointer;
  font-size: 13px;
  color: #606266;

  &:hover { background: #fff4ee; color: #B4471D; }
  &.active { background: #B4471D; color: #fff; }
}

.cat-code {
  font-size: 11px;
  opacity: 0.75;
  min-width: 30px;
}

.cat-name {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cat-placeholder {
  padding: 28px 0;
  text-align: center;
  color: #c0c4cc;
  font-size: 13px;
}

.category-filter {
  .el-input { width: 100%; }
}

.ai-tip {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #909399;
  background: #f5f7fa;
  padding: 8px 12px;
  border-radius: 8px;
}

.ai-loading,
.ai-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 34px 0;
  color: #909399;
  font-size: 14px;
}

.ai-section-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 14px;
  font-weight: 600;
  color: #303133;

  .ai-engine {
    font-size: 12px;
    font-weight: 400;
    color: #909399;
  }
}

.candidate-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 260px;
  overflow-y: auto;
  padding-right: 4px;
}

.candidate-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid #e4e7ed;
  border-radius: 10px;
  background: #fff;
  cursor: pointer;
  transition: all 0.15s;

  &:hover {
    border-color: #B4471D;
    background: #fff9f6;
  }

  &.selected {
    border-color: #B4471D;
    background: #fff4ee;
    box-shadow: 0 0 0 1px #B4471D inset;
  }
}

.candidate-img {
  width: 48px;
  height: 48px;
  border-radius: 8px;
  background: #f5f7fa;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  flex-shrink: 0;
  color: #c0c4cc;

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.candidate-main {
  flex: 1;
  min-width: 0;
}

.candidate-name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;

  .candidate-sku {
    font-size: 12px;
    font-weight: 400;
    color: #909399;
  }
}

.candidate-meta {
  display: flex;
  gap: 12px;
  margin-top: 4px;
  font-size: 12px;
  color: #909399;

  .not-stocked-tag {
    margin-left: 4px;
    padding: 0 4px;
    font-style: normal;
    border-radius: 3px;
    background: #fef0f0;
    color: #f56c6c;
  }
}

.candidate-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-top: 4px;
}

.candidate-match {
  margin-top: 3px;
  font-size: 12px;
  color: #B4471D;
}

.candidate-price {
  flex-shrink: 0;
  text-align: right;
  color: #B4471D;

  .price {
    font-size: 18px;
    font-weight: 700;
  }

  .price-unit {
    font-size: 12px;
    color: #909399;
  }
}

.calc-panel {
  padding: 14px 16px;
  border-radius: 10px;
  background: #fafbfc;
  border: 1px solid #ebeef5;
}

.calc-head {
  display: flex;
  justify-content: space-between;
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 12px;

  .calc-unit-price {
    color: #909399;
    font-weight: 400;
  }
}

.calc-row {
  display: flex;
  align-items: center;
  gap: 12px;

  label {
    font-size: 13px;
    color: #606266;
    white-space: nowrap;
  }
}

.calc-controls {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.calc-hint {
  font-size: 12px;
  color: #909399;
}

.calc-total {
  margin-top: 12px;
  font-size: 14px;
  color: #606266;

  strong {
    font-size: 20px;
    color: #B4471D;
    margin-left: 4px;
  }
}

.ai-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
</style>
