package cn.qihangerp.service;

import cn.qihangerp.model.request.PosScanStockRequest;
import cn.qihangerp.model.vo.PosScanGoodsVo;

/**
 * POS 扫码枪出入库与条码解析服务
 */
public interface PosScanStockService {

    /**
     * 根据条码解析商品（支持 SKU 条码、商品条码、一物一码批次条码、含重量 EAN-13 条码）
     */
    PosScanGoodsVo resolveBarcode(String barcode);

    /**
     * 扫码入库：增加 SKU 库存，并维护一物一码批次条码
     */
    PosScanGoodsVo scanIn(PosScanStockRequest request);

    /**
     * 扫码出库：按批次/条码扣减库存
     */
    PosScanGoodsVo scanOut(PosScanStockRequest request);
}
