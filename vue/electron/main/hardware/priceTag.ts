/**
 * 称重价签打印（驱动 HTML / 串口 TSPL 双模式）
 *
 * 价签内容包含商品名、单价(元/kg)、重量(kg)、总价、生产/保质期与含重量条码。
 * 条码默认使用 Code39（数字与大写字母通用，扫码枪兼容性好）；
 * 若条码是 2 + 5位商品码 + 5位克重 + 校验位的 EAN-13，POS 扫码时可直接解析重量。
 */

import * as serial from './serial'
import DriverPrinter from './driverPrinter'
import type { PriceTagSettings } from '../config'

export interface PriceTagData {
  goodsName?: string
  skuName?: string
  /** 单价（元/kg） */
  unitPrice?: number
  /** 重量（kg） */
  weightKg?: number
  /** 总价（元），留空按 unitPrice * weightKg 计算 */
  totalPrice?: number
  /** 打印在价签上的条码 */
  barcode?: string
  shopName?: string
  /** 生产日期或包装日期 yyyy-MM-dd */
  produceDate?: string
  /** 保质期天数 */
  shelfLifeDays?: number
  /** 打印份数 */
  copies?: number
}

const CODE39: Record<string, string> = {
  '0': 'nnnwwnwnn', '1': 'wnnwnnnnw', '2': 'nnwwnnnnw', '3': 'wnwwnnnnn', '4': 'nnnwwnnnw',
  '5': 'wnnwwnnnn', '6': 'nnwwwnnnn', '7': 'nnnwnnwnw', '8': 'wnnwnnwnn', '9': 'nnwwnnwnn',
  A: 'wnnnnwnnw', B: 'nnwnnwnnw', C: 'wnwnnwnnn', D: 'nnnnwwnnw', E: 'wnnnwwnnn',
  F: 'nnwnwwnnn', G: 'nnnnnwwnw', H: 'wnnnnwwnn', I: 'nnwnnwwnn', J: 'nnnnwwwnn',
  K: 'wnnnnnnww', L: 'nnwnnnnww', M: 'wnwnnnnwn', N: 'nnnnwnnww', O: 'wnnnwnnwn',
  P: 'nnwnwnnwn', Q: 'nnnnnnwww', R: 'wnnnnnwwn', S: 'nnwnnnwwn', T: 'nnnnwnwwn',
  U: 'wwnnnnnnw', V: 'nwwnnnnnw', W: 'wwwnnnnnn', X: 'nwnnwnnnw', Y: 'wwnnwnnnn',
  Z: 'nwwnwnnnn', '-': 'nwnnnnwnw', '.': 'wwnnnnwnn', ' ': 'nwwnnnwnn', '$': 'nwnwnwnnn',
  '/': 'nwnwnnnwn', '+': 'nwnnnwnwn', '%': 'nnnwnwnwn', '*': 'nwnnwnwnn'
}

/** 生成 Code39 条码 SVG（不依赖第三方库，矢量打印更清晰） */
export function code39Svg(raw: string, height = 28): string {
  const text = ('*' + String(raw || '').toUpperCase().replace(/[^0-9A-Z\-. $/+%]/g, '') + '*')
  const narrow = 1
  const wide = 3
  let x = 0
  let bars = ''
  for (const ch of text) {
    const pattern = CODE39[ch]
    if (!pattern) continue
    for (let i = 0; i < pattern.length; i++) {
      const w = pattern[i] === 'w' ? wide : narrow
      // 偶数位为黑条，奇数位为白空
      if (i % 2 === 0) bars += `<rect x="${x}" y="0" width="${w}" height="${height}" fill="#000"/>`
      x += w
    }
    x += narrow // 字符间隔
  }
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${x}" height="${height}" viewBox="0 0 ${x} ${height}">${bars}</svg>`
}

function esc(s: unknown): string {
  return String(s ?? '')
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
}

function fmtMoney(v: number | undefined): string {
  return v == null ? '' : Number(v).toFixed(2)
}

function fmtWeight(v: number | undefined): string {
  return v == null ? '' : Number(v).toFixed(3)
}

/** 组装价签 HTML（用于 Windows 打印驱动） */
export function buildPriceTagHtml(data: PriceTagData, settings: Partial<PriceTagSettings> = {}): string {
  const widthMm = Number(settings.widthMm) || 50
  const heightMm = Number(settings.heightMm) || 30
  const w = widthMm - 4
  const h = heightMm - 4
  const unitPrice = data.unitPrice
  const weightKg = data.weightKg
  const totalPrice = data.totalPrice != null
    ? data.totalPrice
    : (unitPrice != null && weightKg != null ? unitPrice * weightKg : undefined)
  const barcode = data.barcode || ''
  const svg = barcode ? code39Svg(barcode, 24) : ''
  const dateLine = data.produceDate
    ? `生产日期：${esc(data.produceDate)}${data.shelfLifeDays ? `  保质期：${data.shelfLifeDays}天` : ''}`
    : ''

  return `<!doctype html><html><head><meta charset="utf-8">
<style>
  @page { size: ${widthMm}mm ${heightMm}mm; margin: 0; }
  * { box-sizing: border-box; }
  html, body { margin: 0; padding: 0; width: ${w}mm; height: ${h}mm; overflow: hidden;
    font-family: "Microsoft YaHei", Arial, sans-serif; color: #000; background: #fff; }
  .tag { width: 100%; height: 100%; padding: 1mm 1.5mm; display: flex; flex-direction: column; justify-content: space-between; }
  .shop { font-size: 7pt; font-weight: 600; text-align: center; line-height: 1.1; white-space: nowrap; overflow: hidden; }
  .name { font-size: 9pt; font-weight: 700; line-height: 1.15; white-space: nowrap; overflow: hidden; }
  .sku { font-size: 6.5pt; line-height: 1.1; white-space: nowrap; overflow: hidden; }
  .prices { display: flex; align-items: baseline; justify-content: space-between; }
  .total { font-size: 17pt; font-weight: 800; line-height: 1; }
  .unit { font-size: 7.5pt; white-space: nowrap; }
  .meta { font-size: 6.5pt; line-height: 1.1; white-space: nowrap; overflow: hidden; }
  .barcode { display: flex; justify-content: center; align-items: flex-end; height: 7.5mm; }
  .barcode svg { width: 100%; height: 7mm; }
  .barcode-text { font-size: 6pt; letter-spacing: 0.4px; text-align: center; }
</style></head><body><div class="tag">
  <div>
    <div class="shop">${esc(data.shopName || '邻里鲜仓')}</div>
    <div class="name">${esc(data.goodsName || '称重商品')}</div>
    ${data.skuName ? `<div class="sku">${esc(data.skuName)}</div>` : ''}
  </div>
  <div class="prices">
    <div class="total">¥${fmtMoney(totalPrice)}</div>
    <div class="unit">${fmtMoney(unitPrice)} 元/kg<br>${fmtWeight(weightKg)} kg</div>
  </div>
  ${dateLine ? `<div class="meta">${dateLine}</div>` : ''}
  <div>
    <div class="barcode">${svg}</div>
    ${barcode ? `<div class="barcode-text">${esc(barcode)}</div>` : ''}
  </div>
</div></body></html>`
}

/** 组装 TSPL 标签机指令（串口直控） */
export function buildTspl(data: PriceTagData, settings: Partial<PriceTagSettings> = {}): string {
  const widthMm = Number(settings.widthMm) || 50
  const heightMm = Number(settings.heightMm) || 30
  const unitPrice = data.unitPrice
  const weightKg = data.weightKg
  const totalPrice = data.totalPrice != null
    ? data.totalPrice
    : (unitPrice != null && weightKg != null ? unitPrice * weightKg : 0)
  const barcode = (data.barcode || '').replace(/[^\x20-\x7E]/g, '')
  const lines = [
    `SIZE ${widthMm} mm, ${heightMm} mm`,
    'GAP 2 mm, 0 mm',
    'DIRECTION 1, 0',
    'CLS',
    `TEXT 16, 16, "3", 0, 1, 1, "${esc(data.goodsName || '称重商品')}"`,
    `TEXT 16, 56, "3", 0, 1, 1, "单价:${fmtMoney(unitPrice)}/kg  重量:${fmtWeight(weightKg)}kg"`,
    `TEXT 16, 92, "3", 0, 2, 2, "¥${fmtMoney(totalPrice)}"`
  ]
  if (data.produceDate) {
    lines.push(`TEXT 16, 152, "2", 0, 1, 1, "生产:${esc(data.produceDate)}${data.shelfLifeDays ? ' 保质:' + data.shelfLifeDays + '天' : ''}"`)
  }
  if (barcode) {
    lines.push(`BARCODE 16, 176, "39", 2, 1, 0, 2, 2, "${barcode}"`)
  }
  lines.push(`PRINT ${Math.max(1, Number(data.copies) || 1)}, 1`)
  return lines.join('\r\n') + '\r\n'
}

export class PriceTagPrinter {
  constructor(private config: Partial<PriceTagSettings> = {}) {}

  async print(data: PriceTagData): Promise<{ ok: boolean; reason?: string }> {
    if (this.config.enabled === false) return { ok: false, reason: '价签打印未启用' }
    const copies = Math.max(1, Number(data.copies) || Number(this.config.copies) || 1)
    const payload = { ...data, copies: 1 }

    if (this.config.mode === 'tspl') {
      if (!serial.isAvailable()) return { ok: false, reason: serial.unavailableReason() || 'serialport 不可用' }
      if (!this.config.path) return { ok: false, reason: '未配置标签机串口（priceTag.path）' }
      try {
        const command = buildTspl(payload, this.config)
        const buf = Buffer.from(command, 'latin1')
        for (let i = 0; i < copies; i++) {
          await serial.write(this.config.path, Number(this.config.baudRate) || 9600, buf)
        }
        return { ok: true }
      } catch (e) {
        return { ok: false, reason: (e as Error).message }
      }
    }

    const driver = new DriverPrinter({
      driverName: this.config.driverName,
      paperWidth: this.config.widthMm
    })
    const html = buildPriceTagHtml(payload, this.config)
    for (let i = 0; i < copies; i++) {
      const r = await driver.printHtml(html, {
        widthMm: this.config.widthMm,
        heightMm: this.config.heightMm,
        deviceName: this.config.driverName
      })
      if (!r.ok) return { ok: false, reason: r.reason }
    }
    return { ok: true }
  }
}

export default PriceTagPrinter
