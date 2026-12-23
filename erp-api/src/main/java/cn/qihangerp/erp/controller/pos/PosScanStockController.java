package cn.qihangerp.erp.controller.pos;

import cn.qihangerp.common.AjaxResult;
import cn.qihangerp.common.utils.WeightedBarcode;
import cn.qihangerp.model.request.PosScanStockRequest;
import cn.qihangerp.model.vo.PosAiWeightedVo;
import cn.qihangerp.model.vo.PosScanGoodsVo;
import cn.qihangerp.security.common.BaseController;
import cn.qihangerp.service.PosScanStockService;
import cn.qihangerp.service.PosWeightedRecognizer;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/**
 * POS 扫码出入库、称重条码与 AI 识别扩展点
 */
@AllArgsConstructor
@RestController
@RequestMapping("/pos-api")
public class PosScanStockController extends BaseController {

    private final PosScanStockService scanStockService;
    private final PosWeightedRecognizer weightedRecognizer;

    /** 按条码解析商品（含重 EAN-13 自动解析重量和金额） */
    @GetMapping("/scan/goods")
    public AjaxResult resolveBarcode(@RequestParam String barcode) {
        try {
            return success(scanStockService.resolveBarcode(barcode));
        } catch (IllegalArgumentException e) {
            return AjaxResult.error(e.getMessage());
        }
    }

    /** 扫码枪快速入库 */
    @PostMapping("/scan/in")
    public AjaxResult scanIn(@RequestBody PosScanStockRequest request) {
        try {
            return success(scanStockService.scanIn(request));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return AjaxResult.error(e.getMessage());
        }
    }

    /** 扫码枪快速出库 */
    @PostMapping("/scan/out")
    public AjaxResult scanOut(@RequestBody PosScanStockRequest request) {
        try {
            return success(scanStockService.scanOut(request));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return AjaxResult.error(e.getMessage());
        }
    }

    /** 生成含重量的 EAN-13 条码，供称重价签打印使用 */
    @GetMapping("/scan/weighted-barcode")
    public AjaxResult weightedBarcode(@RequestParam String itemCode, @RequestParam BigDecimal weightKg) {
        String barcode = WeightedBarcode.format(itemCode, weightKg);
        if (barcode == null) return AjaxResult.error("商品码或重量不合法");
        return success(barcode);
    }

    /**
     * AI 识别称重商品（扩展点，当前未接入视觉模型时返回 enabled=false）
     */
    @PostMapping("/ai/weighted/recognize")
    public AjaxResult recognizeWeighted(@RequestBody AiRecognizeRequest request) {
        if (request == null || request.getImageBase64() == null || request.getImageBase64().isEmpty()) {
            return AjaxResult.error("请上传商品图片");
        }
        PosAiWeightedVo vo = weightedRecognizer.recognize(request.getImageBase64());
        return success(vo);
    }

    @lombok.Data
    public static class AiRecognizeRequest {
        /** 不含 data URL 前缀的 base64 图片 */
        private String imageBase64;
    }
}
