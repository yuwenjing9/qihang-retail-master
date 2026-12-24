package cn.qihangerp.service.impl;

import cn.qihangerp.common.utils.WeightedBarcode;
import cn.qihangerp.mapper.OGoodsCategoryMapper;
import cn.qihangerp.mapper.OGoodsInventoryBatchMapper;
import cn.qihangerp.mapper.OGoodsInventoryMapper;
import cn.qihangerp.mapper.OGoodsMapper;
import cn.qihangerp.model.entity.OGoods;
import cn.qihangerp.model.entity.OGoodsCategory;
import cn.qihangerp.model.entity.OGoodsInventory;
import cn.qihangerp.model.entity.OGoodsInventoryBatch;
import cn.qihangerp.model.vo.GoodsSpecListVo;
import cn.qihangerp.model.vo.PosAiCandidateVo;
import cn.qihangerp.model.vo.PosAiMatchVo;
import cn.qihangerp.service.PosAiMatchService;
import cn.qihangerp.service.PosWeightedRecognizer;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 收银台 AI 识别 / 非 AI 兜底匹配：在「已入库商品」（有库存记录或批次入库记录）中
 * 按扫码内容、名称、关键词标签或商品类别匹配候选，供收银员选择后称重核算。
 * <p>
 * 无多模态模型时仍可用扫码内容/关键词做智能相似匹配；若后续接入视觉模型，
 * 图片识别出的商品名会自动加入匹配关键词，无需改动前端。
 */
@Slf4j
@AllArgsConstructor
@Service
public class PosAiMatchServiceImpl implements PosAiMatchService {

    private final OGoodsMapper goodsMapper;
    private final OGoodsInventoryMapper inventoryMapper;
    private final OGoodsInventoryBatchMapper batchMapper;
    private final OGoodsCategoryMapper categoryMapper;
    private final PosWeightedRecognizer weightedRecognizer;

    @Override
    public List<OGoodsCategory> listCategories() {
        return categoryMapper.selectList(
                new LambdaQueryWrapper<OGoodsCategory>()
                        .eq(OGoodsCategory::getIsdelete, 0)
                        .orderByAsc(OGoodsCategory::getParentId)
                        .orderByAsc(OGoodsCategory::getSort)
                        .orderByAsc(OGoodsCategory::getNumber));
    }

    @Override
    public PosAiMatchVo matchGoods(String keyword, String imageBase64, int limit, Long categoryId) {
        int max = Math.max(1, Math.min(limit <= 0 ? 12 : limit, 50));
        String rawKeyword = keyword == null ? "" : keyword.trim();
        boolean weightedCode = WeightedBarcode.parse(rawKeyword) != null;

        List<String> visionKeywords = new ArrayList<>();
        String engine = "local-smart-match";
        String extraMessage = "";
        if (StringUtils.hasText(imageBase64)) {
            try {
                var vision = weightedRecognizer.recognize(imageBase64);
                if (vision != null && vision.isEnabled()) {
                    engine = "ai-vision";
                    if (vision.getCandidates() != null) {
                        for (GoodsSpecListVo c : vision.getCandidates()) {
                            if (StringUtils.hasText(c.getGoodsName())) visionKeywords.add(c.getGoodsName());
                            if (StringUtils.hasText(c.getSkuName())) visionKeywords.add(c.getSkuName());
                        }
                    }
                } else {
                    extraMessage = vision != null && StringUtils.hasText(vision.getMessage())
                            ? vision.getMessage() : "视觉模型未启用，当前基于扫码内容/关键词智能匹配";
                }
            } catch (Exception e) {
                log.warn("AI 视觉识别调用失败，降级为关键词匹配", e);
                extraMessage = "视觉识别暂不可用，已降级为关键词智能匹配";
            }
        }

        List<String> keywords = buildKeywords(rawKeyword, visionKeywords);

        // 选大类时包含其所有中类
        Set<Long> allowedCategories = resolveCategoryIds(categoryId);

        // 已入库商品 = 有库存记录或有批次入库记录
        Map<Long, Integer> stockMap = new HashMap<>();
        for (OGoodsInventory inv : inventoryMapper.selectList(
                new LambdaQueryWrapper<OGoodsInventory>().eq(OGoodsInventory::getIsDelete, 0))) {
            if (inv.getSkuId() != null) {
                stockMap.merge(inv.getSkuId(),
                        inv.getAvailableQuantity() == null ? 0 : inv.getAvailableQuantity(), Integer::sum);
            }
        }
        Map<Long, Set<String>> batchBarcodeMap = new HashMap<>();
        for (OGoodsInventoryBatch batch : batchMapper.selectList(
                new LambdaQueryWrapper<OGoodsInventoryBatch>().gt(OGoodsInventoryBatch::getCurrentQty, 0))) {
            if (batch.getSkuId() != null) {
                batchBarcodeMap.computeIfAbsent(batch.getSkuId(), k -> new HashSet<>());
                if (StringUtils.hasText(batch.getBarcode())) {
                    batchBarcodeMap.get(batch.getSkuId()).add(batch.getBarcode().trim());
                }
            }
        }

        Map<String, String> goodsNumMap = new HashMap<>();
        Map<String, List<String>> goodsKeywordsMap = new HashMap<>();
        for (OGoods g : goodsMapper.selectList(null)) {
            if (g.getId() != null) {
                if (StringUtils.hasText(g.getGoodsNum())) {
                    goodsNumMap.put(g.getId(), g.getGoodsNum().trim());
                }
                goodsKeywordsMap.put(g.getId(), OGoodsServiceImpl.parseKeywords(g.getKeywords()));
            }
        }

        List<GoodsSpecListVo> specs = goodsMapper.searchGoodsSpec(null, null);
        List<PosAiCandidateVo> candidates = new ArrayList<>();
        for (GoodsSpecListVo spec : specs) {
            Long skuId = spec.getSkuId() == null ? null : Long.valueOf(spec.getSkuId());
            if (skuId == null) continue;
            Integer stock = stockMap.getOrDefault(skuId, 0);
            Set<String> batchBarcodes = batchBarcodeMap.getOrDefault(skuId, Set.of());
            // 按类别选择时展示该分类下所有「已录入」商品（含未入库、库存为 0 的商品）；
            // 扫码/关键词智能匹配仍只匹配已入库商品
            if (categoryId == null && !stockMap.containsKey(skuId) && batchBarcodes.isEmpty()) continue;

            if (allowedCategories != null && !allowedCategories.contains(spec.getCategoryId())) continue;

            List<String> goodsTags = spec.getGoodsId() == null ? List.of()
                    : goodsKeywordsMap.getOrDefault(String.valueOf(spec.getGoodsId()), List.of());

            PosAiCandidateVo vo = new PosAiCandidateVo();
            vo.setSkuId(spec.getSkuId());
            vo.setGoodsId(spec.getGoodsId());
            vo.setGoodsName(spec.getGoodsName());
            vo.setSkuName(spec.getSkuName());
            vo.setSkuCode(spec.getSkuCode());
            vo.setBarCode(spec.getBarCode());
            vo.setRetailPrice(spec.getRetailPrice());
            vo.setIsWeighted(spec.getIsWeighted());
            vo.setCategoryId(spec.getCategoryId());
            vo.setKeywords(String.join(",", goodsTags));
            vo.setColorImage(spec.getColorImage());
            vo.setAvailableQuantity(stock);

            if (keywords.isEmpty()) {
                vo.setMatchScore(0);
                vo.setMatchReason(categoryId != null ? "所选分类商品" : "已入库商品");
            } else {
                String goodsNum = spec.getGoodsId() == null ? null : goodsNumMap.get(String.valueOf(spec.getGoodsId()));
                MatchResult match = score(spec, goodsNum, batchBarcodes, goodsTags, keywords, weightedCode);
                if (match.score <= 0) continue;
                vo.setMatchScore(Math.min(100, match.score + (stock > 0 ? 2 : 0)));
                vo.setMatchReason(match.reason);
            }
            candidates.add(vo);
        }

        candidates.sort(Comparator.comparingInt(PosAiCandidateVo::getMatchScore).reversed()
                .thenComparing(Comparator.comparingInt(
                        (PosAiCandidateVo c) -> c.getAvailableQuantity() == null ? 0 : c.getAvailableQuantity()).reversed()));

        PosAiMatchVo result = new PosAiMatchVo();
        result.setEngine(engine);
        result.setKeyword(rawKeyword);
        result.setCandidates(candidates.subList(0, Math.min(max, candidates.size())));
        if (StringUtils.hasText(extraMessage)) {
            result.setMessage(extraMessage);
        } else if (keywords.isEmpty() && categoryId == null) {
            result.setMessage("请输入扫码内容 / 商品名称关键词，或按商品类别选择");
        } else if (candidates.isEmpty()) {
            result.setMessage(categoryId != null
                    ? "该分类下暂无已录入商品，请先到「商品录入」添加商品，或切换其他分类"
                    : "未找到匹配的已入库商品，请确认商品是否已入库或换个分类/关键词");
        } else {
            result.setMessage(categoryId != null
                    ? "该分类下已录入 " + candidates.size() + " 个商品，请选择后称重核价"
                    : "找到 " + candidates.size() + " 个已入库商品，请选择后称重核价");
        }
        return result;
    }

    /** 大类返回自身及全部中类，中类返回自身；null 表示不限制 */
    private Set<Long> resolveCategoryIds(Long categoryId) {
        if (categoryId == null) return null;
        Set<Long> ids = new HashSet<>();
        ids.add(categoryId);
        for (OGoodsCategory c : categoryMapper.selectList(
                new LambdaQueryWrapper<OGoodsCategory>()
                        .eq(OGoodsCategory::getParentId, categoryId)
                        .eq(OGoodsCategory::getIsdelete, 0))) {
            ids.add(c.getId());
        }
        return ids;
    }

    private List<String> buildKeywords(String raw, List<String> visionKeywords) {
        List<String> list = new ArrayList<>();
        if (StringUtils.hasText(raw)) {
            list.add(norm(raw));
            WeightedBarcode.Parsed parsed = WeightedBarcode.parse(raw);
            if (parsed != null && StringUtils.hasText(parsed.getItemCode())) {
                list.add(norm(parsed.getItemCode()));
            }
            for (String part : raw.split("[\\s,，;；|/]+")) {
                String p = norm(part);
                if (p.length() >= 2 && !list.contains(p)) list.add(p);
            }
        }
        for (String v : visionKeywords) {
            String n = norm(v);
            if (n.length() >= 2 && !list.contains(n)) list.add(n);
        }
        return list;
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private MatchResult score(GoodsSpecListVo spec, String goodsNum, Set<String> batchBarcodes,
                              List<String> goodsTags, List<String> keywords, boolean weightedCode) {
        String primary = keywords.get(0);
        List<String> codes = new ArrayList<>();
        addIfText(codes, spec.getBarCode());
        addIfText(codes, spec.getSkuCode());
        addIfText(codes, goodsNum);
        for (String b : batchBarcodes) addIfText(codes, b);
        List<String> names = new ArrayList<>();
        addIfText(names, spec.getGoodsName());
        addIfText(names, spec.getSkuName());
        List<String> tags = new ArrayList<>();
        for (String t : goodsTags) addIfText(tags, t);

        int best = 0;
        String reason = "";

        // 1. 条码/编码精确匹配
        for (String key : keywords) {
            for (String code : codes) {
                if (code.equals(key) || (key.length() >= 5 && code.startsWith(key))) {
                    return new MatchResult(100, "条码/编码精确匹配");
                }
            }
        }

        // 2. 关键词标签精确匹配（录入商品时设置的 Tab 标签）
        for (String key : keywords) {
            for (String tag : tags) {
                if (tag.equals(key)) {
                    if (96 > best) {
                        best = 96;
                        reason = "关键词标签匹配";
                    }
                } else if (key.length() >= 2 && (tag.contains(key) || key.contains(tag))) {
                    if (86 > best) {
                        best = 86;
                        reason = "关键词标签包含";
                    }
                }
            }
        }

        // 3. 条码/编码相似（含长度不等时的编辑距离）
        boolean primaryNumeric = primary.matches("\\d+");
        for (String code : codes) {
            String nCode = norm(code);
            if (primaryNumeric && nCode.matches("\\d+") && primary.length() >= 4 && nCode.length() >= 4) {
                int dist = levenshtein(primary, nCode);
                double sim = 1.0 - (double) dist / Math.max(primary.length(), nCode.length());
                int s = (int) Math.round(55 + 40 * sim);
                if (s > best && sim >= 0.45) {
                    best = s;
                    reason = "条码/编码相似";
                }
            } else if (primary.length() >= 3 && (nCode.contains(primary) || primary.contains(nCode))) {
                if (80 > best) {
                    best = 80;
                    reason = "条码/编码包含匹配";
                }
            }
        }

        // 4. 名称匹配
        for (String key : keywords) {
            for (String name : names) {
                String nName = norm(name);
                if (key.length() < 2 || nName.isEmpty()) continue;
                if (nName.contains(key) || key.contains(nName)) {
                    int s = Math.min(90, 65 + key.length() * 2);
                    if (s > best) {
                        best = s;
                        reason = "名称包含匹配";
                    }
                } else {
                    double sim = similarity(key, nName);
                    int s = (int) Math.round(30 + 50 * sim);
                    if (s > best && sim >= 0.35) {
                        best = s;
                        reason = "名称相似";
                    }
                }
            }
        }

        if (best > 0 && weightedCode && Integer.valueOf(1).equals(spec.getIsWeighted())) {
            best = Math.min(100, best + 8);
            reason = "含重量条码 · " + reason;
        }
        return new MatchResult(best, reason);
    }

    private static void addIfText(List<String> list, String text) {
        if (StringUtils.hasText(text)) {
            String n = norm(text);
            if (!list.contains(n)) list.add(n);
        }
    }

    /** 字符级相似度（基于编辑距离），兼顾中文商品名 */
    private static double similarity(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int dist = levenshtein(a, b);
        return Math.max(0, 1.0 - (double) dist / Math.max(a.length(), b.length()));
    }

    private static int levenshtein(String a, String b) {
        int m = a.length(), n = b.length();
        int[] prev = new int[n + 1];
        int[] curr = new int[n + 1];
        for (int j = 0; j <= n; j++) prev[j] = j;
        for (int i = 1; i <= m; i++) {
            curr[0] = i;
            for (int j = 1; j <= n; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(prev[j] + 1, curr[j - 1] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[n];
    }

    @lombok.Data
    private static class MatchResult {
        private final int score;
        private final String reason;
    }
}
