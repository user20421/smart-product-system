package com.smart.ai.chat.action;

import com.smart.ai.chat.intent.BusinessResult;
import com.smart.ai.chat.model.ChatIntent;
import com.smart.ai.chat.service.ChatMemoryService;
import com.smart.ai.chat.service.TestRedisFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.ai.order.OrderCartClient;
import com.smart.ai.order.dto.CartAddResultDTO;
import com.smart.ai.order.dto.CartDTO;
import com.smart.ai.order.dto.CartItemDTO;
import com.smart.ai.tool.ProductQueryService;
import com.smart.common.api.ApiResponse;
import com.smart.common.api.PageResponse;
import com.smart.product.api.PromotionClient;
import com.smart.product.api.StorefrontProductClient;
import com.smart.product.api.dto.ProductSearchDTO;
import com.smart.product.api.dto.ProductSearchSkuDTO;
import com.smart.product.api.dto.PromotionProductDTO;
import com.smart.product.api.dto.PromotionSkuDTO;
import com.smart.product.api.dto.PromotionWindowDTO;
import com.smart.product.api.dto.SkuSpecDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartActionServiceTest {

    private static final Instant UPDATED_AT = Instant.parse("2026-12-28T01:00:00Z");

    @Mock
    private StorefrontProductClient storefrontProductClient;
    @Mock
    private PromotionClient promotionClient;
    @Mock
    private OrderCartClient orderCartClient;

    private CartActionService cartActionService;
    private PendingActionService pendingActionService;

    @BeforeEach
    void setUp() {
        pendingActionService = new PendingActionService(new InMemoryPendingActionStore());
        cartActionService = new CartActionService(
                new ProductQueryService(storefrontProductClient, promotionClient),
                storefrontProductClient,
                promotionClient,
                orderCartClient,
                pendingActionService,
                new ChatMemoryService(TestRedisFactory.create(), new ObjectMapper(), "test:", java.time.Duration.ofMinutes(30))
        );
    }

    @Test
    void shouldPrepareAndConfirmOnlyOnce() {
        stubProductSearch();
        stubEmptyCart();
        stubPromotion();
        when(storefrontProductClient.getById(10000L)).thenReturn(ApiResponse.success(product(UPDATED_AT)));
        when(orderCartClient.addOnce(anyLong(), any())).thenReturn(ApiResponse.success(
                new CartAddResultDTO(true, new CartDTO(List.of(), 1, new BigDecimal("3499.30")))
        ));

        BusinessResult preview = cartActionService.prepare(1001L, "conversation-1", Map.of(
                "keyword", "华为Mate80", "skuKeyword", "白色256GB", "quantity", 1
        ));
        assertEquals(ChatIntent.CART_ADD_PREVIEW, preview.intent());
        assertEquals(ActionStatus.PENDING, preview.action().status());
        assertEquals(new BigDecimal("3499.30"), preview.action().unitPrice());
        verify(orderCartClient, never()).addOnce(anyLong(), any());

        var confirmed = cartActionService.confirm(1001L, "conversation-1", preview.action().actionId());
        var repeated = cartActionService.confirm(1001L, "conversation-1", preview.action().actionId());

        assertEquals(ActionStatus.SUCCEEDED, confirmed.status());
        assertEquals(ActionStatus.SUCCEEDED, repeated.status());
        verify(orderCartClient, times(1)).addOnce(anyLong(), any());
    }

    @Test
    void shouldConfirmConcurrentlyOnlyOnce() throws Exception {
        stubProductSearch();
        stubEmptyCart();
        stubPromotion();
        when(storefrontProductClient.getById(10000L)).thenReturn(ApiResponse.success(product(UPDATED_AT)));
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(orderCartClient.addOnce(anyLong(), any())).thenAnswer(invocation -> {
            entered.countDown();
            assertTrue(release.await(3, TimeUnit.SECONDS));
            return ApiResponse.success(new CartAddResultDTO(true, new CartDTO(List.of(), 1, new BigDecimal("3499.30"))));
        });
        BusinessResult preview = cartActionService.prepare(1001L, "conversation-1", Map.of(
                "keyword", "华为Mate80", "skuKeyword", "白色", "quantity", 1
        ));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> cartActionService.confirm(1001L, "conversation-1", preview.action().actionId()));
            assertTrue(entered.await(3, TimeUnit.SECONDS));
            var second = cartActionService.confirm(1001L, "conversation-1", preview.action().actionId());
            assertEquals(ActionStatus.EXECUTING, second.status());
            release.countDown();
            assertEquals(ActionStatus.SUCCEEDED, first.get(3, TimeUnit.SECONDS).status());
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
        verify(orderCartClient, times(1)).addOnce(anyLong(), any());
    }

    @Test
    void shouldRequireUniqueSkuBeforeCreatingAction() {
        stubProductSearch();

        BusinessResult result = cartActionService.prepare(1001L, "conversation-1", Map.of(
                "keyword", "华为Mate80", "quantity", 1
        ));

        assertEquals(ChatIntent.FALLBACK, result.intent());
        assertNull(result.action());
        verify(orderCartClient, never()).addOnce(anyLong(), any());
    }

    @Test
    void shouldCancelWithoutAdding() {
        stubProductSearch();
        stubEmptyCart();
        stubPromotion();
        BusinessResult preview = cartActionService.prepare(1001L, "conversation-1", Map.of(
                "keyword", "华为Mate80", "skuKeyword", "白色", "quantity", 1
        ));

        var cancelled = cartActionService.cancel(1001L, "conversation-1", preview.action().actionId());

        assertEquals(ActionStatus.CANCELLED, cancelled.status());
        verify(orderCartClient, never()).addOnce(anyLong(), any());
    }

    @Test
    void shouldRejectExpiredAction() {
        PendingCartAction expired = new PendingCartAction(
                "expired-action", 1001L, "conversation-1", 10000L, 20000L,
                "华为 Mate 80", "华为 Mate 80 256GB / 白色", 1,
                new BigDecimal("3499.30"), new BigDecimal("3499.30"), UPDATED_AT,
                Instant.now().minusSeconds(1)
        );
        pendingActionService.put(expired);

        var result = cartActionService.confirm(1001L, "conversation-1", "expired-action");

        assertEquals(ActionStatus.EXPIRED, result.status());
        verify(orderCartClient, never()).addOnce(anyLong(), any());
    }

    @Test
    void shouldRejectChangedProductBeforeAdding() {
        stubProductSearch();
        stubEmptyCart();
        stubPromotion();
        BusinessResult preview = cartActionService.prepare(1001L, "conversation-1", Map.of(
                "keyword", "华为Mate80", "skuKeyword", "白色", "quantity", 1
        ));
        when(storefrontProductClient.getById(10000L)).thenReturn(ApiResponse.success(
                product(UPDATED_AT.plusSeconds(60))
        ));

        var result = cartActionService.confirm(1001L, "conversation-1", preview.action().actionId());

        assertEquals(ActionStatus.FAILED, result.status());
        verify(orderCartClient, never()).addOnce(anyLong(), any());
    }

    @Test
    void shouldNotAddWhenActionWasLost() {
        org.junit.jupiter.api.Assertions.assertThrows(
                com.smart.common.exception.BusinessException.class,
                () -> cartActionService.confirm(1001L, "conversation-1", "lost-action")
        );

        verify(orderCartClient, never()).addOnce(anyLong(), any());
    }

    @Test
    void shouldRestoreCurrentPendingAction() {
        stubProductSearch();
        stubEmptyCart();
        stubPromotion();
        BusinessResult preview = cartActionService.prepare(1001L, "conversation-1", Map.of(
                "keyword", "华为Mate80", "skuKeyword", "白色", "quantity", 1
        ));

        var restored = cartActionService.current(1001L, "conversation-1");

        assertEquals(preview.action().actionId(), restored.actionId());
        assertEquals(ActionStatus.PENDING, restored.status());
    }

    @Test
    void shouldReconcileSuccessfulAddWhenResponseFails() {
        stubProductSearch();
        stubEmptyCart();
        stubPromotion();
        when(storefrontProductClient.getById(10000L)).thenReturn(ApiResponse.success(product(UPDATED_AT)));
        BusinessResult preview = cartActionService.prepare(1001L, "conversation-1", Map.of(
                "keyword", "华为Mate80", "skuKeyword", "白色", "quantity", 1
        ));
        when(orderCartClient.addOnce(anyLong(), any())).thenThrow(new RuntimeException("timeout"));
        when(orderCartClient.get(1001L)).thenReturn(ApiResponse.success(cartWithSelectedSku()));

        var result = cartActionService.confirm(1001L, "conversation-1", preview.action().actionId());

        assertEquals(ActionStatus.SUCCEEDED, result.status());
        assertNull(result.added());
        verify(orderCartClient, times(1)).addOnce(anyLong(), any());
    }

    @Test
    void shouldFailOnlyWhenCartConfirmsItemIsAbsent() {
        stubProductSearch();
        stubEmptyCart();
        stubPromotion();
        when(storefrontProductClient.getById(10000L)).thenReturn(ApiResponse.success(product(UPDATED_AT)));
        BusinessResult preview = cartActionService.prepare(1001L, "conversation-1", Map.of(
                "keyword", "华为Mate80", "skuKeyword", "白色", "quantity", 1
        ));
        when(orderCartClient.addOnce(anyLong(), any())).thenThrow(new RuntimeException("timeout"));
        stubEmptyCart();

        var result = cartActionService.confirm(1001L, "conversation-1", preview.action().actionId());

        assertEquals(ActionStatus.FAILED, result.status());
        verify(orderCartClient, times(1)).addOnce(anyLong(), any());
    }

    @Test
    void shouldMarkUnknownAndRefreshWithoutReplayingAdd() {
        stubProductSearch();
        stubEmptyCart();
        stubPromotion();
        when(storefrontProductClient.getById(10000L)).thenReturn(ApiResponse.success(product(UPDATED_AT)));
        BusinessResult preview = cartActionService.prepare(1001L, "conversation-1", Map.of(
                "keyword", "华为Mate80", "skuKeyword", "白色", "quantity", 1
        ));
        when(orderCartClient.addOnce(anyLong(), any())).thenThrow(new RuntimeException("timeout"));
        when(orderCartClient.get(1001L)).thenThrow(new RuntimeException("cart unavailable"));

        var unknown = cartActionService.confirm(1001L, "conversation-1", preview.action().actionId());
        assertEquals(ActionStatus.UNKNOWN, unknown.status());

        org.mockito.Mockito.doReturn(ApiResponse.success(cartWithSelectedSku())).when(orderCartClient).get(1001L);
        var refreshed = cartActionService.refresh(1001L, "conversation-1", preview.action().actionId());

        assertEquals(ActionStatus.SUCCEEDED, refreshed.status());
        verify(orderCartClient, times(1)).addOnce(anyLong(), any());
    }

    private CartDTO cartWithSelectedSku() {
        return new CartDTO(
                List.of(new CartItemDTO(20000L, 1)), 1, new BigDecimal("3499.30")
        );
    }

    private void stubProductSearch() {
        when(storefrontProductClient.search(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(ApiResponse.success(new PageResponse<>(List.of(product(UPDATED_AT)), 1, 1, 5, 1)));
    }

    private void stubEmptyCart() {
        when(orderCartClient.get(1001L)).thenReturn(ApiResponse.success(
                new CartDTO(List.of(), 0, BigDecimal.ZERO)
        ));
    }

    private void stubPromotion() {
        ProductSearchDTO product = product(UPDATED_AT);
        when(promotionClient.getCurrentPromotion()).thenReturn(ApiResponse.success(
                new PromotionWindowDTO(LocalDateTime.now(), LocalDateTime.now().plusMinutes(30), List.of(
                        new PromotionProductDTO(
                                product.id(), product.spuNo(), product.name(), product.subTitle(), product.mainImage(),
                                product.categoryName(), product.brandName(), product.minPrice(), product.maxPrice(),
                                new BigDecimal("3499.30"), new BigDecimal("3849.30"),
                                List.of(new PromotionSkuDTO(
                                        20000L, "SKU-WHITE", product.skus().get(0).skuName(),
                                        new BigDecimal("4999.00"), new BigDecimal("3499.30"), null, List.of()
                                ))
                        )
                ))
        ));
    }

    private ProductSearchDTO product(Instant updatedAt) {
        return new ProductSearchDTO(
                10000L, "SPU20260001", "华为 Mate 80", "旗舰智能手机", null,
                1110L, "智能手机", List.of(1000L, 1100L, 1110L), 200L, "华为",
                new BigDecimal("4999.00"), new BigDecimal("5499.00"), updatedAt,
                List.of(
                        new ProductSearchSkuDTO(
                                20000L, "SKU-WHITE", "华为 Mate 80 256GB / 白色",
                                new BigDecimal("4999.00"), new BigDecimal("5499.00"), null, null, "ENABLED",
                                List.of(new SkuSpecDTO("容量", "256GB"), new SkuSpecDTO("颜色", "白色"))
                        ),
                        new ProductSearchSkuDTO(
                                20001L, "SKU-BLACK", "华为 Mate 80 512GB / 黑色",
                                new BigDecimal("5499.00"), new BigDecimal("5999.00"), null, null, "ENABLED",
                                List.of(new SkuSpecDTO("容量", "512GB"), new SkuSpecDTO("颜色", "黑色"))
                        )
                )
        );
    }
}
