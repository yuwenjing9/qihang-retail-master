package cn.qihangerp.model.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 扫码解析出的商品信息（POS 收银 / 扫码出入库 / 称重价签共用）
 */
@Data
public class PosScanGoodsVo {
    private Long goodsId;
    private Long skuId;
    private String goodsName;
    private String skuName;
    private String skuCode;
    /** 匹配到的条码 */
    private String barCode;
    /** 零售价（称重商品为每 kg 单价） */
    private BigDecimal retailPrice;
    /** 是否称重商品：0/1 */
    private Integer isWeighted;
    /** 可用库存 */
    private Integer availableQuantity;
    /** 从含重量 EAN-13 条码解析出的重量(kg)，非含重条码为 null */
    private BigDecimal weightKg;
    /** 按重量计算的金额（非称重商品为 null） */
    private BigDecimal amount;
}
