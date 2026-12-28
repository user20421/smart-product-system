package com.smart.ai.order;

import com.smart.ai.order.dto.OrderDTO;
import com.smart.ai.order.dto.OrderSummaryDTO;
import com.smart.common.api.PageResponse;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class OrderQueryService {

    public static final int DISPLAY_LIMIT = 5;
    public static final int MAX_REQUESTED_LIMIT = 100;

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

    public record OrderPageResult(List<OrderSummaryDTO> orders, String answer, boolean truncated) {
    }
}
