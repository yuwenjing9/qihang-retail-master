package cn.qihangerp.model.vo;

import lombok.Data;

import java.util.List;

/**
 * AI 识别称重商品结果（预留视觉识别接入契约）
 */
@Data
public class PosAiWeightedVo {
    /** 视觉识别能力是否已启用 */
    private boolean enabled;
    /** 提示信息（未启用时说明原因） */
    private String message;
    /** 识别置信度 0~1 */
    private Double confidence;
    /** 候选商品列表 */
    private List<GoodsSpecListVo> candidates;
}
