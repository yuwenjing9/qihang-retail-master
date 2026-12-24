package cn.qihangerp.service;

import cn.qihangerp.model.entity.OGoodsCategory;
import cn.qihangerp.model.vo.PosAiMatchVo;

import java.util.List;

/**
 * 收银台 AI 识别商品：根据扫码内容 / 名称关键词 / 商品类别在已入库商品中查找相似商品。
 */
public interface PosAiMatchService {

    /**
     * @param keyword     扫码枪内容 / 商品名称关键词，可为空（为空时返回有库存商品）
     * @param imageBase64 可选，商品图片 base64（不含 data URL 前缀），供多模态模型识别
     * @param limit       最多返回候选数
     */
    default PosAiMatchVo matchGoods(String keyword, String imageBase64, int limit) {
        return matchGoods(keyword, imageBase64, limit, null);
    }

    /**
     * @param categoryId  可选，大类或中类 ID；选大类时自动包含其下所有中类
     */
    PosAiMatchVo matchGoods(String keyword, String imageBase64, int limit, Long categoryId);

    /** 商品分类列表（大类 + 中类），供收银台/称重价签按类别选择 */
    List<OGoodsCategory> listCategories();
}
