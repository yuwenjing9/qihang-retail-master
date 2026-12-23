package cn.qihangerp.erp.controller.pos;

import cn.qihangerp.common.AjaxResult;
import cn.qihangerp.common.PageQuery;
import cn.qihangerp.common.PageResult;
import cn.qihangerp.common.TableDataInfo;
import cn.qihangerp.model.entity.OGoodsInventory;
import cn.qihangerp.model.entity.OOrder;
import cn.qihangerp.model.entity.OOrderItem;
import cn.qihangerp.model.entity.OmsShopMember;
import cn.qihangerp.model.vo.PosDailyReportVo;
import cn.qihangerp.model.vo.PosDashboardStatsVo;
import cn.qihangerp.model.vo.SalesDailyVo;
import cn.qihangerp.request.OrderSearchRequest;
import cn.qihangerp.security.common.BaseController;
import cn.qihangerp.service.OGoodsInventoryService;
import cn.qihangerp.service.OOrderService;
import cn.qihangerp.service.OmsShopMemberService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * POS订单查询Controller
 * 数据源：o_order（order_source = POS）
 */
@AllArgsConstructor
@RestController
@RequestMapping("/pos-api/order")
public class PosOrderController extends BaseController {

    private final OOrderService orderService;
    private final OmsShopMemberService memberService;
    private final OGoodsInventoryService goodsInventoryService;

    /**
     * 查询POS订单列表（仅 order_source = POS）
     */
    @GetMapping("/list")
    public TableDataInfo list(OrderSearchRequest bo, PageQuery pageQuery) {
        bo.setOrderSource("POS");
        PageResult<OOrder> pageList = orderService.queryPageList(bo, pageQuery);
        return getDataTable(pageList);
    }

    /**
     * 查询POS订单详情（含明细）
     */
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        OOrder order = orderService.queryDetailById(id);
        if (order == null) {
            return AjaxResult.error("订单不存在");
        }
        return success(order);
    }

    /**
     * 首页看板统计：今日销售/订单数/会员数/库存预警/近7天趋势/最近订单
     */
    @GetMapping("/today")
    public AjaxResult todayStats() {
        PosDashboardStatsVo stats = new PosDashboardStatsVo();

        // 今日销售
        try {
            SalesDailyVo today = orderService.getTodaySalesDaily(null);
            if (today != null) {
                stats.setTodaySalesAmount(today.getAmount() == null ? 0d : today.getAmount());
                stats.setTodayOrderCount(today.getCount() == null ? 0L : today.getCount().longValue());
            }
        } catch (Exception e) {
            logger.error("获取今日销售统计异常", e);
            stats.setTodaySalesAmount(0d);
            stats.setTodayOrderCount(0L);
        }

        // 会员总数
        try {
            stats.setMemberCount(memberService.count());
        } catch (Exception e) {
            logger.error("获取会员总数异常", e);
            stats.setMemberCount(0L);
        }

        // 库存预警（去掉 is_delete 过滤，直接按可用库存查）
        try {
            long lowStock = goodsInventoryService.count(new LambdaQueryWrapper<OGoodsInventory>()
                    .le(OGoodsInventory::getAvailableQuantity, 10));
            stats.setLowStockCount(lowStock);
        } catch (Exception e) {
            logger.error("获取库存预警异常", e);
            stats.setLowStockCount(0L);
        }

        // 近7天趋势
        try {
            List<SalesDailyVo> daily = orderService.salesDaily();
            if (daily != null) {
                if (daily.size() > 7) {
                    daily = daily.subList(0, 7);
                }
                Collections.reverse(daily);
            }
            stats.setSalesTrend(daily);
        } catch (Exception e) {
            logger.error("获取销售趋势异常", e);
            stats.setSalesTrend(Collections.emptyList());
        }

        // 最近POS订单
        try {
            List<OOrder> recent = orderService.list(new LambdaQueryWrapper<OOrder>()
                    .eq(OOrder::getOrderSource, "POS")
                    .orderByDesc(OOrder::getCreateTime)
                    .last("LIMIT 5"));
            stats.setRecentOrders(recent);
        } catch (Exception e) {
            logger.error("获取最近订单异常", e);
            stats.setRecentOrders(Collections.emptyList());
        }

        return success(stats);
    }

    /**
     * 查询销售业绩统计（支持日/周/月：传入 startDate/endDate 时按区间统计，否则只统计 date 当天）
     * 数据源：o_order（order_source=POS）、o_order_item、oms_shop_member
     */
    @GetMapping("/daily")
    public AjaxResult dailyReport(@RequestParam(required = false) String date,
                                  @RequestParam(required = false) String startDate,
                                  @RequestParam(required = false) String endDate) {
        LocalDate start = parseDate(startDate, date);
        LocalDate end = parseDate(endDate, date);
        if (start == null) start = LocalDate.now();
        if (end == null) end = start;
        if (end.isBefore(start)) {
            LocalDate tmp = start;
            start = end;
            end = tmp;
        }

        PosDailyReportVo report = new PosDailyReportVo();
        report.setStartDate(start.toString());
        report.setEndDate(end.toString());
        LocalDateTime from = start.atStartOfDay();
        LocalDateTime to = end.atTime(LocalTime.MAX);

        List<OOrder> orders = orderService.list(new LambdaQueryWrapper<OOrder>()
                .eq(OOrder::getOrderSource, "POS")
                .ge(OOrder::getOrderTime, from)
                .le(OOrder::getOrderTime, to));

        double totalSales = 0d;
        double refundAmount = 0d;
        long orderCount = 0L;
        Map<String, PosDailyReportVo.PaymentStat> paymentMap = new LinkedHashMap<>();
        long[] slotCounts = new long[12];
        Map<String, PosDailyReportVo.GoodsRank> goodsMap = new LinkedHashMap<>();

        for (OOrder order : orders) {
            double amount = order.getAmount() != null ? order.getAmount()
                    : (order.getPayment() != null ? order.getPayment() : 0d);
            if (Integer.valueOf(11).equals(order.getOrderStatus())) {
                refundAmount += amount;
                continue;
            }
            orderCount++;
            totalSales += amount;

            String method = order.getPayMethod();
            if (method == null || method.trim().isEmpty()) method = "UNKNOWN";
            PosDailyReportVo.PaymentStat pay = paymentMap.computeIfAbsent(method, k -> {
                PosDailyReportVo.PaymentStat s = new PosDailyReportVo.PaymentStat();
                s.setMethod(k);
                return s;
            });
            pay.setCount(pay.getCount() + 1);
            pay.setAmount(round2(pay.getAmount() + amount));

            LocalDateTime time = order.getOrderTime() != null ? order.getOrderTime() : order.getCreateTime();
            if (time != null) {
                int slot = Math.min(11, Math.max(0, time.getHour() / 2));
                slotCounts[slot]++;
            }

            try {
                List<OOrderItem> items = orderService.selectItemsByOrderId(order.getId());
                if (items != null) {
                    for (OOrderItem item : items) {
                        String name = item.getGoodsTitle() != null ? item.getGoodsTitle() : "商品";
                        PosDailyReportVo.GoodsRank rank = goodsMap.computeIfAbsent(name, k -> {
                            PosDailyReportVo.GoodsRank r = new PosDailyReportVo.GoodsRank();
                            r.setGoodsName(k);
                            return r;
                        });
                        rank.setQuantity(rank.getQuantity() + (item.getQuantity() == null ? 0 : item.getQuantity()));
                        rank.setAmount(round2(rank.getAmount() + (item.getItemAmount() == null ? 0d : item.getItemAmount())));
                    }
                }
            } catch (Exception e) {
                logger.warn("统计订单[{}]明细失败：{}", order.getId(), e.getMessage());
            }
        }

        report.setTotalSales(round2(totalSales));
        report.setRefundAmount(round2(refundAmount));
        report.setOrderCount(orderCount);
        report.setMemberCount(memberService.count(new LambdaQueryWrapper<OmsShopMember>()
                .ge(OmsShopMember::getCreateOn, from)
                .le(OmsShopMember::getCreateOn, to)));

        List<PosDailyReportVo.PaymentStat> paymentStats = new ArrayList<>(paymentMap.values());
        paymentStats.sort(Comparator.comparingDouble(PosDailyReportVo.PaymentStat::getAmount).reversed());
        report.setPaymentStats(paymentStats);

        List<PosDailyReportVo.TimeStat> timeStats = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            PosDailyReportVo.TimeStat t = new PosDailyReportVo.TimeStat();
            t.setTime(String.format("%02d-%02d", i * 2, (i + 1) * 2));
            t.setCount(slotCounts[i]);
            timeStats.add(t);
        }
        report.setTimeStats(timeStats);

        List<PosDailyReportVo.GoodsRank> ranking = new ArrayList<>(goodsMap.values());
        ranking.sort(Comparator.comparingDouble(PosDailyReportVo.GoodsRank::getAmount).reversed());
        report.setGoodsRanking(ranking.size() > 10 ? ranking.subList(0, 10) : ranking);

        return success(report);
    }

    private LocalDate parseDate(String... candidates) {
        for (String s : candidates) {
            if (s == null || s.trim().isEmpty()) continue;
            try {
                return LocalDate.parse(s.trim());
            } catch (DateTimeParseException ignored) {
                // 尝试下一个候选值
            }
        }
        return null;
    }

    private double round2(double v) {
        return Math.round(v * 100) / 100d;
    }
}
