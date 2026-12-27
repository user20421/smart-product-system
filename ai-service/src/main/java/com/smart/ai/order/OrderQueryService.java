package com.smart.ai.order;

import com.smart.ai.order.dto.OrderDTO;
import com.smart.ai.order.dto.OrderSummaryDTO;
import com.smart.common.api.PageResponse;
import feign.FeignException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class OrderQueryService {

    public static final int DISPLAY_LIMIT = 5;
    public static final int MAX_REQUESTED_LIMIT = 100;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Map<String, String> STATUS_TEXT = Map.of(
            "PENDING_PAYMENT", "待支付",
            "PAYING", "支付中",
            "PAID", "已支付",
            "SHIPPED", "已发货",
            "COMPLETED", "已完成",
            "CANCELLING", "取消中",
            "CANCELLED", "已取消"
    );
    private static final Map<String, String> AFTER_SALE_TEXT = Map.of(
            "NONE", "暂无售后",
            "PENDING", "售后审核中",
            "PARTIAL_REFUNDED", "部分退款",
            "REFUNDED", "全部退款",
            "REJECTED", "售后已拒绝"
    );

    private final OrderClient orderClient;

    public OrderQueryService(OrderClient orderClient) {
        this.orderClient = orderClient;
    }

    public OrderPageResult recent(Long memberId, int requestedLimit) {
        int queryLimit = Math.min(requestedLimit, DISPLAY_LIMIT);
        PageResponse<OrderDTO> page = orderClient.recent(memberId, queryLimit).data();
        List<OrderSummaryDTO> orders = page.records().stream().map(OrderSummaryDTO::from).toList();
        if (orders.isEmpty()) {
            return new OrderPageResult(orders, "你还没有订单，可以先到商城挑选喜欢的商品。", false);
        }
        if (requestedLimit > DISPLAY_LIMIT && page.total() > orders.size()) {
            return new OrderPageResult(
                    orders,
                    "你要查询最近" + requestedLimit + "个订单，窗口先展示最近" + orders.size()
                            + "个，完整结果请到“我的订单”页面查看。",
                    true
            );
        }
        String answer = requestedLimit > DISPLAY_LIMIT
                ? "你共有" + page.total() + "个订单，已全部展示。"
                : "为你找到最近" + orders.size() + "个订单。";
        return new OrderPageResult(orders, answer, false);
    }

    public Optional<OrderDetailResult> detail(Long memberId, Long orderId) {
        try {
            OrderDTO order = orderClient.detail(memberId, orderId).data();
            OrderSummaryDTO summary = OrderSummaryDTO.from(order);
            StringBuilder answer = new StringBuilder("订单 ")
                    .append(order.orderNo())
                    .append(" 当前状态为").append(STATUS_TEXT.getOrDefault(order.status(), order.status()))
                    .append("，金额¥").append(order.totalAmount().setScale(2))
                    .append("，共").append(order.totalQuantity()).append("件商品。")
                    .append("\n商品：").append(summary.itemSummary())
                    .append("\n下单时间：").append(order.createdAt().format(TIME_FORMAT));
            if (StringUtils.hasText(order.trackingNo())) {
                answer.append("\n物流：").append(StringUtils.hasText(order.carrier()) ? order.carrier() : "已发货")
                        .append("，运单号 ").append(order.trackingNo());
            } else {
                answer.append("\n物流：暂未发货");
            }
            answer.append("\n售后状态：").append(AFTER_SALE_TEXT.getOrDefault(order.afterSaleStatus(), order.afterSaleStatus()));
            return Optional.of(new OrderDetailResult(summary, answer.toString(), "/orders/" + order.id()));
        } catch (FeignException.NotFound exception) {
            return Optional.empty();
        }
    }

    public record OrderPageResult(List<OrderSummaryDTO> orders, String answer, boolean truncated) {
    }

    public record OrderDetailResult(OrderSummaryDTO order, String answer, String viewAllUrl) {
    }
}
