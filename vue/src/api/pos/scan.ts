import request from '@/utils/request'

export interface PosScanGoods {
  goodsId: number
  skuId: number
  goodsName: string
  skuName?: string
  skuCode?: string
  barCode: string
  retailPrice?: number
  isWeighted?: number
  availableQuantity?: number
  /** 含重量 EAN-13 条码解析出的重量(kg) */
  weightKg?: number
  /** 按重量计算的金额 */
  amount?: number
}

export interface PosAiWeightedResult {
  enabled: boolean
  message?: string
  confidence?: number
  candidates?: any[]
}

export function resolveScanGoods(barcode: string) {
  return request<any, PosScanGoods>({
    url: '/pos-api/scan/goods',
    method: 'get',
    params: { barcode }
  })
}

export function scanStockIn(data: { barcode: string; quantity?: number; weight?: number; remark?: string }) {
  return request<any, PosScanGoods>({
    url: '/pos-api/scan/in',
    method: 'post',
    data
  })
}

export function scanStockOut(data: { barcode: string; quantity?: number; weight?: number; remark?: string }) {
  return request<any, PosScanGoods>({
    url: '/pos-api/scan/out',
    method: 'post',
    data
  })
}

export function buildWeightedBarcode(itemCode: string, weightKg: number) {
  return request<any, string>({
    url: '/pos-api/scan/weighted-barcode',
    method: 'get',
    params: { itemCode, weightKg }
  })
}

export function recognizeWeightedGoods(imageBase64: string) {
  return request<any, PosAiWeightedResult>({
    url: '/pos-api/ai/weighted/recognize',
    method: 'post',
    data: { imageBase64 }
  })
}

export interface PosAiCandidate {
  skuId: string
  goodsId: number
  goodsName: string
  skuName?: string
  skuCode?: string
  barCode?: string
  retailPrice?: number
  isWeighted?: number
  availableQuantity?: number
  matchScore?: number
  matchReason?: string
  colorImage?: string
  categoryId?: number
  keywords?: string
}

export interface PosAiMatchResult {
  engine: string
  message?: string
  keyword?: string
  candidates: PosAiCandidate[]
}

export interface PosCategory {
  id: number
  number: string
  name: string
  parentId: number
  remark?: string
  sort?: number
}

export function matchAiGoods(data: {
  keyword?: string
  imageBase64?: string
  limit?: number
  categoryId?: number
}) {
  return request<any, PosAiMatchResult>({
    url: '/pos-api/ai/match-goods',
    method: 'post',
    data
  })
}

export function listPosCategories() {
  return request<any, PosCategory[]>({
    url: '/pos-api/goods/categories',
    method: 'get'
  })
}
