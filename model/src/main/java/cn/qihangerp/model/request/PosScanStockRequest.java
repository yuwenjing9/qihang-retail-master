package cn.qihangerp.model.request;

import lombok.Data;

import java.math.BigDecimal;

/**
 * POS 扫码枪出入库请求
 */
@Data
public class PosScanStockRequest {
    /** 扫码枪读取的条码（支持商品条码、批次条码、含重量 EAN-13 条码） */
    private String barcode;
    /** 出入库数量，计件商品为件数；称重商品默认 1 */
    private Integer quantity = 1;
    /** 称重商品实际重量(kg)，可选 */
    private BigDecimal weight;
    /** 备注 */
    private String remark;
}
