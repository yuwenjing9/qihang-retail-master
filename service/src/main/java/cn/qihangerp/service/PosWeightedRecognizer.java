package cn.qihangerp.service;

import cn.qihangerp.model.vo.PosAiWeightedVo;

/**
 * AI 识别称重商品扩展点。
 * <p>
 * 当前默认实现未接入视觉模型；后续接入多模态模型时，只需新增一个实现并
 * 通过 {@code ai.weighted.enabled=true} 启用，无需改动前端或 Controller。
 */
public interface PosWeightedRecognizer {

    /**
     * 根据摄像头拍摄的商品图片识别可能是哪一种称重商品。
     *
     * @param imageBase64 不含 data URL 前缀的 base64 图片
     */
    PosAiWeightedVo recognize(String imageBase64);
}
