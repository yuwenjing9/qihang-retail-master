<template>
  <div class="app-container">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="108px" inline>
      <el-row>
        <el-form-item label="商品分类">
          <div class="category-cascade">
            <el-select v-model="selectedParentId" filterable clearable placeholder="选择大类（必填，如 08 水果）" style="width:210px" @change="onParentCategoryChange">
              <el-option v-for="cat in topCategories" :key="cat.id" :label="`${cat.number} ${cat.name}`" :value="cat.id" />
            </el-select>
            <el-select v-model="selectedMidId" filterable clearable placeholder="选择中类（可选，不选则归入大类）" style="width:240px" :disabled="!selectedParentId" @change="categoryChange">
              <el-option v-for="cat in midCategories" :key="cat.id" :label="`${cat.number} ${cat.name}`" :value="cat.id" />
            </el-select>
          </div>
        </el-form-item>
        <el-form-item label="品牌" prop="brandId">
          <el-select v-model="form.brandId" filterable placeholder="请选择品牌">
            <el-option label="无" value="0"></el-option>
            <el-option v-for="item in brandList" :key="item.id" :label="item.name" :value="item.id">
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="供应商" prop="supplierId">
          <el-select v-model="form.supplierId" filterable placeholder="请选择供应商">
            <el-option v-for="item in supplierList" :key="item.id" :label="item.name" :value="item.id">
            </el-option>
          </el-select>
        </el-form-item>
      </el-row>

      <el-row>
        <el-form-item label="商品图片" prop="image">
          <image-upload v-model="form.image" :limit="1"/>
        </el-form-item>
      </el-row>

      <el-row>
        <el-form-item label="计价方式" prop="priceType">
          <el-select v-model="form.priceType" placeholder="请选择计价方式">
            <el-option label="一口价" value="0"></el-option>
            <el-option label="称重" value="1"></el-option>
            <el-option label="计件" value="2"></el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="库存模式" prop="inventoryMode">
          <el-select v-model="form.inventoryMode" placeholder="请选择库存模式">
            <el-option label="传统SKU模式" value="0"></el-option>
            <el-option label="一物一码模式" value="1"></el-option>
          </el-select>
        </el-form-item>
      </el-row>

      <el-row>
        <el-form-item label="商品名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入商品名称" style="width:680px"/>
        </el-form-item>
      </el-row>

      <el-row>
        <el-form-item label="关键词标签" prop="keywords">
          <div class="keyword-tags">
            <el-tag
              v-for="(tag, idx) in form.keywords"
              :key="tag"
              closable
              size="small"
              type="warning"
              effect="plain"
              @close="removeKeyword(idx)"
            >{{ tag }}</el-tag>
            <el-input
              v-model="keywordInput"
              size="small"
              class="keyword-input"
              placeholder="输入关键词后按 Enter 或 Tab 生成标签"
              @keyup.enter.prevent="addKeyword"
              @keydown.tab.prevent="addKeyword"
              @blur="addKeyword"
            />
          </div>
        </el-form-item>
      </el-row>

      <el-row>
        <el-form-item label="商品编号" prop="number">
          <el-input v-model="form.number" placeholder="请输入商品编号" style="width:220px"/>
          <el-button size="small" @click="generateGoodsNum">生成商品编码</el-button>
        </el-form-item>
      </el-row>

      <el-row>
        <el-form-item label="有效期(天)" prop="period">
          <el-input v-model.number="form.period" placeholder="请输入有效期(天)" style="width:220px"/>
        </el-form-item>
        <el-form-item label="过期时间">
          <el-date-picker
            v-model="form.expireTime"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选填，固定到期日"
            style="width:220px"
          />
        </el-form-item>
      </el-row>

      <el-row>
        <el-form-item label="商品描述" prop="remark">
          <el-input v-model="form.remark" type="textarea" placeholder="商品描述" style="width:680px"/>
        </el-form-item>
      </el-row>

      <div class="spec-section">
        <div class="spec-section-header">
          <span class="spec-section-title">规格编码 / 条形码 / 价格</span>
          <el-button size="small" @click="addSpecRow">+ 添加一行规格</el-button>
        </div>
        <el-table :data="form.specList" class="spec-table">
          <el-table-column label="规格编码" prop="specNum">
            <template #default="scope">
              <el-input v-model="scope.row.specNum" placeholder="规格编码" />
            </template>
          </el-table-column>
          <el-table-column label="条形码" prop="barCode">
            <template #default="scope">
              <el-input v-model="scope.row.barCode" placeholder="条形码" />
            </template>
          </el-table-column>
          <el-table-column label="外部SkuId" prop="outerErpSkuId">
            <template #default="scope">
              <el-input v-model="scope.row.outerErpSkuId" placeholder="外部SkuId" />
            </template>
          </el-table-column>
          <el-table-column label="单位" prop="unit">
            <template #default="scope">
              <el-input v-model="scope.row.unit" placeholder="单位" />
            </template>
          </el-table-column>
          <el-table-column label="数量" prop="quantity">
            <template #default="scope">
              <el-input-number
                v-model="scope.row.quantity"
                :min="0"
                :max="999999"
                :step="1"
                :controls="false"
                size="small"
                style="width: 100%"
              />
            </template>
          </el-table-column>
          <el-table-column label="采购价" prop="purPrice">
            <template #default="scope">
              <el-input v-model="scope.row.purPrice" placeholder="采购价" @input="handlePurPriceInput(scope.row)" />
            </template>
          </el-table-column>
          <el-table-column :label="form.priceType == '1' ? '零售价(元/kg)' : '零售价'" prop="retailPrice">
            <template #default="scope">
              <el-input v-model="scope.row.retailPrice" :placeholder="form.priceType == '1' ? '元/kg' : '零售价'" @input="handleRetailPriceInput(scope.row)" />
            </template>
          </el-table-column>
          <el-table-column label="操作" align="center">
            <template #default="scope">
              <el-button v-if="scope.$index > 0" link type="danger" @click="removeSpecRow(scope.$index)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-form>

    <div class="dialog-footer">
      <el-button type="primary" size="large" class="submit-btn" @click="submitForm">{{ isEdit ? '保存修改' : '添加商品' }}</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance } from 'element-plus'
import ImageUpload from '@/components/ImageUpload/index.vue'
import { listCategory } from '@/api/goods/category'
import { listBrand } from '@/api/goods/brand'
import { addGoods, getGoods, listGoods, updateGoods, searchSku, updateGoodsSku, generateGoodsNumber } from '@/api/goods/goods'
import { listSupplier } from '@/api/goods/supplier'
import { useTagsViewStore } from '@/store/modules/tagsView'
import { limitDecimalLength, stringToNumber } from '@/utils/numberInput'

const router = useRouter()
const route = useRoute()
const tagsViewStore = useTagsViewStore()

const editingId = computed(() => route.query.id ? String(route.query.id) : '')
const isEdit = computed(() => !!editingId.value)

const formRef = ref<FormInstance>()

const categoryRows = ref<any[]>([])
const selectedParentId = ref<any>(undefined)
const selectedMidId = ref<any>(undefined)
const keywordInput = ref('')
const topCategories = computed(() =>
  categoryRows.value.filter(c => Number(c.parentId) === 0).sort((a, b) => String(a.number).localeCompare(String(b.number)))
)
const midCategories = computed(() =>
  categoryRows.value.filter(c => Number(c.parentId) === Number(selectedParentId.value)).sort((a, b) => String(a.number).localeCompare(String(b.number)))
)

function createSpecRow() {
  const seq = form.specList.length + 1
  return {
    colorId: 0,
    colorValue: '',
    sizeId: 0,
    sizeValue: '',
    styleId: 0,
    styleValue: '',
    purPrice: null as any,
    retailPrice: null as any,
    specNum: form.number ? `${form.number}-${String(seq).padStart(3, '0')}` : '',
    outerErpSkuId: '',
    barCode: '',
    unit: '',
    quantity: 1,
    weight1: 0.0,
    weight2: 0.0,
    weight3: 0.0
  }
}

const form = reactive({
  id: undefined as any,
  status: undefined as any,
  isWeighted: undefined as any,
  shelfDateType: undefined as any,
  categoryId: undefined as any,
  keywords: [] as string[],
  brandId: undefined as any,
  supplierId: undefined as any,
  shipType: '10',
  image: undefined as any,
  name: undefined as any,
  number: '',
  outerErpGoodsId: '',
  unitName: '',
  priceType: '0',
  inventoryMode: '0',
  purPrice: 0.0,
  retailPrice: 0.0,
  period: null as any,
  expireTime: undefined as any,
  province: undefined as any,
  city: undefined as any,
  town: undefined as any,
  colorImages: {} as Record<string, string>,
  specList: [] as any[],
  provinces: [] as any[],
  remark: undefined as any
})

const supplierList = ref<any[]>([])
const brandList = ref<any[]>([])

const rules = {
  priceType: [{ required: true, message: '请选择计价方式' }],
  inventoryMode: [{ required: true, message: '请选择库存模式' }],
  name: [{ required: true, message: '商品名不能为空' }],
  number: [{ required: true, message: '商品编码不能为空' }],
  purPrice: [{ required: true, message: '请填写预计采购价' }]
}

function getCategoryList() {
  return listCategory({}).then((response: any) => {
    categoryRows.value = response.rows || []
  })
}

function parseKeywords(raw: any): string[] {
  if (!raw) return []
  if (Array.isArray(raw)) return raw.map(String).filter(Boolean)
  if (typeof raw === 'string') {
    try {
      const parsed = JSON.parse(raw)
      if (Array.isArray(parsed)) return parsed.map(String).filter(Boolean)
    } catch {
      // 非 JSON 字符串时按常见分隔符拆分
    }
    return raw.split(/[,，;；|]/).map((s: string) => s.trim()).filter(Boolean)
  }
  return []
}

function addKeyword() {
  const value = keywordInput.value.trim().replace(/[,，;；|]+/g, '')
  if (!value) return
  if (!form.keywords.includes(value)) form.keywords.push(value)
  keywordInput.value = ''
}

function removeKeyword(index: number) {
  form.keywords.splice(index, 1)
}

function onParentCategoryChange(val: any) {
  // 二级分类可留空：默认归入所选大类，但不回填到中类下拉框（避免显示裸数字 ID）
  selectedMidId.value = undefined
  form.categoryId = val || undefined
}

function categoryChange(val: any) {
  selectedMidId.value = val || undefined
  if (!val) {
    form.categoryId = selectedParentId.value || undefined
    return
  }
  const node = categoryRows.value.find((item: any) => Number(item.id) === Number(val))
  if (node) form.categoryId = node.id
}

function generateGoodsNum() {
  if (!form.categoryId) {
    ElMessage.error('请选择分类')
    return
  }
  if (!form.name) {
    ElMessage.error('请填写商品名称')
    return
  }
  generateGoodsNumber(form).then((resp: any) => {
    form.number = resp.data
    if (form.specList.length > 0 && !form.specList[0].specNum) {
      form.specList[0].specNum = `${form.number}-001`
    }
  })
}

function addSpecRow() {
  form.specList.push(createSpecRow())
}

function removeSpecRow(index: number) {
  form.specList.splice(index, 1)
}

function loadGoods(id: string) {
  getGoods(id).then((goodsResp: any) => {
    const g = goodsResp.data || {}
    return Promise.all([
      Promise.resolve(g),
      searchSku({ goodsId: id }),
      listGoods({ goodsNum: g.goodsNum, pageNum: 1, pageSize: 1 }).catch(() => ({ rows: [] }))
    ])
  }).then(([g, skuResp, listResp]: any[]) => {
    const invMap = new Map<string, number>()
    const current = (listResp?.rows || []).find((row: any) => String(row.id) === String(g.id))
    for (const s of current?.skuList || []) {
      invMap.set(String(s.id), s.inventory?.availableQuantity ?? 0)
    }
    Object.assign(form, {
      id: g.id,
      status: g.status,
      isWeighted: g.isWeighted,
      shelfDateType: g.shelfDateType,
      name: g.name,
      number: g.goodsNum,
      categoryId: g.categoryId,
      brandId: g.brandId ?? undefined,
      supplierId: g.supplierId ?? undefined,
      image: g.image || undefined,
      priceType: String(g.priceType ?? 0),
      inventoryMode: String(g.inventoryMode ?? 0),
      period: g.period ?? null,
      expireTime: g.shelfDate ? String(g.shelfDate).slice(0, 10) : undefined,
      remark: g.remark,
      outerErpGoodsId: g.outerErpGoodsId,
      unitName: g.unitName,
      shipType: g.shipType ?? '10',
      purPrice: g.purPrice,
      retailPrice: g.retailPrice,
      keywords: parseKeywords(g.keywords)
    })

    const cat = categoryRows.value.find((item: any) => Number(item.id) === Number(g.categoryId))
    if (cat) {
      if (Number(cat.parentId) === 0) {
        selectedParentId.value = cat.id
        selectedMidId.value = undefined
      } else {
        selectedParentId.value = cat.parentId
        selectedMidId.value = cat.id
      }
    } else {
      selectedParentId.value = undefined
      selectedMidId.value = undefined
    }

    const rows: any[] = skuResp.rows || []
    form.specList = rows.length ? rows.map((s: any) => ({
      id: s.id,
      skuName: s.skuName,
      specNum: s.skuCode,
      barCode: s.barCode,
      outerErpSkuId: s.outerErpSkuId,
      unit: s.unit,
      quantity: invMap.has(String(s.id)) ? invMap.get(String(s.id)) : 0,
      purPrice: s.purPrice,
      retailPrice: s.retailPrice,
      priceType: s.priceType,
      inventoryMode: s.inventoryMode,
      colorId: s.colorId,
      colorValue: s.colorValue,
      sizeId: s.sizeId,
      sizeValue: s.sizeValue,
      styleId: s.styleId,
      styleValue: s.styleValue
    })) : [createSpecRow()]
  }).catch(() => {
    ElMessage.error('加载商品信息失败')
  })
}

function initPage() {
  const catReady = getCategoryList()
  if (isEdit.value) {
    catReady.then(() => loadGoods(editingId.value))
  } else {
    reset()
  }
}

function submitForm() {
  if (!selectedParentId.value) {
    ElMessage.error('请选择商品大类')
    return
  }
  formRef.value?.validate((valid: boolean) => {
    if (!valid) return
    if (!form.specList || form.specList.length === 0) {
      ElMessage.error('请添加商品规格')
      return
    }
    for (let i = 0; i < form.specList.length; i++) {
      const sp = form.specList[i]
      if (!sp.specNum) {
        ElMessage.error('商品规格编码不能为空')
        return
      }
      if (sp.purPrice == null) {
        ElMessage.error('请填写采购价')
        return
      }
      if (sp.retailPrice == null) {
        ElMessage.error(form.priceType == '1' ? '请填写零售价(元/kg)' : '请填写零售价')
        return
      }
      sp.purPrice = stringToNumber(sp.purPrice)
      sp.retailPrice = stringToNumber(sp.retailPrice)
    }

    form.province = form.provinces[0]
    form.city = form.provinces[1]
    form.town = form.provinces[2]

    if (isEdit.value) {
      const firstSpec = form.specList[0]
      const payload = {
        id: form.id,
        name: form.name,
        goodsNum: form.number,
        categoryId: form.categoryId,
        brandId: form.brandId ?? 0,
        supplierId: form.supplierId ?? 0,
        image: form.image || null,
        priceType: Number(form.priceType),
        inventoryMode: Number(form.inventoryMode),
        isWeighted: Number(form.priceType) === 1 ? 1 : 0,
        period: form.period,
        shelfDateType: form.expireTime ? 2 : 0,
        shelfDate: form.expireTime || null,
        keywords: JSON.stringify(form.keywords),
        skuList: form.specList.filter((sp: any) => sp.id).map((sp: any) => ({
          id: sp.id,
          quantity: Number(sp.quantity ?? 0)
        })),
        remark: form.remark,
        outerErpGoodsId: form.outerErpGoodsId || null,
        unitName: form.unitName || firstSpec?.unit || null,
        status: form.status ?? 1,
        barCode: firstSpec?.barCode || null,
        purPrice: firstSpec?.purPrice == null ? 0 : stringToNumber(firstSpec.purPrice),
        retailPrice: firstSpec?.retailPrice == null ? 0 : stringToNumber(firstSpec.retailPrice),
        shipType: form.shipType == null ? 10 : Number(form.shipType)
      }
      updateGoods(payload).then((response: any) => {
        if (response.code !== 200) {
          ElMessage.error(response.msg || '修改失败')
          return
        }
        const skuTasks = form.specList.filter((sp: any) => sp.id).map((sp: any) => updateGoodsSku({
          id: sp.id,
          goodsId: form.id,
          goodsName: form.name,
          goodsNum: form.number,
          skuCode: sp.specNum,
          barCode: sp.barCode,
          unit: sp.unit,
          outerErpSkuId: sp.outerErpSkuId || null,
          purPrice: stringToNumber(sp.purPrice),
          retailPrice: stringToNumber(sp.retailPrice),
          priceType: Number(form.priceType),
          inventoryMode: Number(form.inventoryMode),
          colorId: sp.colorId ?? 0,
          colorValue: sp.colorValue || '',
          sizeId: sp.sizeId ?? 0,
          sizeValue: sp.sizeValue || '',
          styleId: sp.styleId ?? 0,
          styleValue: sp.styleValue || ''
        }))
        return Promise.all(skuTasks).then(() => {
          ElMessage.success('商品修改成功')
          tagsViewStore.delView(route)
          router.push('/goods/goods_list')
        })
      }).catch(() => {
        ElMessage.error('修改失败')
      })
      return
    }

    addGoods(form).then((response: any) => {
      if (response.code === 200) {
        ElMessage.success('商品添加成功')
        reset()
        tagsViewStore.delView(route)
        router.push('/goods/goods_list')
      } else {
        ElMessage.error(response.msg)
      }
    })
  })
}

function reset() {
  Object.assign(form, {
    id: undefined,
    status: undefined,
    isWeighted: undefined,
    shelfDateType: undefined,
    categoryId: undefined,
    keywords: [],
    brandId: undefined,
    supplierId: undefined,
    shipType: '10',
    image: undefined,
    name: undefined,
    number: '',
    outerErpGoodsId: '',
    unitName: '',
    priceType: '0',
    inventoryMode: '0',
    purPrice: 0.0,
    retailPrice: 0.0,
    period: null,
    expireTime: undefined,
    province: undefined,
    city: undefined,
    town: undefined,
    colorImages: {},
    specList: [],
    provinces: [],
    remark: undefined
  })
  form.specList.push(createSpecRow())
  selectedParentId.value = undefined
  selectedMidId.value = undefined
  keywordInput.value = ''
  formRef.value?.resetFields()
}

function handlePurPriceInput(row: any) {
  row.purPrice = limitDecimalLength(row.purPrice)
}

function handleRetailPriceInput(row: any) {
  row.retailPrice = limitDecimalLength(row.retailPrice)
}

onMounted(() => {
  initPage()
  listSupplier({ pageNum: 1, pageSize: 100 }).then((resp: any) => {
    supplierList.value = resp.rows
  })
  listBrand({ pageNum: 1, pageSize: 100 }).then((resp: any) => {
    brandList.value = resp.rows
  })
})

watch(() => route.query.id, () => {
  initPage()
})
</script>

<style>
.category-cascade {
  display: flex;
  gap: 8px;
  align-items: center;
}
.keyword-tags {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  width: 680px;
  min-height: 32px;
  padding: 4px 8px;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
  background: #fff;
}
.keyword-input {
  width: 220px;
  flex: 1;
  min-width: 180px;
  border: none;
  box-shadow: none;
  :deep(.el-input__wrapper) {
    box-shadow: none;
    padding: 0;
  }
}
.spec-section {
  margin-left: 108px;
  margin-right: 24px;
  width: 900px;
  max-width: calc(100% - 132px);
  margin-bottom: 16px;
  overflow-x: auto;
}
.spec-section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.spec-section-title {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
}
.spec-table {
  width: 100%;
  min-width: 900px;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  :deep(.el-table__inner-wrapper::before) {
    display: none;
  }
}
.dialog-footer {
  margin: 100px 0 48px 400px;
  display: flex;
  justify-content: flex-start;
}
.submit-btn {
  min-width: 240px;
  height: 48px;
  font-size: 17px;
  font-weight: 600;
  letter-spacing: 2px;
  border-radius: 8px;
  background-color: #B4471D;
  border-color: #B4471D;
}
.submit-btn:hover, .submit-btn:focus {
  background-color: #C55A2A;
  border-color: #C55A2A;
}
</style>
