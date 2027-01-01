package com.smart.ai.chat.action;

import com.smart.ai.chat.dto.CartActionDTO;
import com.smart.ai.chat.intent.AiIntentValidationException;
import com.smart.ai.chat.intent.BusinessResult;
import com.smart.ai.chat.model.ChatIntent;
import com.smart.ai.chat.service.ChatMemoryService;
import com.smart.ai.order.OrderCartClient;
import com.smart.ai.order.dto.CartAddResultDTO;
import com.smart.ai.tool.ProductQueryService;
import com.smart.product.api.PromotionClient;
import com.smart.product.api.StorefrontProductClient;
import com.smart.product.api.dto.ProductSearchDTO;
import com.smart.product.api.dto.ProductSearchSkuDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class CartActionService {

    private static final Logger log = LoggerFactory.getLogger(CartActionService.class);
    private static final Set<String> ALLOWED_PARAMS = Set.of("productId", "keyword", "skuId", "skuKeyword", "quantity");

    private final ProductQueryService productQueryService;
    private final StorefrontProductClient storefrontProductClient;
    private final PromotionClient promotionClient;
    private final OrderCartClient orderCartClient;
    private final PendingActionService pendingActionService;
    private final ChatMemoryService chatMemoryService;

    public CartActionService(
            ProductQueryService productQueryService,
            StorefrontProductClient storefrontProductClient,
            PromotionClient promotionClient,
            OrderCartClient orderCartClient,
            PendingActionService pendingActionService,
            ChatMemoryService chatMemoryService
    ) {
        this.productQueryService = productQueryService;
        this.storefrontProductClient = storefrontProductClient;
        this.promotionClient = promotionClient;
        this.orderCartClient = orderCartClient;
        this.pendingActionService = pendingActionService;
        this.chatMemoryService = chatMemoryService;
    }

    public BusinessResult prepare(Long memberId, String conversationId, Map<String, Object> params) {
        if (!ALLOWED_PARAMS.containsAll(params.keySet())) {
            throw new AiIntentValidationException("包含不支持的加购参数");
        }
        ProductQueryService.ProductSearchResult result = findProduct(params);
        if (result.products().size() != 1) {
            return failure("请明确要加购的商品，可以输入商品名称或编号。", result.products());
        }
        ProductSearchDTO product = result.products().get(0);
        ProductSearchSkuDTO sku = selectSku(product, params);
        if (sku == null) {
            return failure("该商品有多个可选规格，请明确颜色、容量或具体 SKU。", List.of(product));
        }
        int quantity = quantity(params);
        boolean alreadyInCart = orderCartClient.get(memberId).data().items().stream()
                .anyMatch(item -> item.skuId().equals(sku.id()));
        if (alreadyInCart) {
            return failure("该商品已在购物车，请到购物车页面调整数量。", List.of(product));
        }

        BigDecimal unitPrice = currentPrice(product, sku);
        BigDecimal totalPrice = unitPrice.multiply(BigDecimal.valueOf(quantity));
        PendingCartAction action = new PendingCartAction(
                UUID.randomUUID().toString(), memberId, conversationId, product.id(), sku.id(),
                product.name(), sku.skuName(), quantity, unitPrice, totalPrice,
                product.updatedAt(), Instant.now().plus(5, ChronoUnit.MINUTES)
        );
        action.resultMessage = "请确认是否将“" + sku.skuName() + "”加入购物车，数量 "
                + quantity + " 件，合计 ¥" + totalPrice.setScale(2) + "。";
        pendingActionService.put(action);
        return new BusinessResult(
                ChatIntent.CART_ADD_PREVIEW,
                action.resultMessage,
                List.of(),
                List.of(),
                false,
                "/cart",
                toDto(action)
        );
    }

    public CartActionDTO current(Long memberId, String conversationId) {
        PendingCartAction action = pendingActionService.current(memberId, conversationId);
        return action == null ? null : toDto(action);
    }

    public CartActionDTO refresh(Long memberId, String conversationId, String actionId) {
        PendingCartAction action = pendingActionService.get(memberId, conversationId, actionId);
        if (action.status != ActionStatus.UNKNOWN) {
            return toDto(action);
        }
        return reconcile(action);
    }

    public CartActionDTO confirm(Long memberId, String conversationId, String actionId) {
        Optional<PendingCartAction> started = pendingActionService.start(memberId, conversationId, actionId);
        if (started.isEmpty()) {
            return toDto(pendingActionService.get(memberId, conversationId, actionId));
        }
        PendingCartAction action = started.get();
        try {
            ProductSearchDTO product = storefrontProductClient.getById(action.productId).data();
            if (!product.updatedAt().equals(action.productUpdatedAt)) {
                return finish(action, ActionStatus.FAILED, "商品信息已变化，请重新生成加购预览。", null);
            }
            ProductSearchSkuDTO sku = product.skus().stream()
                    .filter(candidate -> candidate.id().equals(action.skuId))
                    .findFirst()
                    .orElse(null);
            if (sku == null || !"ENABLED".equals(sku.status())) {
                return finish(action, ActionStatus.FAILED, "该商品规格已不可购买，请重新选择。", null);
            }
            BigDecimal currentPrice = currentPrice(product, sku);
            if (currentPrice.compareTo(action.unitPrice) != 0) {
                return finish(action, ActionStatus.FAILED, "商品价格已变化，请重新生成加购预览。", null);
            }
        } catch (RuntimeException exception) {
            log.warn("AI cart preflight failed: {}", exception.getClass().getSimpleName());
            return finish(action, ActionStatus.FAILED, "暂时无法确认商品状态，请重新生成加购预览。", null);
        }

        try {
            CartAddResultDTO result = orderCartClient.addOnce(
                    memberId, new OrderCartClient.AddCartRequest(action.skuId, action.quantity)
            ).data();
            String message = result.added()
                    ? "已将“" + action.skuName + "”加入购物车，数量 " + action.quantity + " 件。"
                    : "该商品已在购物车，未重复添加。";
            return finish(action, ActionStatus.SUCCEEDED, message, result.added());
        } catch (RuntimeException exception) {
            log.warn("AI cart confirmation needs reconciliation: {}", exception.getClass().getSimpleName());
            return reconcile(action);
        }
    }

    private CartActionDTO reconcile(PendingCartAction action) {
        try {
            boolean present = orderCartClient.get(action.memberId).data().items().stream()
                    .anyMatch(item -> item.skuId().equals(action.skuId));
            if (present) {
                return finish(action, ActionStatus.SUCCEEDED, "该商品已在购物车，已核对且未重复添加。", null);
            }
            return finish(action, ActionStatus.FAILED, "加购未完成，请重新生成预览。", null);
        } catch (RuntimeException exception) {
            log.warn("AI cart reconciliation failed: {}", exception.getClass().getSimpleName());
            return finish(action, ActionStatus.UNKNOWN, "加购结果暂时无法确认，请刷新结果或到购物车核对。", null);
        }
    }

    public CartActionDTO cancel(Long memberId, String conversationId, String actionId) {
        Optional<PendingCartAction> cancelled = pendingActionService.cancel(memberId, conversationId, actionId);
        PendingCartAction action = cancelled.orElseGet(() -> pendingActionService.get(memberId, conversationId, actionId));
        if (cancelled.isPresent()) {
            chatMemoryService.append(
                    memberId, conversationId,
                    new UserMessage("取消操作 " + actionId),
                    new AssistantMessage(action.resultMessage)
            );
        }
        return toDto(action);
    }

    private CartActionDTO finish(PendingCartAction action, ActionStatus status, String message, Boolean added) {
        PendingCartAction finished = pendingActionService.finish(action, status, message, added);
        chatMemoryService.append(
                finished.memberId, finished.conversationId,
                new UserMessage("确认或核对操作 " + finished.actionId),
                new AssistantMessage(finished.resultMessage)
        );
        return toDto(finished);
    }

    private ProductQueryService.ProductSearchResult findProduct(Map<String, Object> params) {
        if (params.get("productId") != null) {
            return productQueryService.getById(requiredLong(params, "productId"));
        }
        Object keyword = params.get("keyword");
        if (!(keyword instanceof String text) || !StringUtils.hasText(text)) {
            throw new AiIntentValidationException("请提供要加购的商品");
        }
        return productQueryService.search(text.trim());
    }

    private ProductSearchSkuDTO selectSku(ProductSearchDTO product, Map<String, Object> params) {
        List<ProductSearchSkuDTO> enabled = product.skus().stream()
                .filter(sku -> "ENABLED".equals(sku.status()))
                .toList();
        if (params.get("skuId") != null) {
            Long skuId = requiredLong(params, "skuId");
            return enabled.stream().filter(sku -> sku.id().equals(skuId)).findFirst().orElse(null);
        }
        String skuKeyword = params.get("skuKeyword") instanceof String text ? text.trim() : "";
        if (!skuKeyword.isEmpty()) {
            List<ProductSearchSkuDTO> matches = enabled.stream()
                    .filter(sku -> matchesSku(sku, skuKeyword))
                    .toList();
            return matches.size() == 1 ? matches.get(0) : null;
        }
        return enabled.size() == 1 ? enabled.get(0) : null;
    }

    private boolean matchesSku(ProductSearchSkuDTO sku, String keyword) {
        String normalizedKeyword = normalize(keyword);
        if (normalize(sku.skuName()).contains(normalizedKeyword)) {
            return true;
        }
        return !sku.specs().isEmpty() && sku.specs().stream()
                .allMatch(spec -> normalizedKeyword.contains(normalize(spec.value())));
    }

    private String normalize(String text) {
        return text.toLowerCase().replaceAll("[\\s/，,、-]+", "");
    }

    private int quantity(Map<String, Object> params) {
        if (params.get("quantity") == null) {
            return 1;
        }
        long quantity = requiredLong(params, "quantity");
        if (quantity > 99) {
            throw new AiIntentValidationException("单个SKU最多加购99件");
        }
        return (int) quantity;
    }

    private long requiredLong(Map<String, Object> params, String name) {
        Object value = params.get(name);
        if (value == null) {
            throw new AiIntentValidationException(name + "不能为空");
        }
        try {
            long parsed = new BigDecimal(value.toString()).longValueExact();
            if (parsed <= 0) {
                throw new AiIntentValidationException(name + "必须大于0");
            }
            return parsed;
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new AiIntentValidationException(name + "必须是正整数", exception);
        }
    }

    private BigDecimal currentPrice(ProductSearchDTO product, ProductSearchSkuDTO sku) {
        try {
            return promotionClient.getCurrentPromotion().data().products().stream()
                    .filter(promotion -> promotion.id().equals(product.id()))
                    .flatMap(promotion -> promotion.skus().stream())
                    .filter(promotionSku -> promotionSku.id().equals(sku.id()))
                    .map(promotionSku -> promotionSku.promotionPrice())
                    .findFirst()
                    .orElse(sku.price());
        } catch (RuntimeException exception) {
            return sku.price();
        }
    }

    private BusinessResult failure(String message, List<ProductSearchDTO> products) {
        return new BusinessResult(
                ChatIntent.FALLBACK, message, products, List.of(), false, "/storefront", null
        );
    }

    private CartActionDTO toDto(PendingCartAction action) {
        return new CartActionDTO(
                action.actionId,
                action.conversationId,
                action.status,
                action.resultMessage,
                action.added,
                action.productId,
                action.skuId,
                action.productName,
                action.skuName,
                action.quantity,
                action.unitPrice,
                action.totalPrice,
                action.expiresAt
        );
    }
}
