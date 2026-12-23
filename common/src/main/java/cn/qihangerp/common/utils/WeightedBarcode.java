package cn.qihangerp.common.utils;

import lombok.Data;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 称重商品 EAN-13 可变重量条码工具。
 * <p>
 * 电子秤/价签常用的 13 位条码格式：2 + 5 位商品码 + 5 位重量(克) + 1 位校验位。
 * 例如 2 12345 00650 x 表示商品码 12345、重量 0.650kg。
 * 扫码枪扫到此类条码时可直接解析出商品和重量，无需再读秤。
 */
public final class WeightedBarcode {

    private WeightedBarcode() {
    }

    @Data
    public static class Parsed {
        /** 5 位商品码（不含前缀 2） */
        private String itemCode;
        /** 实际重量，单位 kg */
        private BigDecimal weightKg;
        /** 原始 13 位条码 */
        private String barcode;
    }

    /**
     * 解析含重量的 EAN-13 条码，不符合规则返回 null。
     */
    public static Parsed parse(String barcode) {
        if (barcode == null || !barcode.matches("^2\\d{12}$")) return null;
        if (!checkDigitValid(barcode)) return null;
        String itemCode = barcode.substring(1, 6);
        int grams = Integer.parseInt(barcode.substring(6, 11));
        Parsed parsed = new Parsed();
        parsed.setItemCode(itemCode);
        parsed.setWeightKg(BigDecimal.valueOf(grams).divide(BigDecimal.valueOf(1000), 3, RoundingMode.HALF_UP));
        parsed.setBarcode(barcode);
        return parsed;
    }

    /**
     * 生成含重量的 EAN-13 条码，供价签打印使用。
     *
     * @param itemCode 5 位商品码（如从 skuCode 或 goodsNum 截取数字）
     * @param weightKg 重量（kg）
     */
    public static String format(String itemCode, BigDecimal weightKg) {
        String digits = itemCode == null ? "" : itemCode.replaceAll("\\D", "");
        if (digits.length() > 5) digits = digits.substring(digits.length() - 5);
        digits = String.format("%5s", digits).replace(' ', '0');
        if (weightKg == null || weightKg.signum() <= 0) return null;
        int grams = weightKg.multiply(BigDecimal.valueOf(1000)).setScale(0, RoundingMode.HALF_UP).intValue();
        if (grams > 99999) return null;
        String body = "2" + digits + String.format("%05d", grams);
        return body + checkDigit(body);
    }

    private static boolean checkDigitValid(String ean13) {
        return String.valueOf(checkDigit(ean13.substring(0, 12))).equals(ean13.substring(12));
    }

    private static int checkDigit(String first12) {
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            int digit = first12.charAt(i) - '0';
            sum += (i % 2 == 0) ? digit : digit * 3;
        }
        return (10 - sum % 10) % 10;
    }
}
