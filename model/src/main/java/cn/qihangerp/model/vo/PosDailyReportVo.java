package cn.qihangerp.model.vo;

import lombok.Data;

import java.util.List;

/**
 * POS 业绩统计（日报/周报/月报）响应
 */
@Data
public class PosDailyReportVo {
    /** 统计开始日期 yyyy-MM-dd */
    private String startDate;
    /** 统计结束日期 yyyy-MM-dd */
    private String endDate;
    /** 有效营业额 */
    private Double totalSales = 0d;
    /** 有效订单数 */
    private Long orderCount = 0L;
    /** 统计期内新增会员数 */
    private Long memberCount = 0L;
    /** 取消/退款金额 */
    private Double refundAmount = 0d;
    /** 支付方式统计 */
    private List<PaymentStat> paymentStats;
    /** 销售时段分布 */
    private List<TimeStat> timeStats;
    /** 商品销售排行 */
    private List<GoodsRank> goodsRanking;

    @Data
    public static class PaymentStat {
        private String method;
        private Long count = 0L;
        private Double amount = 0d;
    }

    @Data
    public static class TimeStat {
        private String time;
        private Long count = 0L;
    }

    @Data
    public static class GoodsRank {
        private String goodsName;
        private Long quantity = 0L;
        private Double amount = 0d;
    }
}
