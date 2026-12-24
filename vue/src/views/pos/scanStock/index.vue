<template>
  <div class="scan-stock-page">
    <div class="page-head">
      <div class="head-main">
        <h2>扫码枪出入库</h2>
        <p>支持商品条码、一物一码批次条码、含重量 EAN-13 条码；扫码枪连续扫描自动提交</p>
      </div>
      <div class="head-status" :class="desktop ? 'ready' : 'browser'">
        <el-icon><CircleCheck v-if="desktop" /><Monitor v-else /></el-icon>
        <span>{{ desktop ? '桌面端扫码枪已就绪' : '浏览器模式：可用输入框回车模拟扫码' }}</span>
      </div>
    </div>

    <div class="card scan-card">
      <div class="mode-switch" role="tablist">
        <button
          type="button"
          class="mode-tab"
          :class="{ active: mode === 'in' }"
          @click="mode = 'in'"
        >
          <el-icon :size="18"><ArrowDown /></el-icon>
          <span>扫码入库</span>
        </button>
        <button
          type="button"
          class="mode-tab"
          :class="{ active: mode === 'out' }"
          @click="mode = 'out'"
        >
          <el-icon :size="18"><ArrowUp /></el-icon>
          <span>扫码出库</span>
        </button>
      </div>

      <div class="form-row">
        <div class="field">
          <label class="field-label">数量</label>
          <el-input-number v-model="quantity" :min="1" :max="9999" :step="1" class="field-control" />
        </div>
        <div class="field field-grow">
          <label class="field-label">备注</label>
          <el-input v-model="remark" placeholder="可选，记录本次出入库说明" class="field-control" clearable />
        </div>
      </div>

      <div class="scan-panel">
        <div class="scan-panel-head">
          <el-icon :size="18"><Box /></el-icon>
          <span>扫描条码</span>
        </div>
        <el-input
          ref="barcodeInputRef"
          v-model="barcode"
          size="large"
          clearable
          placeholder="请用扫码枪扫描条码，或手动输入后按回车"
          @keyup.enter="handleManualScan"
        >
          <template #append>
            <el-button type="primary" :loading="submitting" @click="handleManualScan">
              {{ mode === 'in' ? '确认入库' : '确认出库' }}
            </el-button>
          </template>
        </el-input>
        <div class="scan-hint">
          <el-icon><InfoFilled /></el-icon>
          <span>连续扫码模式：每扫一次立即{{ mode === 'in' ? '增加' : '扣减' }}库存，无需点击按钮；称重条码（2 开头 13 位）会自动识别商品与重量。</span>
        </div>
      </div>

      <el-alert v-if="lastResult" :title="lastResult.title" :type="lastResult.type" show-icon :closable="false" class="result-alert" />
    </div>

    <div class="card">
      <div class="card-header">
        <div class="card-title">
          <el-icon><Document /></el-icon>
          <h3>本次扫码记录</h3>
          <span class="count-badge">{{ logs.length }}</span>
        </div>
        <el-button link type="danger" :disabled="logs.length === 0" @click="logs = []">清空</el-button>
      </div>
      <el-table :data="logs" border empty-text="暂无扫码记录" :row-style="{ height: '52px' }" :header-cell-style="{ height: '48px' }">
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
import { ArrowDown, ArrowUp, Box, CircleCheck, Monitor, InfoFilled, Document } from '@element-plus/icons-vue'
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
  width: 100%;
  max-width: 1680px;
  margin: 0 auto;
}

.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 24px;

  .head-main {
    h2 {
      margin: 0 0 8px;
      font-size: 24px;
      font-weight: 600;
      color: #303133;
    }
    p {
      margin: 0;
      color: #909399;
      font-size: 14px;
    }
  }

  .head-status {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 6px 12px;
    border-radius: 20px;
    font-size: 12px;
    white-space: nowrap;

    &.ready {
      background: #f0f9eb;
      color: #67C23A;
    }
    &.browser {
      background: #f4f4f5;
      color: #909399;
    }
  }
}

.card {
  background: #fff;
  border-radius: 14px;
  padding: 32px;
  margin-bottom: 24px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.04);
}

.scan-card {
  padding: 32px 36px 36px;
}

.mode-switch {
  display: inline-flex;
  gap: 8px;
  padding: 6px;
  background: #f2f4f7;
  border-radius: 12px;
  margin-bottom: 28px;

  .mode-tab {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 8px;
    min-width: 152px;
    padding: 12px 24px;
    border: none;
    border-radius: 9px;
    background: transparent;
    color: #606266;
    font-size: 14px;
    font-weight: 500;
    cursor: pointer;
    transition: all 0.2s ease;

    &:hover {
      color: #B4471D;
    }

    &.active {
      background: #B4471D;
      color: #fff;
      font-weight: 600;
      box-shadow: 0 4px 12px rgba(180, 71, 29, 0.25);
    }
  }
}

.form-row {
  display: flex;
  align-items: flex-end;
  gap: 28px;
  margin-bottom: 28px;

  .field {
    display: flex;
    flex-direction: column;
    gap: 10px;

    &.field-grow {
      flex: 1;
      max-width: 520px;
    }
  }

  .field-label {
    font-size: 14px;
    font-weight: 500;
    color: #606266;
  }

  :deep(.el-input-number) {
    width: 200px;
  }
}

.scan-panel {
  padding: 24px 28px;
  background: #fafbfc;
  border: 1px solid #ebeef5;
  border-radius: 12px;

  .scan-panel-head {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 15px;
    font-weight: 600;
    color: #303133;
    margin-bottom: 14px;

    .el-icon {
      color: #B4471D;
    }
  }

  :deep(.el-input__wrapper) {
    box-shadow: 0 0 0 1px #dcdfe6 inset;
    &.is-focus {
      box-shadow: 0 0 0 2px #B4471D inset;
    }
  }

  :deep(.el-input-group__append) {
    background: #B4471D;
    border-color: #B4471D;
    .el-button {
      background: #B4471D;
      border: none;
      color: #fff;
      font-weight: 600;
      padding: 0 20px;
      &:hover {
        background: #C55A2A;
      }
    }
  }

  .scan-hint {
    display: flex;
    align-items: flex-start;
    gap: 6px;
    margin-top: 12px;
    font-size: 12px;
    line-height: 1.6;
    color: #909399;

    .el-icon {
      margin-top: 1px;
      flex-shrink: 0;
    }
  }
}

.result-alert {
  margin-top: 20px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;

  .card-title {
    display: flex;
    align-items: center;
    gap: 8px;

    .el-icon {
      color: #B4471D;
      font-size: 18px;
    }
    h3 {
      margin: 0;
      font-size: 16px;
      font-weight: 600;
      color: #303133;
    }
    .count-badge {
      padding: 1px 8px;
      border-radius: 10px;
      background: #f2f4f7;
      color: #606266;
      font-size: 12px;
    }
  }
}
</style>
