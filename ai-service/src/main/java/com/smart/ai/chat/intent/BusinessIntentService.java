package com.smart.ai.chat.intent;

import com.smart.ai.chat.action.CartActionService;
import com.smart.ai.chat.model.ChatIntent;
import com.smart.ai.order.OrderQueryService;
import com.smart.ai.tool.MemberProfileService;
import com.smart.ai.tool.ProductQueryService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class BusinessIntentService {

    private final MemberProfileService memberProfileService;
    private final ProductQueryService productQueryService;
    private final OrderQueryService orderQueryService;
    private final CartActionService cartActionService;

    public BusinessIntentService(
            MemberProfileService memberProfileService,
            ProductQueryService productQueryService,
            OrderQueryService orderQueryService,
            CartActionService cartActionService
    ) {
        this.memberProfileService = memberProfileService;
        this.productQueryService = productQueryService;
        this.orderQueryService = orderQueryService;
        this.cartActionService = cartActionService;
    }

    public BusinessResult handle(Long memberId, String conversationId, IntentResponse response) {
        if (response.count() == null || response.count() != 1) {
            throw new IllegalArgumentException("只允许单一业务意图");
        }
        return switch (response.intent()) {
            case WHO_AM_I -> profile(memberId, response.params());
            case PRODUCT_LIST -> productList(response.params());
            case PRODUCT_SEARCH -> productSearch(response.params());
            case PRODUCT_DETAIL -> productDetail(response.params());
            case ORDER_QUERY_RECENT -> recentOrders(memberId, response.params());
            case ORDER_QUERY_DETAIL -> orderDetail(memberId, response.params());
            case CART_ADD_PREVIEW -> cartActionService.prepare(memberId, conversationId, response.params());
            default -> throw new IllegalArgumentException("不支持的业务意图");
        };
    }

    private BusinessResult profile(Long memberId, Map<String, Object> params) {
        requireOnly(params, Set.of());
        return BusinessResult.of(ChatIntent.MEMBER_PROFILE, "你是 " + memberProfileService.getUsername(memberId) + "。");
    }

    private BusinessResult productList(Map<String, Object> params) {
        requireOnly(params, Set.of());
        ProductQueryService.ProductSearchResult result = productQueryService.search(null);
        return productResult(result, false);
    }

    private BusinessResult productSearch(Map<String, Object> params) {
        requireOnly(params, Set.of("keyword"));
        String keyword = requiredKeyword(params);
        ProductQueryService.ProductSearchResult result = productQueryService.search(keyword);
        return productResult(result, false);
    }

    private BusinessResult productDetail(Map<String, Object> params) {
        requireOnly(params, Set.of("keyword", "productId"));
        ProductQueryService.ProductSearchResult result;
        if (params.get("productId") != null) {
            result = productQueryService.getById(requiredLong(params, "productId"));
        } else {
            result = productQueryService.search(requiredKeyword(params));
        }
        return productResult(result, true);
    }

    private BusinessResult productResult(ProductQueryService.ProductSearchResult result, boolean detail) {
        String answer = productQueryService.formatAnswer(result.products(), result.total(), detail);
        ChatIntent intent = result.products().isEmpty()
                ? ChatIntent.FALLBACK
                : detail ? ChatIntent.PRODUCT_DETAIL : ChatIntent.PRODUCT_SEARCH;
        return new BusinessResult(
                intent,
                answer,
                result.products(),
                List.of(),
                result.total() > result.products().size(),
                "/storefront"
        );
    }

    private BusinessResult recentOrders(Long memberId, Map<String, Object> params) {
        requireOnly(params, Set.of("limit"));
        long requestedLimit = requiredLong(params, "limit");
        if (requestedLimit < 1 || requestedLimit > OrderQueryService.MAX_REQUESTED_LIMIT) {
            throw new IllegalArgumentException("订单查询数量必须在1到100之间");
        }
        OrderQueryService.OrderPageResult result = orderQueryService.recent(memberId, (int) requestedLimit);
        return new BusinessResult(
                ChatIntent.ORDER_SEARCH,
                result.answer(),
                List.of(),
                result.orders(),
                result.truncated(),
                "/orders"
        );
    }

    private BusinessResult orderDetail(Long memberId, Map<String, Object> params) {
        requireOnly(params, Set.of("orderId"));
        Long orderId = requiredLong(params, "orderId");
        return orderQueryService.detail(memberId, orderId)
                .map(result -> new BusinessResult(
                        ChatIntent.ORDER_DETAIL,
                        result.answer(),
                        List.of(),
                        List.of(result.order()),
                        false,
                        result.viewAllUrl()
                ))
                .orElseGet(() -> new BusinessResult(
                        ChatIntent.FALLBACK,
                        "没有找到该订单，请检查订单号，或先到“我的订单”页面选择订单。",
                        List.of(),
                        List.of(),
                        false,
                        "/orders"
                ));
    }

    private String requiredKeyword(Map<String, Object> params) {
        Object value = params.get("keyword");
        if (!(value instanceof String keyword) || !StringUtils.hasText(keyword)) {
            throw new IllegalArgumentException("商品关键词不能为空");
        }
        String normalized = keyword.trim();
        if (normalized.length() > 128) {
            throw new IllegalArgumentException("商品关键词过长");
        }
        return normalized;
    }

    private Long requiredLong(Map<String, Object> params, String name) {
        Object value = params.get(name);
        if (value == null) {
            throw new IllegalArgumentException(name + "不能为空");
        }
        try {
            BigDecimal number = new BigDecimal(value.toString());
            long parsed = number.longValueExact();
            if (parsed <= 0) {
                throw new IllegalArgumentException(name + "必须大于0");
            }
            return parsed;
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new IllegalArgumentException(name + "必须是正整数", exception);
        }
    }

    private void requireOnly(Map<String, Object> params, Set<String> allowedNames) {
        if (!allowedNames.containsAll(params.keySet())) {
            throw new IllegalArgumentException("包含不支持的参数");
        }
    }
}
