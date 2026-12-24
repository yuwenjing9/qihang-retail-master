package cn.qihangerp.model.vo;

import lombok.Data;

import java.util.List;

/**
 * AI 识别 / 相似商品匹配结果
 */
@Data
public class PosAiMatchVo {
    /** 匹配引擎：local-smart-match / ai-vision */
    private String engine;
    /** 提示信息 */
    private String message;
    /** 实际使用的匹配关键词 */
    private String keyword;
    /** 候选商品列表（按匹配度降序） */
    private List<PosAiCandidateVo> candidates;
}
