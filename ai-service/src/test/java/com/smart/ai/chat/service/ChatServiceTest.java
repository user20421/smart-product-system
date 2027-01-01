package com.smart.ai.chat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.ai.chat.action.CartActionService;
import com.smart.ai.chat.action.InMemoryPendingActionStore;
import com.smart.ai.chat.action.PendingActionService;
import com.smart.ai.chat.dto.ChatRequest;
import com.smart.ai.chat.intent.BusinessIntentService;
import com.smart.ai.chat.intent.GuideService;
import com.smart.ai.chat.intent.IntentClassificationService;
import com.smart.ai.chat.model.ChatIntent;
import com.smart.ai.order.OrderCartClient;
import com.smart.ai.order.OrderClient;
import com.smart.ai.order.OrderQueryService;
import com.smart.ai.order.dto.OrderDTO;
import com.smart.ai.order.dto.OrderItemDTO;
import com.smart.ai.tool.ProductQueryService;
import com.smart.common.api.ApiResponse;
import com.smart.common.api.PageResponse;
import com.smart.product.api.PromotionClient;
import com.smart.product.api.StorefrontProductClient;
import com.smart.product.api.dto.ProductSearchDTO;
import com.smart.product.api.dto.PromotionProductDTO;
import com.smart.product.api.dto.PromotionWindowDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private ChatModel chatModel;
    @Mock
    private StorefrontProductClient storefrontProductClient;
    @Mock
    private PromotionClient promotionClient;
    @Mock
    private OrderClient orderClient;
    @Mock
    private OrderCartClient orderCartClient;

    private ChatService chatService;
    private ChatMemoryService memoryService;

    @BeforeEach
    void setUp() {
        memoryService = new ChatMemoryService(
                TestRedisFactory.create(), new ObjectMapper(), "test:", java.time.Duration.ofMinutes(30)
        );
        ConversationContextService contextService = new ConversationContextService(
                TestRedisFactory.create(), new ObjectMapper(), "test:", java.time.Duration.ofMinutes(30)
        );
        PendingActionService pendingActionService = new PendingActionService(new InMemoryPendingActionStore());
        chatService = new ChatService(
                new IntentClassificationService(ChatClient.builder(chatModel), memoryService, contextService),
                new BusinessIntentService(
                        new ProductQueryService(storefrontProductClient, promotionClient),
                        new OrderQueryService(orderClient),
                        new CartActionService(
                                new ProductQueryService(storefrontProductClient, promotionClient),
                                storefrontProductClient, promotionClient, orderCartClient,
                                pendingActionService, memoryService
                        )
                ),
                new GuideService(),
                memoryService,
                contextService,
                pendingActionService
        );
    }

    @Test
    void shouldReturnProductAndPromotionPrice() {
        ProductSearchDTO product = product();
        when(storefrontProductClient.search(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(ApiResponse.success(new PageResponse<>(List.of(product), 1, 1, 5, 1)));
        when(promotionClient.getCurrentPromotion()).thenReturn(ApiResponse.success(
                new PromotionWindowDTO(LocalDateTime.now(), LocalDateTime.now().plusMinutes(30), List.of(
                        new PromotionProductDTO(
                                product.id(), product.spuNo(), product.name(), product.subTitle(), product.mainImage(),
                                product.categoryName(), product.brandName(), product.minPrice(), product.maxPrice(),
                                new BigDecimal("3499.30"), new BigDecimal("3849.30"), List.of()
                        )
                ))
        ));
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":1,"intent":"PRODUCT_DETAIL","params":{"keyword":"华为 Mate80"},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "帮我查一下华为 Mate80 多少钱"));

        assertEquals(ChatIntent.PRODUCT_DETAIL, response.intent());
        assertTrue(response.answer().contains("活动价"));
        assertTrue(response.answer().contains("3499.30"));
    }

    @Test
    void shouldReturnProductListThroughModel() {
        when(storefrontProductClient.search(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(ApiResponse.success(new PageResponse<>(List.of(product()), 1, 1, 5, 1)));
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":1,"intent":"PRODUCT_LIST","params":{},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "推荐商品"));

        assertEquals(ChatIntent.PRODUCT_SEARCH, response.intent());
        assertEquals(1, response.products().size());
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void shouldUseSingleModelCallForGeneralChat() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":0,"intent":"CHAT","params":{},"answer":"很高兴和你聊天。"}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "今天心情不错"));

        assertEquals(ChatIntent.GENERAL_CHAT, response.intent());
        assertEquals("很高兴和你聊天。", response.answer());
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void shouldNotQueryOrdersForNegativeRequest() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":0,"intent":"NO_ACTION","params":{},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "不帮我查询最近的3个下单"));

        assertEquals(ChatIntent.NO_ACTION, response.intent());
        verify(orderClient, never()).recent(anyLong(), anyInt());
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void shouldRejectMultipleIntents() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":2,"intent":"MULTIPLE","params":{},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "查询商品并取消订单"));

        assertEquals(ChatIntent.MULTIPLE_INTENT, response.intent());
        verify(orderClient, never()).recent(anyLong(), anyInt());
        verify(storefrontProductClient, never()).search(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldReturnRecentOrdersThroughModel() {
        when(orderClient.recent(1001L, 3)).thenReturn(ApiResponse.success(
                new PageResponse<>(List.of(order(1), order(2), order(3)), 3, 1, 3, 1)
        ));
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":1,"intent":"ORDER_QUERY_RECENT","params":{"limit":3},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "帮我查询一下最近的3个下单"));

        assertEquals(ChatIntent.ORDER_SEARCH, response.intent());
        assertEquals(3, response.orders().size());
        assertFalse(response.truncated());
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void shouldLimitLargeOrderResultAndProvidePageLink() {
        when(orderClient.recent(1001L, 5)).thenReturn(ApiResponse.success(
                new PageResponse<>(List.of(order(1), order(2), order(3), order(4), order(5)), 20, 1, 5, 4)
        ));
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":1,"intent":"ORDER_QUERY_RECENT","params":{"limit":20},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "查询最近20个订单"));

        assertEquals(ChatIntent.ORDER_SEARCH, response.intent());
        assertEquals(5, response.orders().size());
        assertTrue(response.truncated());
        assertEquals("/orders", response.viewAllUrl());
        assertTrue(response.answer().contains("最近20个订单"));
        assertTrue(response.answer().contains("最近5个"));
    }

    @Test
    void shouldMarkSmallOrderResultTruncatedWhenMoreRecordsExist() {
        when(orderClient.recent(1001L, 3)).thenReturn(ApiResponse.success(
                new PageResponse<>(List.of(order(1), order(2), order(3)), 20, 1, 3, 7)
        ));
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":1,"intent":"ORDER_QUERY_RECENT","params":{"limit":3},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "查询最近3个订单"));

        assertEquals(3, response.orders().size());
        assertTrue(response.truncated());
        assertTrue(response.answer().contains("共有20个订单"));
        assertTrue(response.answer().contains("最近3个"));
    }

    @Test
    void shouldUseStructuredContextForFollowUpQuestion() {
        ProductSearchDTO product = product();
        when(storefrontProductClient.search(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(ApiResponse.success(new PageResponse<>(List.of(product), 1, 1, 5, 1)));
        when(storefrontProductClient.getById(10000L)).thenReturn(ApiResponse.success(product));
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(modelResponse("""
                        {"count":1,"intent":"PRODUCT_DETAIL","params":{"keyword":"华为 Mate80"},"answer":null}
                        """))
                .thenReturn(modelResponse("""
                        {"count":1,"intent":"PRODUCT_DETAIL","params":{"productId":10000},"answer":null}
                        """));

        chatService.chat(1001L, new ChatRequest("conversation-1", "华为 Mate80 怎么样"));
        var response = chatService.chat(1001L, new ChatRequest("conversation-1", "它多少钱"));

        verify(chatModel, times(2)).call(any(Prompt.class));
        verify(storefrontProductClient).getById(10000L);
        assertEquals(ChatIntent.PRODUCT_DETAIL, response.intent());
    }

    @Test
    void shouldFallbackWhenNoProductMatches() {
        when(storefrontProductClient.search(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(ApiResponse.success(new PageResponse<>(List.of(), 0, 1, 5, 0)));
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":1,"intent":"PRODUCT_SEARCH","params":{"keyword":"不存在的"},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "查一下不存在的商品"));

        assertEquals(ChatIntent.FALLBACK, response.intent());
        assertTrue(response.answer().contains("没有找到"));
    }

    @Test
    void shouldFallbackForUnknownIntent() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":0,"intent":"UNKNOWN","params":{},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "帮我弄一下那个"));

        assertEquals(ChatIntent.FALLBACK, response.intent());
        assertTrue(response.answer().contains("无法确定"));
    }

    @Test
    void shouldGuideOrderOperationsToExistingPage() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":0,"intent":"GUIDE","params":{"topic":"ORDER"},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "帮我取消订单"));

        assertEquals(ChatIntent.GUIDE, response.intent());
        assertEquals("/orders", response.viewAllUrl());
        assertTrue(response.answer().contains("我的订单"));
        verify(orderClient, never()).recent(anyLong(), anyInt());
    }

    @Test
    void shouldRejectInvalidOrderLimit() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":1,"intent":"ORDER_QUERY_RECENT","params":{"limit":0},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "查询最近0个订单"));

        assertEquals(ChatIntent.FALLBACK, response.intent());
        assertTrue(response.answer().contains("大于0"));
        verify(orderClient, never()).recent(anyLong(), anyInt());
    }

    @Test
    void shouldRejectUnsupportedBusinessParamsBeforeCallingServices() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":1,"intent":"PRODUCT_SEARCH","params":{"keyword":"华为","productId":10000},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "查询商品"));

        assertEquals(ChatIntent.FALLBACK, response.intent());
        assertTrue(response.answer().contains("不支持的参数"));
        verify(storefrontProductClient, never()).search(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldRejectTextProductIdBeforeCallingServices() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":1,"intent":"CART_ADD_PREVIEW","params":{"productId":"SPU20260001","quantity":1},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "商品编号 SPU20260001 加购一件"));

        assertEquals(ChatIntent.FALLBACK, response.intent());
        assertTrue(response.answer().contains("正整数"));
        verify(storefrontProductClient, never()).search(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any());
        verify(orderCartClient, never()).addOnce(anyLong(), any());
    }

    @Test
    void shouldRejectGuideWithUnexpectedParams() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":0,"intent":"GUIDE","params":{"topic":"ORDER","url":"https://example.com"},"answer":null}
                """));

        var response = chatService.chat(1001L, new ChatRequest(null, "取消订单"));

        assertEquals(ChatIntent.FALLBACK, response.intent());
        assertNull(response.viewAllUrl());
        verify(orderClient, never()).recent(anyLong(), anyInt());
    }

    @Test
    void shouldFallbackWhenModelFails() {
        when(chatModel.call(any(Prompt.class))).thenThrow(new RuntimeException("timeout"));

        var response = chatService.chat(1001L, new ChatRequest(null, "随便聊聊"));

        assertEquals(ChatIntent.AI_UNAVAILABLE, response.intent());
        assertTrue(response.answer().contains("AI 暂时无法回答"));
    }

    @Test
    void shouldFallbackWhenModelQuotaIsExhausted() {
        byte[] body = "{\"error\":{\"code\":\"AllocationQuota.FreeTierOnly\"}}".getBytes(StandardCharsets.UTF_8);
        when(chatModel.call(any(Prompt.class))).thenThrow(
                new HttpClientErrorException(HttpStatus.FORBIDDEN, "Forbidden", body, StandardCharsets.UTF_8)
        );

        var response = chatService.chat(1001L, new ChatRequest(null, "随便聊聊"));

        assertEquals(ChatIntent.AI_UNAVAILABLE, response.intent());
        assertTrue(response.answer().contains("AI 助手当前暂时不可用"));
        assertTrue(response.answer().contains("我的订单"));
    }

    @Test
    void shouldFallbackWhenModelIsRateLimited() {
        when(chatModel.call(any(Prompt.class))).thenThrow(
                new HttpClientErrorException(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests")
        );

        var response = chatService.chat(1001L, new ChatRequest(null, "随便聊聊"));

        assertEquals(ChatIntent.AI_UNAVAILABLE, response.intent());
        assertTrue(response.answer().contains("当前请求较多"));
    }

    @Test
    void shouldClearConversationOnLogout() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("""
                {"count":0,"intent":"CHAT","params":{},"answer":"你好"}
                """));
        chatService.chat(1001L, new ChatRequest("conversation-1", "你好"));

        chatService.clearConversation(1001L, "conversation-1");

        assertTrue(memoryService.history(1001L, "conversation-1").isEmpty());
    }

    private ChatResponse modelResponse(String content) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(content))));
    }

    private ProductSearchDTO product() {
        return new ProductSearchDTO(
                10000L, "SPU20260001", "华为 Mate 80", "旗舰智能手机", null,
                1110L, "智能手机", List.of(1000L, 1100L, 1110L), 200L, "华为",
                new BigDecimal("4999.00"), new BigDecimal("5499.00"), Instant.now(), List.of()
        );
    }

    private OrderDTO order(long id) {
        return new OrderDTO(
                id, "ORD" + id, "SHIPPED", 1, new BigDecimal("4999.00"),
                LocalDateTime.of(2026, 12, 28, 1, 0),
                List.of(new OrderItemDTO("华为 Mate 80 12GB+256GB", 1))
        );
    }
}
