-- ============================================================
-- 邻里鲜仓POS系统 - 售后台账扩展脚本（幂等）
-- 版本: v1.1 (零新增表方案)
-- 日期: 2026-09-04
-- 说明: 扩展 o_refund 表字段 + sys_config 售后配置；可重复执行
--       基础脚本 docs/qihang-retail.sql 已包含售后配置与字段，重复插入会导致
--       sys_config.config_key 重复，进而使 /erp-api/afterSale/config 报 500。
-- ============================================================

-- ============================================================
-- 0. 清理历史重复配置（每个售后配置键仅保留 config_id 最小的一条）
-- ============================================================
DELETE c FROM `sys_config` c
JOIN (
  SELECT `config_key`, MIN(`config_id`) AS `keep_id`
  FROM `sys_config`
  WHERE `config_key` IN (
    'retail.return.period_days',
    'retail.exchange.period_days',
    'retail.refund.audit_threshold',
    'retail.return.reasons'
  )
  GROUP BY `config_key`
  HAVING COUNT(*) > 1
) d ON c.`config_key` = d.`config_key` AND c.`config_id` > d.`keep_id`;

-- ============================================================
-- 1. o_refund 表扩展（审核、退款执行、退货收货记录）
-- 说明: 现有SQL表已有exchange/send_logistics等字段，此处补审核相关
--       不依赖存储过程，受限账号也可重复执行
-- ============================================================
SET @add_cols = CONCAT_WS(', ',
  IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'o_refund' AND COLUMN_NAME = 'audit_by'), NULL,
     'ADD COLUMN `audit_by` VARCHAR(64) DEFAULT NULL COMMENT ''审核人'' AFTER `erp_status`'),
  IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'o_refund' AND COLUMN_NAME = 'audit_time'), NULL,
     'ADD COLUMN `audit_time` DATETIME DEFAULT NULL COMMENT ''审核时间'' AFTER `audit_by`'),
  IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'o_refund' AND COLUMN_NAME = 'audit_remark'), NULL,
     'ADD COLUMN `audit_remark` VARCHAR(500) DEFAULT NULL COMMENT ''审核备注'' AFTER `audit_time`'),
  IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'o_refund' AND COLUMN_NAME = 'refund_method'), NULL,
     'ADD COLUMN `refund_method` VARCHAR(20) DEFAULT NULL COMMENT ''退款方式：cash现金/original原路退回/balance退到余额'' AFTER `audit_remark`'),
  IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'o_refund' AND COLUMN_NAME = 'refund_time'), NULL,
     'ADD COLUMN `refund_time` DATETIME DEFAULT NULL COMMENT ''退款执行时间'' AFTER `refund_method`'),
  IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'o_refund' AND COLUMN_NAME = 'refund_by'), NULL,
     'ADD COLUMN `refund_by` VARCHAR(64) DEFAULT NULL COMMENT ''退款执行人'' AFTER `refund_time`'),
  IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'o_refund' AND COLUMN_NAME = 'receive_by'), NULL,
     'ADD COLUMN `receive_by` VARCHAR(64) DEFAULT NULL COMMENT ''退货收货人'' AFTER `refund_by`')
);
SET @stmt = IF(@add_cols = '', 'SELECT ''o_refund columns already exist''', CONCAT('ALTER TABLE `o_refund` ', @add_cols));
PREPARE s FROM @stmt;
EXECUTE s;
DEALLOCATE PREPARE s;

-- ============================================================
-- 2. sys_config 售后配置（授权期、审核阈值、退货原因）
-- 仅当配置键不存在时插入，避免与基础脚本重复
-- ============================================================
INSERT INTO `sys_config` (`config_name`, `config_key`, `config_value`, `config_type`, `create_by`, `create_time`, `remark`)
SELECT '退货退款期限(天)', 'retail.return.period_days', '7', 'Y', 'admin', NOW(), '退货退款授权期，订单完成超过此天数不可发起退货退款'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'retail.return.period_days');

INSERT INTO `sys_config` (`config_name`, `config_key`, `config_value`, `config_type`, `create_by`, `create_time`, `remark`)
SELECT '换货期限(天)', 'retail.exchange.period_days', '15', 'Y', 'admin', NOW(), '换货授权期，订单完成超过此天数不可发起换货'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'retail.exchange.period_days');

INSERT INTO `sys_config` (`config_name`, `config_key`, `config_value`, `config_type`, `create_by`, `create_time`, `remark`)
SELECT '退款审核阈值(元)', 'retail.refund.audit_threshold', '200', 'Y', 'admin', NOW(), '退款金额超过此值需店长审核，0表示全部需审核'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'retail.refund.audit_threshold');

INSERT INTO `sys_config` (`config_name`, `config_key`, `config_value`, `config_type`, `create_by`, `create_time`, `remark`)
SELECT '退货原因列表', 'retail.return.reasons', '商品质量问题,不想要了,商品描述不符,发错货,少件漏发,其他原因', 'Y', 'admin', NOW(), '退货原因选项，逗号分隔'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `sys_config` WHERE `config_key` = 'retail.return.reasons');

-- ============================================================
-- 3. erp_status 新增简化状态码说明（复用现有字段）
-- ============================================================
-- erp_status 值定义（售后台账专用）:
-- 0  = 待审核
-- 1  = 审核通过-待退货（退货退款/换货类型）
-- 2  = 审核通过-待退款（仅退款，或退货已收货）
-- 3  = 待换发（换货类型，退货已收货，等待换货发货）
-- 10 = 已完成
-- 11 = 已取消
-- 12 = 已拒绝

-- ============================================================
-- 完成提示
-- ============================================================
-- 执行完毕后：
-- 1. o_refund 表确保存在 7 个审核/退款/收货字段
-- 2. sys_config 确保存在 4 条售后配置，且无重复配置键
