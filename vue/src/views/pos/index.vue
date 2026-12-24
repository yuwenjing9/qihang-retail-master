<template>
  <div class="pos-root">
    <div class="pos-body">
      <div class="main-area">
        <div class="toolbar">
          <div class="search-box">
            <el-input
              v-model="searchKeyword"
              placeholder="搜索商品/扫码..."
              clearable
              size="large"
              @keyup.enter="handleSearch"
            >
              <template #prefix>
                <el-icon :size="18"><Search /></el-icon>
              </template>
            </el-input>
          </div>
          <div class="toolbar-actions">
            <button class="cat-item" @click="goTo('/pos/scan-stock')">扫码出入库</button>
            <button class="cat-item" @click="goTo('/pos/price-tag')">称重价签</button>
            <button class="cat-item" @click="openAiRecognize()">AI 识别商品</button>
          </div>
          <div v-if="categories.length > 0" class="categories">
            <div
              class="cat-item"
              :class="{ active: selectedCategory === 'all' }"
              @click="selectCategory('all')"
            >全部</div>
            <div
              v-for="cat in categories"
              :key="cat.id"
              class="cat-item"
              :class="{ active: selectedCategory === cat.id }"
              @click="selectCategory(cat.id)"
            >{{ cat.name }}</div>
          </div>
        </div>

        <div class="product-grid">
          <div v-if="loading" class="loading">
            <el-icon class="is-loading" :size="32" color="#B4471D"><Loading /></el-icon>
            <span>加载中...</span>
          </div>
          <div v-else-if="filteredProducts.length === 0" class="empty">
            <el-icon :size="48" color="#4a4a4a"><Goods /></el-icon>
            <span>暂无商品</span>
          </div>
          <template v-else>
            <div
              v-for="product in filteredProducts"
              :key="product.id"
              class="product-card"
              :class="{ 'has-multi': product.skuList && product.skuList.length > 1, 'no-stock': getTotalAvailableStock(product) <= 0 }"
              @click="handleProductClick(product)"
            >
              <div class="product-image">
                <img
                  v-if="product.image"
                  :src="product.image"
                  :alt="product.name"
                  @error="handleImageError"
                />
                <div v-else class="img-fallback">
                  <el-icon :size="28"><Picture /></el-icon>
                </div>
                <div v-if="product.skuList && product.skuList.length > 1" class="sku-badge">
                  {{ product.skuList.length }}种规格
                </div>
                <div v-if="hasMultipleBatches(product)" class="batch-badge">
                  多批次
                </div>
                <div v-if="getTotalAvailableStock(product) <= 0" class="no-stock-badge">
                  无库存
                </div>
              </div>
              <div class="product-info">
                <div class="product-name" :title="product.name">
                  {{ product.name }}
                  <span v-if="product.shortName" class="product-short-name">({{ product.shortName }})</span>
                </div>
                <div class="product-meta-row">
                  <span class="meta-item" v-if="product.goodsNum">
                    <el-icon><CollectionTag /></el-icon>
                    {{ product.goodsNum }}
                  </span>
                  <span class="meta-item" v-if="product.unitName">
                    单位: {{ product.unitName }}
                  </span>
                </div>
                <div v-if="product.skuList && product.skuList.length > 0" class="product-sku-list">
                  <div v-for="sku in product.skuList.slice(0, 2)" :key="sku.id" class="sku-item-mini">
                    <span class="sku-name">{{ getSkuDisplayName(sku) }}</span>
                    <span class="sku-code" v-if="sku.skuCode">{{ sku.skuCode }}</span>
                    <span class="sku-barcode" v-if="sku.barCode">条码:{{ sku.barCode }}</span>
                    <span class="sku-stock" :class="{ 'low-stock': (sku.inventory?.availableQuantity ?? 0) <= 0 }">
                      库存:{{ sku.inventory?.availableQuantity ?? '-' }}
                    </span>
                  </div>
                  <div v-if="product.skuList.length > 2" class="sku-more">
                    还有{{ product.skuList.length - 2 }}种...
                  </div>
                </div>
                <div class="product-bottom">
                  <div class="price-info">
                    <span class="price">¥{{ formatPrice(product.retailPrice) }}</span>
                    <span class="total-stock" :class="{ 'low-stock': getTotalAvailableStock(product) <= 0 }">
                      <el-icon><Box /></el-icon>
                      总库存:{{ getTotalAvailableStock(product) }}
                    </span>
                  </div>
                  <el-button
                    class="add-btn"
                    type="primary"
                    size="small"
                    circle
                    :disabled="getTotalAvailableStock(product) <= 0"
                  >
                    <el-icon><Plus /></el-icon>
                  </el-button>
                </div>
              </div>
            </div>
          </template>
        </div>

        <div v-if="hasMore && filteredProducts.length > 0" class="load-more">
          <el-button @click="loadMore">加载更多</el-button>
        </div>
      </div>

      <div class="cart-area">
        <div class="cart-header">
          <span class="cart-title">当前订单</span>
          <el-tooltip content="清空" placement="top">
            <el-icon :size="16" class="clear-btn" @click="clearCart"><Delete /></el-icon>
          </el-tooltip>
        </div>

        <div v-if="cartItems.length === 0" class="cart-empty">
          <el-icon :size="48" color="#4a4a4a"><ShoppingCart /></el-icon>
          <span>购物车为空</span>
        </div>

        <div v-else class="cart-items">
          <div
            v-for="(item, idx) in cartItems"
            :key="idx"
            class="cart-item"
          >
            <div class="item-img">
              <el-image v-if="item.image" :src="item.image" fit="cover" />
              <div v-else class="img-placeholder"><el-icon><Picture /></el-icon></div>
            </div>
            <div class="item-detail">
              <div class="item-name" :title="item.name">
                {{ item.shortName || item.name }}
                <span class="item-full-name" v-if="item.shortName">{{ item.name }}</span>
              </div>
              <div class="item-sku-row">
                <span class="item-sku" v-if="item.skuName">{{ item.skuName }}</span>
                <span class="item-sku-code" v-if="item.skuCode">{{ item.skuCode }}</span>
              </div>
              <div class="item-meta-row">
                <span class="item-barcode" v-if="item.barCode">条码: {{ item.barCode }}</span>
                <span class="item-batch" v-if="item.batchNum">批次: {{ item.batchNum }}</span>
              </div>
              <div class="item-price">
                ¥{{ item.price.toFixed(2) }}<span v-if="item.isWeighted">/kg</span>
                <span v-if="item.isWeighted" class="item-weight"> × {{ item.weight }}kg = ¥{{ (item.price * item.weight).toFixed(2) }}</span>
              </div>
            </div>
            <div class="item-qty" v-if="!item.isWeighted">
              <el-button size="small" circle @click="decreaseQty(idx)" :disabled="item.quantity <= 1">
                <el-icon><Minus /></el-icon>
              </el-button>
              <span class="qty-num">{{ item.quantity }}</span>
              <el-button size="small" circle @click="increaseQty(idx)">
                <el-icon><Plus /></el-icon>
              </el-button>
            </div>
            <div class="item-qty" v-else>
              <span class="qty-num">称重</span>
            </div>
            <el-icon :size="14" class="remove-btn" @click="removeItem(idx)"><Close /></el-icon>
          </div>
        </div>

        <div class="cart-summary">
          <div class="sum-row">
            <span>商品数量</span>
            <span>{{ cartCount }} 件</span>
          </div>
          <div class="sum-row">
            <span>商品金额</span>
            <span>¥{{ subtotal.toFixed(2) }}</span>
          </div>
          <div class="sum-row total">
            <span>应付金额</span>
            <span class="total-amount">¥{{ finalAmount.toFixed(2) }}</span>
          </div>
        </div>

        <div class="cart-footer">
          <el-button
            class="hold-btn"
            :disabled="cartItems.length === 0"
            @click="handleHold"
          >
            挂单
          </el-button>
          <el-button
            class="checkout-btn"
            type="primary"
            :disabled="cartItems.length === 0"
            @click="openCheckout"
          >
            结账 ¥{{ finalAmount.toFixed(2) }}
          </el-button>
        </div>
      </div>
    </div>

    <el-dialog
      v-model="showSkuDialog"
      title="选择规格"
      width="650px"
      class="sku-dialog"
    >
      <div class="sku-dialog-body">
        <div class="product-preview">
          <img v-if="selectedProduct?.image" :src="selectedProduct.image" />
          <div class="preview-info">
            <h3>{{ selectedProduct?.name }}</h3>
            <p class="preview-meta">
              <span v-if="selectedProduct?.goodsNum">编码: {{ selectedProduct.goodsNum }}</span>
              <span v-if="selectedProduct?.retailPrice">零售价: ¥{{ formatPrice(selectedProduct.retailPrice) }}</span>
            </p>
          </div>
        </div>
        
        <div class="sku-list">
          <div
            v-for="sku in selectedProduct?.skuList"
            :key="sku.id"
            class="sku-item"
            :class="{ 
              active: selectedSku?.id === sku.id,
              'no-stock': (sku.inventory?.availableQuantity ?? 0) <= 0
            }"
            @click="(sku.inventory?.availableQuantity ?? 0) > 0 && selectSku(sku)"
          >
            <div class="sku-info">
              <div class="sku-name">{{ getSkuDisplayName(sku) }}</div>
              <div class="sku-meta">
                <span v-if="sku.skuCode">SKU: {{ sku.skuCode }}</span>
                <span v-if="sku.barCode">条码: {{ sku.barCode }}</span>
              </div>
              <div class="sku-stock-info">
                <span class="stock-item">
                  <el-icon><Box /></el-icon>
                  库存: {{ sku.inventory?.availableQuantity ?? '-' }}
                </span>
                <span v-if="sku.batches && sku.batches.length > 1" class="batch-indicator">
                  {{ sku.batches.length }}个批次
                </span>
              </div>
            </div>
            <div class="sku-price">¥{{ formatPrice(sku.retailPrice) }}</div>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="showSkuDialog = false">取消</el-button>
        <el-button type="primary" :disabled="!selectedSku" @click="confirmSkuSelect">
          确认选择
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="showPaymentDialog"
      title="确认结账"
      width="480px"
      :close-on-click-modal="false"
      class="payment-dialog"
    >
      <div class="dialog-body">
        <div class="amount-display">
          <span class="label">应付金额</span>
          <span class="amount">¥{{ finalAmount.toFixed(2) }}</span>
        </div>
        
        <div class="pay-methods">
          <div
            v-for="m in payMethods"
            :key="m.key"
            class="pay-item"
            :class="{ active: selectedPay === m.key }"
            @click="selectedPay = m.key"
          >
            <el-icon :size="24"><component :is="m.icon" /></el-icon>
            <span>{{ m.name }}</span>
          </div>
        </div>

        <div class="member-section">
          <div class="member-title">会员信息（可选）</div>
          <el-input
            v-model="memberPhoneInput"
            placeholder="输入会员手机号查询"
            clearable
            @keyup.enter="searchMember"
          >
            <template #prefix><el-icon><User /></el-icon></template>
            <template #append>
              <el-button :loading="memberSearching" @click="searchMember">查询</el-button>
            </template>
          </el-input>
          <div v-if="checkoutMember" class="member-card">
            <div class="member-row">
              <span class="member-name">{{ checkoutMember.name || checkoutMember.phone }}</span>
              <span class="member-phone">{{ checkoutMember.phone }}</span>
            </div>
            <div class="member-row member-stats">
              <span>当前积分 <b>{{ checkoutMember.points ?? 0 }}</b></span>
              <span class="earn-points">本单预计 +{{ earnedPoints }} 积分</span>
            </div>
          </div>
          <div v-else-if="memberTip" class="member-tip">{{ memberTip }}</div>
        </div>
      </div>
      <template #footer>
        <el-button @click="showPaymentDialog = false">取消</el-button>
        <el-button type="primary" :disabled="!selectedPay" @click="confirmPay">
          确认支付
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="showSuccessDialog"
      title=""
      width="360px"
      :show-close="false"
      class="success-dialog"
    >
      <div class="success-body">
        <el-icon :size="64" color="#67C23A"><CircleCheckFilled /></el-icon>
        <h3>支付成功</h3>
        <div class="order-info">
          <div class="info-row">
            <span>订单号</span>
            <span>{{ lastOrderNo }}</span>
          </div>
          <div class="info-row">
            <span>金额</span>
            <span class="amount">¥{{ lastOrderAmount.toFixed(2) }}</span>
          </div>
        </div>
      </div>
      <template #footer>
        <div class="success-footer">
          <el-button v-if="desktop && lastOrderData" @click="reprintLastOrder">
            <el-icon><Printer /></el-icon>打印小票
          </el-button>
          <el-button class="full-btn" type="primary" @click="showSuccessDialog = false">
            继续收银
          </el-button>
        </div>
      </template>
    </el-dialog>

    <PosAiRecognizeDialog
      ref="aiDialogRef"
      v-model="aiDialogVisible"
      :initial-keyword="aiKeyword"
      :initial-weight="aiInitialWeight"
      @confirm="handleAiConfirm"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Search, Loading, Goods, Picture, Plus, Minus, Close,
  ShoppingCart, Delete, Wallet, CreditCard, Money, CircleCheckFilled,
  CollectionTag, Postcard, Box, Printer, User
} from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
import { getGoodsList, getSkuInventory, getSkuInventoryBatches, batchSkuInventory, getMemberByPhone, submitOrder } from '@/api/pos/pos'
import { listCategory } from '@/api/goods/category'
import { resolveScanGoods, type PosScanGoods } from '@/api/pos/scan'
import { hardwareAPI, isElectron } from '@/api/hardware'
import { useBarcodeScanner } from '@/utils/barcodeScanner'
import PosAiRecognizeDialog from './components/PosAiRecognizeDialog.vue'

interface InventoryInfo {
  skuId: string
  quantity: number
  availableQuantity: number
}

interface InventoryBatch {
  id: number
  skuId: string
  batchNum: string
  currentQty: number
  barcode: string
  stockStatus: number
}

interface Product {
  id: string
  name: string
  shortName?: string
  image?: string
  goodsNum?: string
  barCode?: string
  unitName?: string
  retailPrice?: number
  categoryId?: number
  skuList?: SkuItem[]
  [key: string]: any
}

interface SkuItem {
  id: string
  goodsId?: string
  skuName?: string
  skuCode?: string
  barCode?: string
  colorValue?: string
  sizeValue?: string
  styleValue?: string
  retailPrice?: number
  inventory?: InventoryInfo
  batches?: InventoryBatch[]
  [key: string]: any
}

const products = ref<Product[]>([])
const categories = ref<any[]>([])
const allCategories = ref<any[]>([])
const loading = ref(false)
const hasMore = ref(false)
const pageNum = ref(1)
const searchKeyword = ref('')
const selectedCategory = ref<string | number>('all')

const cartItems = ref<any[]>([])
const showPaymentDialog = ref(false)
const showSuccessDialog = ref(false)
const showSkuDialog = ref(false)
const aiDialogVisible = ref(false)
const aiKeyword = ref('')
const aiInitialWeight = ref<number | undefined>(undefined)
const aiDialogRef = ref<InstanceType<typeof PosAiRecognizeDialog> | null>(null)
const selectedPay = ref('')
const lastOrderNo = ref('')
const lastOrderAmount = ref(0)
const desktop = isElectron()
/** 成功弹窗补打用：快照最后一单的小票数据 */
const lastOrderData = ref<{ orderNo: string; items: any[]; total: number; final: number } | null>(null)
const selectedProduct = ref<Product | null>(null)
const selectedSku = ref<SkuItem | null>(null)

const payMethods = [
  { key: 'wechat', name: '微信支付', icon: Wallet },
  { key: 'alipay', name: '支付宝', icon: CreditCard },
  { key: 'cash', name: '现金', icon: Money },
  { key: 'card', name: '银行卡', icon: CreditCard },
]

const filteredProducts = computed(() => {
  let result = products.value
  if (selectedCategory.value !== 'all') {
    const catId = Number(selectedCategory.value)
    const catIds = new Set<number>([catId])
    allCategories.value.forEach(c => {
      if (Number(c.parentId) === catId) catIds.add(Number(c.id))
    })
    result = result.filter(p => catIds.has(Number(p.categoryId)))
  }
  if (searchKeyword.value) {
    const kw = searchKeyword.value.toLowerCase()
    result = result.filter(p =>
      p.name?.toLowerCase().includes(kw) ||
      p.goodsNum?.toLowerCase().includes(kw) ||
      p.barCode?.toLowerCase().includes(kw) ||
      (p as any).keywords?.toLowerCase().includes(kw)
    )
  }
  return result
})

const router = useRouter()
function goTo(path: string) {
  router.push(path)
}

const cartCount = computed(() => cartItems.value.reduce((s, i) => s + i.quantity, 0))
const subtotal = computed(() => cartItems.value.reduce((s, i) => {
  // 称重商品按实际重量 × 单价计价，数量仅计 1 份
  const qty = i.isWeighted && i.weight > 0 ? i.weight : i.quantity
  return s + i.price * qty
}, 0))
const finalAmount = computed(() => Math.max(0, subtotal.value))

// 结账会员与积分：1 元 = 1 积分，不足 1 元舍弃
const memberPhoneInput = ref('')
const checkoutMember = ref<any>(null)
const memberTip = ref('')
const memberSearching = ref(false)
const earnedPoints = computed(() => Math.floor(finalAmount.value))

async function searchMember() {
  const phone = memberPhoneInput.value.trim()
  if (!phone) {
    checkoutMember.value = null
    memberTip.value = ''
    return
  }
  memberSearching.value = true
  memberTip.value = ''
  try {
    const res: any = await getMemberByPhone(phone, 0)
    checkoutMember.value = res?.data ?? res
    memberTip.value = ''
  } catch (e: any) {
    checkoutMember.value = null
    memberTip.value = e?.response?.data?.msg || e?.message || '未找到该会员'
  } finally {
    memberSearching.value = false
  }
}

function resetCheckoutMember() {
  memberPhoneInput.value = ''
  checkoutMember.value = null
  memberTip.value = ''
}

function formatPrice(price: any) {
  if (price === null || price === undefined) return '0.00'
  return Number(price).toFixed(2)
}

function getTotalAvailableStock(product: Product): number {
  if (!product.skuList || product.skuList.length === 0) {
    return product.inventory?.availableQuantity ?? (product as any).quantity ?? 0
  }
  let total = 0
  for (const sku of product.skuList) {
    total += sku.inventory?.availableQuantity ?? 0
  }
  return total
}

function hasMultipleBatches(product: Product): boolean {
  if (!product.skuList || product.skuList.length === 0) return false
  for (const sku of product.skuList) {
    if (sku.batches && sku.batches.length > 1) {
      return true
    }
  }
  return false
}

function getSkuDisplayName(sku: SkuItem): string {
  if (sku.colorValue || sku.sizeValue || sku.styleValue) {
    const parts = []
    if (sku.colorValue) parts.push(sku.colorValue)
    if (sku.sizeValue) parts.push(sku.sizeValue)
    if (sku.styleValue) parts.push(sku.styleValue)
    return parts.join('/')
  }
  return sku.skuName || '默认'
}

function handleImageError(event: Event) {
  const target = event.target as HTMLImageElement
  target.style.display = 'none'
}

async function loadProducts(reset = true) {
  if (reset) {
    pageNum.value = 1
    products.value = []
  }
  loading.value = true
  try {
    const res: any = await getGoodsList({ pageNum: pageNum.value, pageSize: 24, status: 1 })
    const list = res.rows || []
    products.value = reset ? list : [...products.value, ...list]
    hasMore.value = list.length >= 24
    preloadInventory()
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}

async function preloadInventory() {
  const skuIds: string[] = []
  for (const p of products.value) {
    if (p.skuList) {
      for (const sku of p.skuList) {
        skuIds.push(sku.id)
      }
    }
  }
  if (skuIds.length === 0) return
  try {
    const res: any = await batchSkuInventory(skuIds)
    const invMap = res.data?.inventory || {}
    const batchMap = res.data?.batches || {}
    for (const p of products.value) {
      if (p.skuList) {
        for (const sku of p.skuList) {
          const inv = invMap[sku.id]
          if (inv) {
            sku.inventory = {
              skuId: sku.id,
              quantity: inv.quantity || 0,
              availableQuantity: inv.availableQuantity || 0
            }
          }
          const batches = batchMap[sku.id]
          if (batches && batches.length > 0) {
            sku.batches = batches
          }
        }
      }
    }
  } catch (e) {
    console.error('批量加载库存失败', e)
  }
}

async function loadCategories() {
  try {
    const res: any = await listCategory({})
    allCategories.value = res.rows || []
    categories.value = allCategories.value
      .filter(c => Number(c.parentId) === 0)
      .sort((a, b) => String(a.number || '').localeCompare(String(b.number || '')))
  } catch (e) {
    console.error(e)
  }
}

function selectCategory(id: string | number) {
  selectedCategory.value = id
}

async function handleSearch() {
  const kw = searchKeyword.value.trim()
  if (!kw) return
  try {
    const goods = await resolveScanGoods(kw)
    await addScannedGoodsToCart(goods, kw)
  } catch {
    // 非条码关键词：由 filteredProducts 做本地过滤，无需报错
  }
}

async function loadSkuInventory(sku: SkuItem) {
  try {
    const invRes = await getSkuInventory(sku.id)
    if (invRes && invRes.data) {
      sku.inventory = {
        skuId: sku.id,
        quantity: invRes.data.quantity || 0,
        availableQuantity: invRes.data.availableQuantity || 0
      }
    }
    
    const batchRes = await getSkuInventoryBatches(sku.id)
    if (batchRes && batchRes.data && batchRes.data.length > 0) {
      sku.batches = batchRes.data.filter((b: InventoryBatch) => b.currentQty > 0)
    }
  } catch (e) {
    console.error('加载SKU库存失败', e)
  }
}

async function handleProductClick(product: Product) {
  if (product.skuList && product.skuList.length > 1) {
    selectedProduct.value = product
    selectedSku.value = null
    
    const needLoad = product.skuList.filter(sku => !sku.inventory || !sku.batches)
    if (needLoad.length > 0) {
      const skuIds = needLoad.map(sku => sku.id)
      try {
        const res: any = await batchSkuInventory(skuIds)
        const invMap = res.data?.inventory || {}
        const batchMap = res.data?.batches || {}
        for (const sku of needLoad) {
          const inv = invMap[sku.id]
          if (inv) {
            sku.inventory = { skuId: sku.id, quantity: inv.quantity || 0, availableQuantity: inv.availableQuantity || 0 }
          }
          const batches = batchMap[sku.id]
          if (batches && batches.length > 0) {
            sku.batches = batches
          }
        }
      } catch (e) {
        console.error('批量加载库存失败', e)
      }
    }
    
    showSkuDialog.value = true
  } else {
    await addToCart(product)
  }
}

function selectSku(sku: SkuItem) {
  selectedSku.value = sku
}

async function confirmSkuSelect() {
  if (!selectedProduct.value || !selectedSku.value) return
  
  const sku = selectedSku.value
  const product = selectedProduct.value

  if (!sku.inventory || sku.inventory.availableQuantity <= 0) {
    ElMessage.warning('该商品无库存')
    return
  }
  
  const firstBatch = sku.batches && sku.batches.length > 0 ? sku.batches[0] : undefined
  await addToCartWithSku(product, sku, firstBatch)
}

async function addToCart(product: Product) {
  const sku = product.skuList?.[0]
  if (!sku) {
    ElMessage.error('该商品没有SKU')
    return
  }
  
  if (!sku.inventory) {
    await loadSkuInventory(sku)
  }
  
  if (!sku.inventory || sku.inventory.availableQuantity <= 0) {
    ElMessage.warning('该商品无库存')
    return
  }
  
  const firstBatch = sku.batches && sku.batches.length > 0 ? sku.batches[0] : undefined
  await addToCartWithSku(product, sku, firstBatch)
}

async function addToCartWithSku(product: Product, sku: SkuItem, batch?: InventoryBatch) {
  const cartItem = {
    goodsId: product.id,
    skuId: sku.id,
    name: product.name,
    shortName: product.shortName || '',
    skuName: sku.skuName || `${sku.colorValue || ''}${sku.sizeValue ? ' / ' + sku.sizeValue : ''}`,
    image: product.image,
    price: sku.retailPrice || product.retailPrice || 0,
    barCode: batch?.barcode || sku.barCode || product.barCode,
    skuCode: sku.skuCode,
    batchNum: batch?.batchNum || '',
    quantity: 1,
  }
  
  addToCartWithItem(cartItem)
  closeDialogs()
}

function closeDialogs() {
  showSkuDialog.value = false
  selectedProduct.value = null
  selectedSku.value = null
}

function getAvailableQty(skuId: string): number {
  for (const p of products.value) {
    if (!p.skuList) continue
    const sku = p.skuList.find((s: SkuItem) => s.id === skuId)
    if (sku?.inventory) return sku.inventory.availableQuantity ?? 0
  }
  return 0
}

function addToCartWithItem(item: any) {
  const idx = cartItems.value.findIndex(i =>
    i.goodsId === item.goodsId && i.skuId === item.skuId && i.barCode === item.barCode &&
    (i.weight || 0) === (item.weight || 0)
  )
  if (!item.isWeighted) {
    const cartQty = idx > -1 ? cartItems.value[idx].quantity : 0
    const avail = getAvailableQty(item.skuId)
    if (avail > 0 && cartQty + 1 > avail) {
      ElMessage.warning('已超出可用库存')
      return
    }
  }
  if (idx > -1 && !item.isWeighted) {
    cartItems.value[idx].quantity++
  } else {
    cartItems.value.push(item)
  }
  const name = item.shortName || item.name
  const skuInfo = item.skuName ? ` (${item.skuName})` : ''
  const batchInfo = item.batchNum ? ` - 批次:${item.batchNum}` : ''
  const weightInfo = item.isWeighted ? ` - ${item.weight}kg` : ''
  ElMessage.success(`已添加: ${name}${skuInfo}${batchInfo}${weightInfo}`)
}

function increaseQty(idx: number) {
  const item = cartItems.value[idx]
  const avail = getAvailableQty(item.skuId)
  if (avail > 0 && item.quantity + 1 > avail) {
    ElMessage.warning('已超出可用库存')
    return
  }
  item.quantity++
}

function decreaseQty(idx: number) {
  if (cartItems.value[idx].quantity > 1) {
    cartItems.value[idx].quantity--
  } else {
    removeItem(idx)
  }
}

function removeItem(idx: number) {
  cartItems.value.splice(idx, 1)
}

async function clearCart() {
  if (cartItems.value.length === 0) return
  try {
    await ElMessageBox.confirm('确定清空购物车？', '提示', { type: 'warning' })
    cartItems.value = []
  } catch {}
}

function openCheckout() {
  if (cartItems.value.length === 0) {
    ElMessage.warning('购物车为空')
    return
  }
  selectedPay.value = ''
  resetCheckoutMember()
  showPaymentDialog.value = true
}

function handleHold() {
  ElMessage.info('挂单功能开发中...')
}

async function confirmPay() {
  showPaymentDialog.value = false
  const orderNo = 'POS' + Date.now()
  const soldItems = [...cartItems.value]
  const payAmount = finalAmount.value
  const subAmount = subtotal.value
  try {
    await submitOrder({
      orderNo,
      items: soldItems.map(i => ({
        goodsId: i.goodsId,
        skuId: i.skuId,
        name: i.name,
        skuName: i.skuName,
        price: i.price,
        quantity: i.quantity,
        barCode: i.barCode,
        isWeighted: !!i.isWeighted,
        weight: i.weight || undefined,
      })),
      payAmount,
      payMethod: selectedPay.value,
      memberId: checkoutMember.value?.id,
    })
    lastOrderNo.value = orderNo
    lastOrderAmount.value = payAmount
    lastOrderData.value = { orderNo, items: soldItems, total: subAmount, final: payAmount }
    cartItems.value = []
    showSuccessDialog.value = true
    await printReceipt(orderNo, soldItems, subAmount, payAmount)
  } catch (e) {
    console.error(e)
    ElMessage.error('下单失败')
  }
}

/** 支付成功后打小票（桌面端；失败自动重试 1 次，仍失败只提示不阻断收银） */
async function printReceipt(orderNo: string, items: any[], total: number, final: number) {
  if (!isElectron()) return
  const payload = {
    title: '收银小票',
    shopName: '邻里鲜仓',
    orderNo,
    time: new Date().toLocaleString('zh-CN'),
    items: items.map(i => {
      const qty = i.isWeighted && i.weight > 0 ? i.weight : i.quantity
      return {
        goodsName: i.name,
        skuName: i.skuName,
        barcode: i.barCode,
        unitPrice: i.price,
        quantity: qty,
        subtotal: Number((i.price * qty).toFixed(2)),
      }
    }),
    totalAmount: total,
    discountAmount: Math.max(0, total - final),
    finalAmount: final,
    payMethod: selectedPay.value,
    receivedAmount: selectedPay.value === 'cash' ? final : undefined,
  }
  let r = await hardwareAPI.printReceipt(payload)
  if (!r.ok) r = await hardwareAPI.printReceipt(payload)
  if (!r.ok) ElMessage.warning(`小票打印失败：${r.reason || '未知原因'}${r.hint ? '（' + r.hint + '）' : ''}`)
}

/** 成功弹窗内手动补打最后一单 */
function reprintLastOrder() {
  const d = lastOrderData.value
  if (!d) return
  printReceipt(d.orderNo, d.items, d.total, d.final)
}

// ---- 硬件：扫码枪（桌面端主进程推送，浏览器端键盘缓冲兜底）----

function findSkuByBarcode(code: string): { product: Product; sku?: SkuItem } | null {
  const kw = code.toLowerCase()
  for (const p of products.value) {
    const sku = p.skuList?.find(s =>
      (s.barCode && s.barCode.toLowerCase() === kw) ||
      (s.skuCode && s.skuCode.toLowerCase() === kw)
    )
    if (sku) return { product: p, sku }
    if ((p.barCode && p.barCode.toLowerCase() === kw) || (p.goodsNum && p.goodsNum.toLowerCase() === kw)) {
      return { product: p }
    }
  }
  return null
}

/** 称重商品：优先取含重量条码中的重量，否则读电子秤，最后让收银员手动输入 */
async function resolveWeight(goods: PosScanGoods): Promise<number | null> {
  if (goods.weightKg && goods.weightKg > 0) return goods.weightKg
  if (!goods.isWeighted) return null
  if (desktop) {
    const r = await hardwareAPI.readScale()
    if (r.ok && r.weight) {
      return Number(r.weight.weight.toFixed(3))
    }
  }
  try {
    const input = await ElMessageBox.prompt(
      '未能读取电子秤稳定重量，请手动输入重量（kg）',
      '称重商品',
      { inputPattern: /^\d+(\.\d{1,3})?$/, inputErrorMessage: '请输入 0.001~9999 之间的重量' }
    )
    const w = Number(input.value)
    return w > 0 ? w : null
  } catch {
    return null
  }
}

async function addScannedGoodsToCart(goods: PosScanGoods, code: string) {
  const weight = await resolveWeight(goods)
  if (goods.isWeighted && (!weight || weight <= 0)) return
  addToCartWithItem({
    goodsId: String(goods.goodsId),
    skuId: String(goods.skuId),
    name: goods.goodsName,
    skuName: goods.skuName || '',
    price: Number(goods.retailPrice || 0),
    barCode: code,
    quantity: 1,
    isWeighted: !!goods.isWeighted,
    weight: weight || undefined,
  })
}

function openAiRecognize(keyword = '', weight?: number) {
  aiKeyword.value = keyword
  aiInitialWeight.value = weight
  aiDialogVisible.value = true
}

function handleAiConfirm(item: any) {
  addToCartWithItem(item)
}

async function handleBarcode(code: string) {
  const clean = String(code || '').trim()
  if (!clean) return
  if (aiDialogVisible.value) {
    aiDialogRef.value?.scanBarcode(clean)
    return
  }
  // 优先请求后端解析：支持未在首页加载的商品、批次条码及含重量 EAN-13 条码
  try {
    const goods = await resolveScanGoods(clean)
    await addScannedGoodsToCart(goods, clean)
    searchKeyword.value = ''
    return
  } catch (e: any) {
    const msg = e?.response?.data?.msg || ''
    if (msg && msg.includes('未找到')) {
      openAiRecognize(clean, parseWeightBarcode(clean))
      return
    }
    console.warn('后端条码解析失败，回退本地匹配', e)
  }
  const hit = findSkuByBarcode(clean)
  if (!hit) {
    openAiRecognize(clean, parseWeightBarcode(clean))
    return
  }
  if (hit.sku) {
    await addToCartWithSku(hit.product, hit.sku, hit.sku.batches?.[0])
  } else if (hit.product.skuList && hit.product.skuList.length > 1) {
    await handleProductClick(hit.product)
  } else {
    await addToCart(hit.product)
  }
}

/** 含重量 EAN-13 条码（2 + 5位商品码 + 5位克重 + 1位校验位）中提取重量(kg) */
function parseWeightBarcode(code: string): number | undefined {
  const m = /^2(\d{5})(\d{5})\d$/.exec(code)
  if (!m) return undefined
  const grams = Number(m[2])
  return grams > 0 ? grams / 1000 : undefined
}

// 桌面端与浏览器端统一订阅扫码枪
useBarcodeScanner(handleBarcode)

// ---- 硬件：客显屏实时推送应付金额 ----
watch(finalAmount, (v) => {
  if (isElectron()) hardwareAPI.displayAmount(v.toFixed(2))
})

function loadMore() {
  if (hasMore.value) {
    pageNum.value++
    loadProducts(false)
  }
}

let stopScaleListener: (() => void) | null = null

onMounted(() => {
  loadProducts()
  loadCategories()
  // 电子秤「放上商品」自动调起 AI 识别弹窗（开关在硬件设置页控制）
  stopScaleListener = hardwareAPI.onScaleItemPlaced(({ weightKg }) => {
    if (!desktop || aiDialogVisible.value || showPaymentDialog.value || showSuccessDialog.value || showSkuDialog.value) return
    openAiRecognize('', weightKg)
  })
})

onUnmounted(() => {
  stopScaleListener?.()
  stopScaleListener = null
})
</script>

<style lang="scss" scoped>
.pos-root {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  background: #f5f7fa;
  color: #303133;
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', sans-serif;
}

.pos-body {
  flex: 1;
  display: flex;
  gap: 16px;
  min-height: 0;
  overflow: hidden;
}

.main-area {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  background: #f5f7fa;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px 20px;
  background: #ffffff;
  border-bottom: 1px solid #e4e7ed;
  flex-shrink: 0;

  .toolbar-actions {
    display: flex;
    gap: 8px;
    flex-shrink: 0;
  }

  .cat-item {
    padding: 8px 18px;
    border-radius: 20px;
    font-family: inherit;
    font-size: 14px;
    font-weight: 500;
    line-height: 1.4;
    color: #606266;
    background: #f5f7fa;
    border: 1px solid #e4e7ed;
    cursor: pointer;
    white-space: nowrap;
    transition: all 0.2s;

    &:hover {
      color: #303133;
      background: #ecf5ff;
      border-color: #B4471D;
    }

    &.active {
      color: #ffffff;
      background: #B4471D;
      border-color: #B4471D;
    }
  }

  .search-box {
    width: 280px;
    flex-shrink: 0;

    :deep(.el-input__wrapper) {
      background: #f5f7fa;
      box-shadow: none;
      border: 1px solid #e4e7ed;
      border-radius: 8px;

      &:hover {
        border-color: #c0c4cc;
      }

      &.is-focus {
        border-color: #B4471D;
      }
    }

    :deep(.el-input__inner) {
      color: #303133;

      &::placeholder {
        color: #c0c4cc;
      }
    }

    :deep(.el-input__prefix-inner) {
      color: #909399;
    }
  }

  .categories {
    display: flex;
    gap: 8px;
    overflow-x: auto;
    flex: 1;

    &::-webkit-scrollbar {
      height: 0;
    }
  }
}

.product-grid {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 12px;
  padding: 16px;
  overflow-y: auto;
  align-content: start;

  &::-webkit-scrollbar {
    width: 8px;
  }

  &::-webkit-scrollbar-track {
    background: #f5f7fa;
  }

  &::-webkit-scrollbar-thumb {
    background: #dcdfe6;
    border-radius: 4px;

    &:hover {
      background: #c0c4cc;
    }
  }

  .loading,
  .empty {
    grid-column: 1 / -1;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 12px;
    padding: 60px 0;
    color: #909399;
  }
}

.product-card {
  background: #ffffff;
  border-radius: 12px;
  overflow: hidden;
  cursor: pointer;
  transition: all 0.2s;
  border: 1px solid #e4e7ed;

  &:hover:not(.no-stock) {
    transform: translateY(-2px);
    border-color: #B4471D;
    box-shadow: 0 4px 16px rgba(0, 0, 0, 0.08);
  }

  &.has-multi {
    border-style: dashed;
  }

  &.no-stock {
    opacity: 0.6;
    cursor: not-allowed;
  }

  .product-image {
    position: relative;
    width: 100%;
    height: 120px;
    background: #f5f7fa;
    overflow: hidden;

    .img-fallback {
      width: 100%;
      height: 100%;
      display: flex;
      align-items: center;
      justify-content: center;
      color: #c0c4cc;
    }

    img {
      width: 100%;
      height: 100%;
      object-fit: cover;
      display: block;
    }

    .sku-badge {
      position: absolute;
      top: 8px;
      left: 8px;
      padding: 3px 8px;
      background: rgba(180, 71, 29, 0.9);
      color: #fff;
      border-radius: 10px;
      font-size: 11px;
      font-weight: 500;
    }

    .batch-badge {
      position: absolute;
      top: 8px;
      right: 8px;
      padding: 3px 8px;
      background: rgba(64, 158, 255, 0.9);
      color: #fff;
      border-radius: 10px;
      font-size: 11px;
      font-weight: 500;
    }

    .no-stock-badge {
      position: absolute;
      bottom: 8px;
      left: 50%;
      transform: translateX(-50%);
      padding: 3px 12px;
      background: rgba(245, 108, 108, 0.9);
      color: #fff;
      border-radius: 10px;
      font-size: 11px;
      font-weight: 500;
    }
  }

  .product-info {
    padding: 10px;

    .product-name {
      font-size: 13px;
      font-weight: 600;
      color: #303133;
      margin-bottom: 6px;
      overflow: hidden;
      text-overflow: ellipsis;
      display: -webkit-box;
      -webkit-line-clamp: 1;
      -webkit-box-orient: vertical;
      line-height: 18px;

      .product-short-name {
        font-weight: normal;
        color: #606266;
        font-size: 12px;
      }
    }

    .product-meta-row {
      display: flex;
      gap: 10px;
      margin-bottom: 6px;

      .meta-item {
        display: flex;
        align-items: center;
        gap: 3px;
        font-size: 11px;
        color: #909399;

        .el-icon {
          font-size: 12px;
        }
      }
    }

    .product-sku-list {
      margin-bottom: 8px;
      background: #f5f7fa;
      border-radius: 6px;
      padding: 6px 8px;

      .sku-item-mini {
        display: flex;
        flex-wrap: wrap;
        gap: 6px;
        font-size: 11px;
        color: #606266;
        padding: 2px 0;

        .sku-name {
          font-weight: 500;
          color: #303133;
        }

        .sku-code {
          color: #909399;
        }

        .sku-barcode {
          color: #909399;
        }

        .sku-stock {
          margin-left: auto;
          color: #67c23a;

          &.low-stock {
            color: #f56c6c;
          }
        }
      }

      .sku-more {
        font-size: 10px;
        color: #909399;
        padding-top: 2px;
      }
    }

    .product-bottom {
      display: flex;
      justify-content: space-between;
      align-items: center;

      .price-info {
        display: flex;
        flex-direction: column;
        gap: 2px;

        .price {
          font-size: 16px;
          font-weight: 700;
          color: #B4471D;
        }

        .total-stock {
          display: flex;
          align-items: center;
          gap: 2px;
          font-size: 11px;
          color: #67c23a;

          .el-icon {
            font-size: 12px;
          }

          &.low-stock {
            color: #f56c6c;
          }
        }
      }

      .add-btn {
        background: #B4471D;
        border: none;

        &:hover:not(:disabled) {
          background: #C55A2A;
        }

        &:disabled {
          background: #dcdfe6;
        }
      }
    }
  }
}

.load-more {
  padding: 12px;
  text-align: center;
  flex-shrink: 0;

  :deep(.el-button) {
    background: #ffffff;
    border: 1px solid #e4e7ed;
    color: #606266;

    &:hover {
      border-color: #B4471D;
      color: #B4471D;
    }
  }
}

.cart-area {
  width: 360px;
  background: #ffffff;
  border: 1px solid #e4e7ed;
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  min-height: 0;
  overflow: hidden;
}

.cart-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 20px;
  border-bottom: 1px solid #e4e7ed;
  flex-shrink: 0;

  .cart-title {
    font-size: 16px;
    font-weight: 600;
    color: #303133;
  }

  .clear-btn {
    color: #909399;
    cursor: pointer;

    &:hover {
      color: #F56C6C;
    }
  }
}

.cart-empty {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: #909399;

  span {
    font-size: 14px;
  }
}

.cart-items {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 12px;

  &::-webkit-scrollbar {
    width: 6px;
  }

  &::-webkit-scrollbar-track {
    background: transparent;
  }

  &::-webkit-scrollbar-thumb {
    background: #dcdfe6;
    border-radius: 3px;
  }

  .cart-item {
    display: flex;
    align-items: flex-start;
    gap: 10px;
    padding: 10px;
    background: #f5f7fa;
    border-radius: 10px;
    margin-bottom: 8px;
    position: relative;

    &:hover {
      background: #ecf5ff;
    }

    .item-img {
      width: 48px;
      height: 48px;
      border-radius: 8px;
      overflow: hidden;
      flex-shrink: 0;
      background: #e4e7ed;

      img {
        width: 100%;
        height: 100%;
        object-fit: cover;
      }

      .img-placeholder {
        width: 100%;
        height: 100%;
        display: flex;
        align-items: center;
        justify-content: center;
        color: #c0c4cc;
      }
    }

    .item-detail {
      flex: 1;
      min-width: 0;

      .item-name {
        font-size: 13px;
        font-weight: 500;
        color: #303133;
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
        margin-bottom: 4px;

        .item-full-name {
          font-size: 11px;
          color: #909399;
          margin-left: 4px;
        }
      }

      .item-sku-row {
        display: flex;
        gap: 6px;
        font-size: 11px;
        color: #606266;
        margin-bottom: 2px;

        .item-sku-code {
          color: #909399;
        }
      }

      .item-meta-row {
        display: flex;
        gap: 8px;
        font-size: 11px;
        color: #909399;
        margin-bottom: 2px;
      }

      .item-price {
        font-size: 14px;
        font-weight: 600;
        color: #B4471D;
      }
      .item-weight {
        font-size: 12px;
        font-weight: 400;
        color: #606266;
      }
    }

    .item-qty {
      display: flex;
      align-items: center;
      gap: 6px;
      margin-top: 12px;

      :deep(.el-button) {
        width: 24px;
        height: 24px;
        padding: 0;
        background: #ffffff;
        border: 1px solid #e4e7ed;
        color: #606266;

        &:hover:not(:disabled) {
          background: #ecf5ff;
          border-color: #B4471D;
          color: #B4471D;
        }

        &:disabled {
          background: #f5f7fa;
          color: #c0c4cc;
        }
      }

      .qty-num {
        min-width: 24px;
        text-align: center;
        font-size: 14px;
        font-weight: 600;
        color: #303133;
      }
    }

    .remove-btn {
      position: absolute;
      top: 4px;
      right: 4px;
      color: #c0c4cc;
      cursor: pointer;
      opacity: 0;
      transition: opacity 0.2s;

      &:hover {
        color: #F56C6C;
      }
    }

    &:hover .remove-btn {
      opacity: 1;
    }
  }
}

.cart-summary {
  padding: 14px 20px;
  background: #ffffff;
  border-top: 1px solid #e4e7ed;
  flex-shrink: 0;

  .sum-row {
    display: flex;
    justify-content: space-between;
    font-size: 13px;
    color: #909399;
    margin-bottom: 6px;
    white-space: nowrap;

    &.total {
      padding-top: 10px;
      margin-top: 6px;
      border-top: 1px solid #e4e7ed;
      font-size: 14px;
      font-weight: 500;
      color: #303133;

      .total-amount {
        font-size: 22px;
        font-weight: 700;
        color: #B4471D;
      }
    }
  }
}

.cart-footer {
  display: flex;
  gap: 10px;
  padding: 12px 20px 20px;
  background: #ffffff;
  flex-shrink: 0;

  :deep(.el-button) {
    flex: 1;
    height: 44px;
    font-size: 14px;
    font-weight: 600;
    border-radius: 10px;
  }

  .hold-btn {
    background: #ffffff;
    border: 1px solid #dcdfe6;
    color: #606266;

    &:hover:not(:disabled) {
      border-color: #909399;
      color: #303133;
    }

    &:disabled {
      opacity: 0.5;
      cursor: not-allowed;
    }
  }

  .checkout-btn {
    background: #B4471D;
    border: none;

    &:hover:not(:disabled) {
      background: #C55A2A;
    }

    &:disabled {
      background: #dcdfe6;
    }
  }
}

.sku-dialog, .batch-dialog {
  :deep(.el-dialog) {
    border-radius: 16px;
    background: #ffffff;
  }
}

.sku-dialog {
  .sku-dialog-body {
    .product-preview {
      display: flex;
      gap: 16px;
      padding: 16px;
      background: #f5f7fa;
      border-radius: 12px;
      margin-bottom: 20px;

      img {
        width: 80px;
        height: 80px;
        object-fit: cover;
        border-radius: 8px;
      }

      .preview-info {
        flex: 1;

        h3 {
          font-size: 16px;
          font-weight: 600;
          color: #303133;
          margin: 0 0 8px 0;
        }

        .preview-meta {
          font-size: 13px;
          color: #606266;

          span {
            margin-right: 16px;
          }
        }
      }
    }

    .sku-list {
      max-height: 350px;
      overflow-y: auto;

      &::-webkit-scrollbar {
        width: 6px;
      }

      .sku-item {
        display: flex;
        justify-content: space-between;
        align-items: center;
        padding: 14px 16px;
        border: 2px solid #e4e7ed;
        border-radius: 10px;
        margin-bottom: 10px;
        cursor: pointer;
        transition: all 0.2s;

        &:hover:not(.no-stock) {
          border-color: #dcdfe6;
        }

        &.active {
          border-color: #B4471D;
          background: rgba(180, 71, 29, 0.05);
        }

        &.no-stock {
          opacity: 0.5;
          cursor: not-allowed;
        }

        .sku-info {
          flex: 1;

          .sku-name {
            font-size: 14px;
            font-weight: 500;
            color: #303133;
            margin-bottom: 6px;
          }

          .sku-meta {
            font-size: 12px;
            color: #909399;
            margin-bottom: 6px;

            span {
              margin-right: 12px;
            }
          }

          .sku-stock-info {
            display: flex;
            align-items: center;
            gap: 12px;
            font-size: 12px;

            .stock-item {
              display: flex;
              align-items: center;
              gap: 4px;
              color: #67c23a;

              .el-icon {
                font-size: 14px;
              }
            }

            .batch-indicator {
              padding: 2px 8px;
              background: #ecf5ff;
              color: #409eff;
              border-radius: 10px;
              font-size: 11px;
            }
          }
        }

        .sku-price {
          font-size: 18px;
          font-weight: 600;
          color: #B4471D;
        }
      }
    }
  }
}

.batch-dialog {
  .batch-dialog-body {
    .batch-product-info {
      padding: 12px 16px;
      background: #f5f7fa;
      border-radius: 8px;
      margin-bottom: 16px;

      .batch-product-name {
        font-size: 14px;
        font-weight: 600;
        color: #303133;
      }

      .batch-product-sku {
        font-size: 13px;
        color: #606266;
      }
    }

    .batch-list {
      max-height: 350px;
      overflow-y: auto;

      &::-webkit-scrollbar {
        width: 6px;
      }

      .batch-item {
        display: flex;
        justify-content: space-between;
        align-items: center;
        padding: 12px 16px;
        border: 2px solid #e4e7ed;
        border-radius: 10px;
        margin-bottom: 10px;
        cursor: pointer;
        transition: all 0.2s;

        &:hover:not(.no-stock) {
          border-color: #dcdfe6;
        }

        &.active {
          border-color: #B4471D;
          background: rgba(180, 71, 29, 0.05);
        }

        &.no-stock {
          opacity: 0.5;
          cursor: not-allowed;
        }

        .batch-info {
          .batch-barcode {
            display: flex;
            align-items: center;
            gap: 8px;
            font-size: 15px;
            font-weight: 600;
            color: #303133;
            margin-bottom: 6px;

            .el-icon {
              color: #909399;
            }
          }

          .batch-details {
            display: flex;
            gap: 16px;
            font-size: 12px;
            color: #606266;
          }
        }

        .batch-select {
          flex-shrink: 0;
        }
      }
    }
  }
}

.payment-dialog {
  :deep(.el-dialog) {
    background: #ffffff;
    border-radius: 16px;

    .el-dialog__header {
      border-bottom: 1px solid #e4e7ed;
      padding: 16px 24px;

      .el-dialog__title {
        color: #303133;
      }

      .el-dialog__headerbtn .el-dialog__close {
        color: #909399;

        &:hover {
          color: #303133;
        }
      }
    }

    .el-dialog__body {
      padding: 24px;
    }

    .el-dialog__footer {
      border-top: 1px solid #e4e7ed;
      padding: 16px 24px;
    }
  }

  .dialog-body {
    .amount-display {
      text-align: center;
      padding: 20px;
      background: #f5f7fa;
      border-radius: 12px;
      margin-bottom: 24px;

      .label {
        display: block;
        font-size: 13px;
        color: #909399;
        margin-bottom: 8px;
      }

      .amount {
        font-size: 36px;
        font-weight: 700;
        color: #B4471D;
      }
    }

    .pay-methods {
      display: grid;
      grid-template-columns: repeat(2, 1fr);
      gap: 12px;

      .pay-item {
        display: flex;
        align-items: center;
        gap: 12px;
        padding: 16px;
        background: #f5f7fa;
        border: 2px solid transparent;
        border-radius: 12px;
        cursor: pointer;
        color: #606266;
        transition: all 0.2s;

        &:hover {
          border-color: #dcdfe6;
          color: #303133;
        }

        &.active {
          border-color: #B4471D;
          background: rgba(180, 71, 29, 0.05);
          color: #303133;
        }

        .el-icon {
          color: #B4471D;
        }

        span {
          font-size: 14px;
          font-weight: 500;
        }
      }
    }

    .member-section {
      margin-top: 20px;
      padding-top: 16px;
      border-top: 1px solid #ebeef5;

      .member-title {
        font-size: 14px;
        font-weight: 600;
        color: #303133;
        margin-bottom: 10px;
      }

      .member-card {
        margin-top: 10px;
        padding: 12px 14px;
        background: #f5f7fa;
        border-radius: 10px;

        .member-row {
          display: flex;
          align-items: center;
          justify-content: space-between;

          & + .member-row {
            margin-top: 8px;
          }
        }

        .member-name {
          font-size: 14px;
          font-weight: 600;
          color: #303133;
        }

        .member-phone {
          font-size: 12px;
          color: #909399;
        }

        .member-stats {
          font-size: 12px;
          color: #606266;

          b {
            color: #B4471D;
            font-size: 14px;
          }
        }

        .earn-points {
          color: #67C23A;
          font-weight: 600;
        }
      }

      .member-tip {
        margin-top: 8px;
        font-size: 12px;
        color: #E6A23C;
      }
    }
  }
}

.success-dialog {
  :deep(.el-dialog) {
    background: #ffffff;
    border-radius: 16px;
  }

  .success-body {
    text-align: center;
    padding: 20px 0;

    h3 {
      font-size: 20px;
      font-weight: 600;
      color: #303133;
      margin: 16px 0 20px;
    }

    .order-info {
      background: #f5f7fa;
      border-radius: 12px;
      padding: 16px 20px;
      text-align: left;

      .info-row {
        display: flex;
        justify-content: space-between;
        margin-bottom: 8px;
        font-size: 14px;

        &:last-child {
          margin-bottom: 0;
        }

        span:first-child {
          color: #909399;
        }

        .amount {
          font-weight: 600;
          color: #B4471D;
        }
      }
    }
  }

  :deep(.el-button.full-btn) {
    width: 100%;
    background: #B4471D;
    border: none;
    height: 44px;

    &:hover {
      background: #C55A2A;
    }
  }

  .success-footer {
    display: flex;
    gap: 12px;
    width: 100%;

    :deep(.el-button.full-btn) {
      flex: 1;
      width: auto;
    }
  }
}

:deep(.el-message-box) {
  background: #ffffff;

  .el-message-box__title {
    color: #303133;
  }

  .el-message-box__message {
    color: #606266;
  }
}
</style>
