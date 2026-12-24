package cn.qihangerp.model.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * AI 识别 / 相似商品匹配候选（基于入库过的商品）
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PosAiCandidateVo extends GoodsSpecListVo {
    /** 可用库存 */
    private Integer availableQuantity;
    /** 匹配得分 0~100 */
    private Integer matchScore;
    /** 匹配原因说明 */
    private String matchReason;
}
