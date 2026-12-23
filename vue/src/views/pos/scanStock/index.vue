<template>
  <div class="scan-stock-page">
    <div class="page-head">
      <div>
        <h2>扫码枪出入库</h2>
        <p>支持商品条码、一物一码批次条码、含重量 EAN-13 条码；扫码枪连续扫描自动提交</p>
      </div>
      <el-tag :type="desktop ? 'success' : 'info'">
        {{ desktop ? '桌面端扫码枪已就绪' : '浏览器模式：可用输入框回车模拟扫码' }}
      </el-tag>
    </div>

    <div class="card">
      <el-form :inline="true" label-width="90px">
        <el-form-item label="操作类型">
          <el-radio-group v-model="mode">
            <el-radio-button value="in">扫码入库</el-radio-button>
            <el-radio-button value="out">扫码出库</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="数量">
          <el-input-number v-model="quantity" :min="1" :max="9999" :step="1" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="remark" placeholder="可选" style="width: 180px" />
        </el-form-item>
      </el-form>

      <div class="scan-box">
        <el-input
          ref="barcodeInputRef"
          v-model="barcode"
          size="large"
          clearable
          placeholder="请用扫码枪扫描条码，或手动输入后按回车"
          @keyup.enter="handleManualScan"
        >
          <template #prefix><el-icon><Box /></el-icon></template>
          <template #append>
            <el-button :loading="submitting" @click="handleManualScan">{{ mode === 'in' ? '确认入库' : '确认出库' }}</el-button>
          </template>
        </el-input>
        <div class="scan-hint">
          连续扫码模式：每扫一次立即{{ mode === 'in' ? '增加' : '扣减' }}库存，无需点击按钮；
          称重条码（2 开头 13 位）会自动识别商品与重量。
        </div>
      </div>

      <el-alert v-if="lastResult" :title="lastResult.title" :type="lastResult.type" show-icon :closable="false" class="result-alert" />
    </div>

    <div class="card">
      <div class="card-header">
        <h3>本次扫码记录（{{ logs.length }}）</h3>
        <el-button link type="danger" @click="logs = []">清空</el-button>
      </div>
      <el-table :data="logs" size="small" border empty-text="暂无扫码记录">
        <el-table-column prop="time" label="时间" width="180" />
        <el-table-column label="类型" width="90">
          <template #default="{ row }">
            <el-tag :type="row.mode === 'in' ? 'success' : 'warning'" size="small">
              {{ row.mode === 'in' ? '入库' : '出库' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="goodsName" label="商品" min-width="150" />
        <el-table-column prop="barCode" label="条码" min-width="160" />
        <el-table-column prop="quantity" label="数量" width="80" />
        <el-table-column prop="weightKg" label="重量(kg)" width="100" />
        <el-table-column prop="availableQuantity" label="剩余库存" width="100" />
        <el-table-column prop="message" label="结果" min-width="180" />
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Box } from '@element-plus/icons-vue'
import { isElectron } from '@/api/hardware'
import { scanStockIn, scanStockOut, type PosScanGoods } from '@/api/pos/scan'
import { useBarcodeScanner } from '@/utils/barcodeScanner'

interface LogRow {
  time: string
  mode: 'in' | 'out'
  barcode: string
  barCode: string
  goodsName: string
  quantity: number
  weightKg?: string
  availableQuantity?: number
  message: string
}

const desktop = isElectron()
const mode = ref<'in' | 'out'>('in')
const quantity = ref(1)
const remark = ref('')
const barcode = ref('')
const submitting = ref(false)
const logs = ref<LogRow[]>([])
const lastResult = ref<{ title: string; type: 'success' | 'error' } | null>(null)
const barcodeInputRef = ref<InstanceType<typeof import('element-plus')['ElInput']> | null>(null)

function nowText() {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

async function handleScan(code: string) {
  const clean = String(code || '').trim()
  if (!clean || submitting.value) return
  submitting.value = true
  barcode.value = clean
  try {
    const payload = { barcode: clean, quantity: quantity.value, remark: remark.value || undefined }
    const goods: PosScanGoods = mode.value === 'in'
      ? await scanStockIn(payload)
      : await scanStockOut(payload)
    const action = mode.value === 'in' ? '入库' : '出库'
    const weightText = goods.weightKg != null ? `，识别重量 ${goods.weightKg}kg` : ''
    lastResult.value = {
      title: `${action}成功：${goods.goodsName}${goods.skuName ? ' ' + goods.skuName : ''} × ${quantity.value}${weightText}，剩余 ${goods.availableQuantity}`,
      type: 'success'
    }
    logs.value.unshift({
      time: nowText(),
      mode: mode.value,
      barcode: clean,
      barCode: clean,
      goodsName: goods.goodsName,
      quantity: quantity.value,
      weightKg: goods.weightKg != null ? String(goods.weightKg) : undefined,
      availableQuantity: goods.availableQuantity,
      message: '成功'
    })
    barcode.value = ''
    barcodeInputRef.value?.focus()
  } catch (e: any) {
    const msg = e?.message || e?.response?.data?.msg || '操作失败'
    lastResult.value = { title: msg, type: 'error' }
    logs.value.unshift({
      time: nowText(),
      mode: mode.value,
      barcode: clean,
      barCode: clean,
      goodsName: '-',
      quantity: quantity.value,
      message: msg
    })
    ElMessage.error(msg)
  } finally {
    submitting.value = false
  }
}

async function handleManualScan() {
  if (!barcode.value.trim()) return
  await handleScan(barcode.value)
}

useBarcodeScanner((code) => {
  if (barcode.value.trim() === code) return
  handleScan(code)
})
</script>

<style lang="scss" scoped>
.scan-stock-page {
  max-width: 1180px;
  margin: 0 auto;
}
.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
  h2 { margin: 0 0 4px; font-size: 20px; }
  p { margin: 0; color: #909399; font-size: 13px; }
}
.card {
  background: #fff;
  border-radius: 8px;
  padding: 20px;
  margin-bottom: 16px;
}
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  h3 { margin: 0; font-size: 16px; }
}
.scan-box {
  max-width: 720px;
  margin-top: 8px;
}
.scan-hint {
  margin-top: 8px;
  font-size: 12px;
  color: #909399;
}
.result-alert {
  margin-top: 16px;
  max-width: 720px;
}
</style>
