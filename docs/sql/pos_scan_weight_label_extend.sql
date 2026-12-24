-- ============================================================
-- 邻里鲜仓 POS - 扫码出入库 / 称重计价 / 价签小票 字段扩展（幂等）
-- 说明：基于 docs/qihang-retail.sql 初始化后执行；重复执行不会报错
-- ============================================================

DROP PROCEDURE IF EXISTS `pos_add_column_if_absent`;
DELIMITER $$
CREATE PROCEDURE `pos_add_column_if_absent`(IN tbl VARCHAR(64), IN col VARCHAR(64), IN ddl TEXT)
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tbl AND COLUMN_NAME = col
  ) THEN
    SET @stmt = CONCAT('ALTER TABLE `', tbl, '` ADD COLUMN ', ddl);
    PREPARE s FROM @stmt;
    EXECUTE s;
    DEALLOCATE PREPARE s;
  END IF;
END$$
DELIMITER ;

-- 1. 称重商品标记（与 pos_retail_extend_20260722.sql 保持一致）
CALL pos_add_column_if_absent('o_goods', 'is_weighted',
  '`is_weighted` TINYINT(1) DEFAULT 0 COMMENT ''是否称重商品：0计件/1计重（按kg计价）''');

-- 2. 订单明细记录实际称重重量(kg)，quantity 仍保持整数件数用于现有库存模型
CALL pos_add_column_if_absent('o_order_item', 'weight',
  '`weight` DECIMAL(10,3) DEFAULT NULL COMMENT ''称重商品实际重量(kg)'' AFTER `quantity`');

-- 3. 订单记录支付方式
CALL pos_add_column_if_absent('o_order', 'pay_method',
  '`pay_method` VARCHAR(30) DEFAULT '''' COMMENT ''支付方式：cash/wechat/alipay/card/member''');

-- 4. 扫码查询索引
DROP PROCEDURE IF EXISTS `pos_add_index_if_absent`;
DELIMITER $$
CREATE PROCEDURE `pos_add_index_if_absent`(IN tbl VARCHAR(64), IN idx VARCHAR(64), IN ddl TEXT)
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tbl AND INDEX_NAME = idx
  ) THEN
    SET @stmt = CONCAT('ALTER TABLE `', tbl, '` ADD INDEX ', ddl);
    PREPARE s FROM @stmt;
    EXECUTE s;
    DEALLOCATE PREPARE s;
  END IF;
END$$
DELIMITER ;

CALL pos_add_index_if_absent('o_goods_sku', 'idx_sku_bar_code', '`idx_sku_bar_code` (`bar_code`)');
CALL pos_add_index_if_absent('o_goods_inventory_batch', 'idx_batch_barcode', '`idx_batch_barcode` (`barcode`)');

DROP PROCEDURE IF EXISTS `pos_add_column_if_absent`;
DROP PROCEDURE IF EXISTS `pos_add_index_if_absent`;
