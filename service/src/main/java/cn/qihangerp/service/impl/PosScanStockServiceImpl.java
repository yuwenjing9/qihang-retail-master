package cn.qihangerp.service.impl;

import cn.qihangerp.common.utils.WeightedBarcode;
import cn.qihangerp.mapper.OGoodsInventoryBatchMapper;
import cn.qihangerp.mapper.OGoodsInventoryMapper;
import cn.qihangerp.mapper.OGoodsMapper;
import cn.qihangerp.mapper.OGoodsSkuMapper;
import cn.qihangerp.model.entity.OGoods;
import cn.qihangerp.model.entity.OGoodsInventory;
import cn.qihangerp.model.entity.OGoodsInventoryBatch;
import cn.qihangerp.model.entity.OGoodsSku;
import cn.qihangerp.model.request.PosScanStockRequest;
import cn.qihangerp.model.vo.PosScanGoodsVo;
import cn.qihangerp.service.OGoodsInventoryBatchService;
import cn.qihangerp.service.OGoodsInventoryService;
import cn.qihangerp.service.PosScanStockService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * POS 扫码枪出入库实现：复用 o_goods_inventory / o_goods_inventory_batch，零新增表。
 */
@AllArgsConstructor
@Service
public class PosScanStockServiceImpl implements PosScanStockService {

    private final OGoodsMapper goodsMapper;
    private final OGoodsSkuMapper skuMapper;
    private final OGoodsInventoryMapper inventoryMapper;
    private final OGoodsInventoryBatchMapper batchMapper;
    private final OGoodsInventoryService inventoryService;
    private final OGoodsInventoryBatchService batchService;

    @Override
    public PosScanGoodsVo resolveBarcode(String barcode) {
        if (!StringUtils.hasText(barcode)) throw new IllegalArgumentException("条码不能为空");
        String code = barcode.trim();

        WeightedBarcode.Parsed weighted = WeightedBarcode.parse(code);
        String lookupCode = weighted != null ? weighted.getItemCode() : code;

        OGoodsInventoryBatch batch = batchMapper.selectOne(new LambdaQueryWrapper<OGoodsInventoryBatch>()
                .eq(OGoodsInventoryBatch::getBarcode, lookupCode)
                .gt(OGoodsInventoryBatch::getCurrentQty, 0)
                .orderByDesc(OGoodsInventoryBatch::getId)
                .last("limit 1"));
        if (batch == null) {
            batch = batchMapper.selectOne(new LambdaQueryWrapper<OGoodsInventoryBatch>()
                    .eq(OGoodsInventoryBatch::getBarcode, code)
                    .orderByDesc(OGoodsInventoryBatch::getId)
                    .last("limit 1"));
        }

        OGoodsSku sku = null;
        if (batch != null && batch.getSkuId() != null) {
            sku = skuMapper.selectById(batch.getSkuId());
        }
        if (sku == null) {
            sku = skuMapper.selectOne(new LambdaQueryWrapper<OGoodsSku>()
                    .eq(OGoodsSku::getBarCode, lookupCode)
                    .last("limit 1"));
        }
        if (sku == null) {
            sku = skuMapper.selectOne(new LambdaQueryWrapper<OGoodsSku>()
                    .likeRight(OGoodsSku::getSkuCode, lookupCode)
                    .last("limit 1"));
        }
        if (sku == null) {
            OGoods goods = goodsMapper.selectOne(new LambdaQueryWrapper<OGoods>()
                    .eq(OGoods::getBarCode, lookupCode)
                    .last("limit 1"));
            if (goods == null) {
                goods = goodsMapper.selectOne(new LambdaQueryWrapper<OGoods>()
                        .likeRight(OGoods::getGoodsNum, lookupCode)
                        .last("limit 1"));
            }
            if (goods != null) {
                sku = skuMapper.selectOne(new LambdaQueryWrapper<OGoodsSku>()
                        .eq(OGoodsSku::getGoodsId, goods.getId())
                        .last("limit 1"));
            }
        }
        if (sku == null) throw new IllegalArgumentException("未找到条码[" + code + "]对应的商品，请先维护商品条码");

        Long skuId = Long.valueOf(sku.getId());
        Long goodsId = Long.valueOf(sku.getGoodsId());
        OGoods goods = goodsMapper.selectById(goodsId);
        OGoodsInventory inv = findInventory(skuId);

        PosScanGoodsVo vo = new PosScanGoodsVo();
        vo.setGoodsId(goodsId);
        vo.setSkuId(skuId);
        vo.setGoodsName(goods != null ? goods.getName() : sku.getGoodsName());
        vo.setSkuName(sku.getSkuName());
        vo.setSkuCode(sku.getSkuCode());
        vo.setBarCode(code);
        vo.setRetailPrice(sku.getRetailPrice() != null ? sku.getRetailPrice()
                : (goods != null ? goods.getRetailPrice() : null));
        vo.setIsWeighted(goods != null && goods.getIsWeighted() != null ? goods.getIsWeighted() : 0);
        vo.setAvailableQuantity(inv != null ? inv.getAvailableQuantity() : 0);
        if (weighted != null) {
            vo.setWeightKg(weighted.getWeightKg());
            if (vo.getRetailPrice() != null) {
                vo.setAmount(vo.getRetailPrice().multiply(weighted.getWeightKg())
                        .setScale(2, RoundingMode.HALF_UP));
            }
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PosScanGoodsVo scanIn(PosScanStockRequest request) {
        PosScanGoodsVo vo = resolveBarcode(request.getBarcode());
        int qty = request.getQuantity() == null || request.getQuantity() <= 0 ? 1 : request.getQuantity();

        OGoodsInventory inv = findInventory(vo.getSkuId());
        if (inv == null) {
            inv = createInventory(vo);
        }
        if (!inventoryService.addStock(inv.getId(), qty)) {
            throw new IllegalStateException("入库失败：库存记录更新异常");
        }

        // 一物一码/扫码入库：写入或累加批次条码，供后续扫码出库定位
        String barcode = request.getBarcode().trim();
        OGoodsInventoryBatch batch = batchMapper.selectOne(new LambdaQueryWrapper<OGoodsInventoryBatch>()
                .eq(OGoodsInventoryBatch::getBarcode, barcode)
                .last("limit 1"));
        if (batch == null) {
            batch = new OGoodsInventoryBatch();
            batch.setInventoryId(inv.getId());
            batch.setSkuId(vo.getSkuId());
            batch.setGoodsId(vo.getGoodsId());
            batch.setSkuCode(vo.getSkuCode());
            batch.setWarehouseId(inv.getWarehouseId());
            batch.setBarcode(barcode);
            batch.setBatchNum("SCAN-" + System.currentTimeMillis());
            batch.setOriginQty(qty);
            batch.setCurrentQty(qty);
            batch.setStockStatus(1);
            batch.setInventoryMode(1);
            batch.setRemark(request.getRemark());
            batch.setCreateTime(LocalDateTime.now());
            batchService.save(batch);
        } else {
            OGoodsInventoryBatch update = new OGoodsInventoryBatch();
            update.setId(batch.getId());
            update.setCurrentQty(batch.getCurrentQty() + qty);
            update.setOriginQty(batch.getOriginQty() + qty);
            batchService.updateById(update);
        }

        vo.setAvailableQuantity(inv.getAvailableQuantity() + qty);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PosScanGoodsVo scanOut(PosScanStockRequest request) {
        PosScanGoodsVo vo = resolveBarcode(request.getBarcode());
        int qty = request.getQuantity() == null || request.getQuantity() <= 0 ? 1 : request.getQuantity();

        OGoodsInventory inv = findInventory(vo.getSkuId());
        if (inv == null || inv.getAvailableQuantity() < qty) {
            throw new IllegalStateException("商品[" + vo.getGoodsName() + "]可用库存不足，当前"
                    + (inv == null ? 0 : inv.getAvailableQuantity()));
        }

        String barcode = request.getBarcode().trim();
        OGoodsInventoryBatch batch = batchMapper.selectOne(new LambdaQueryWrapper<OGoodsInventoryBatch>()
                .eq(OGoodsInventoryBatch::getBarcode, barcode)
                .gt(OGoodsInventoryBatch::getCurrentQty, 0)
                .last("limit 1"));
        if (batch == null) {
            List<OGoodsInventoryBatch> batches = batchMapper.selectList(
                    new LambdaQueryWrapper<OGoodsInventoryBatch>()
                            .eq(OGoodsInventoryBatch::getSkuId, vo.getSkuId())
                            .gt(OGoodsInventoryBatch::getCurrentQty, 0)
                            .orderByAsc(OGoodsInventoryBatch::getId));
            batch = batches.stream().filter(b -> b.getCurrentQty() >= qty).findFirst()
                    .orElse(batches.stream().min(Comparator.comparing(OGoodsInventoryBatch::getId)).orElse(null));
        }
        if (batch != null) {
            int deduct = Math.min(batch.getCurrentQty(), qty);
            if (!batchService.deductBatchStock(batch.getId(), deduct)) {
                throw new IllegalStateException("批次库存扣减失败");
            }
        }
        if (!inventoryService.deductStock(inv.getId(), qty)) {
            throw new IllegalStateException("出库失败：库存扣减异常");
        }

        vo.setAvailableQuantity(inv.getAvailableQuantity() - qty);
        return vo;
    }

    private OGoodsInventory findInventory(Long skuId) {
        return inventoryMapper.selectOne(new LambdaQueryWrapper<OGoodsInventory>()
                .eq(OGoodsInventory::getSkuId, skuId)
                .eq(OGoodsInventory::getIsDelete, 0)
                .last("limit 1"));
    }

    private OGoodsInventory createInventory(PosScanGoodsVo vo) {
        OGoodsInventory inv = new OGoodsInventory();
        inv.setGoodsId(vo.getGoodsId());
        inv.setSkuId(vo.getSkuId());
        inv.setSkuCode(vo.getSkuCode());
        inv.setGoodsName(vo.getGoodsName());
        inv.setSkuName(vo.getSkuName());
        inv.setQuantity(0);
        inv.setLockedQuantity(0);
        inv.setAvailableQuantity(0);
        inv.setWarehouseId(0L);
        inv.setMerchantId(0L);
        inv.setShopId(0L);
        inv.setStockStatus(1);
        inv.setIsDelete(0);
        inv.setCreateTime(LocalDateTime.now());
        inventoryMapper.insert(inv);
        return inv;
    }
}
