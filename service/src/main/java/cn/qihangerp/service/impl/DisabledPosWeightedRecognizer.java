package cn.qihangerp.service.impl;

import cn.qihangerp.model.vo.PosAiWeightedVo;
import cn.qihangerp.service.PosWeightedRecognizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 默认实现：尚未配置视觉识别模型时返回明确提示，保持前端调用链路可用。
 */
@Service
public class DisabledPosWeightedRecognizer implements PosWeightedRecognizer {

    @Value("${ai.weighted.enabled:false}")
    private boolean enabled;

    @Override
    public PosAiWeightedVo recognize(String imageBase64) {
        PosAiWeightedVo vo = new PosAiWeightedVo();
        vo.setEnabled(false);
        vo.setMessage(enabled
                ? "AI 视觉识别实现尚未接入，请配置多模态模型后启用"
                : "AI 称重识别未开启（ai.weighted.enabled=false），请先放秤并扫码");
        return vo;
    }
}
