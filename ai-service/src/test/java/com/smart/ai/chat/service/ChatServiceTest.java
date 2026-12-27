package com.smart.ai.chat.service;

import com.smart.ai.chat.dto.ChatRequest;
import com.smart.ai.chat.model.ChatIntent;
import com.smart.ai.tool.MemberProfileService;
import com.smart.ai.tool.ProductQueryService;
import com.smart.common.api.ApiResponse;
import com.smart.common.api.PageResponse;
import com.smart.product.api.PromotionClient;
import com.smart.product.api.StorefrontProductClient;
import com.smart.product.api.dto.ProductSearchDTO;
import com.smart.product.api.dto.PromotionProductDTO;
import com.smart.product.api.dto.PromotionWindowDTO;
import com.smart.user.api.MemberProfileClient;
import com.smart.user.api.dto.MemberProfileDTO;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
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
    private MemberProfileClient memberProfileClient;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        chatService = new ChatService(
                ChatClient.builder(chatModel),
                new ProductQueryService(storefrontProductClient, promotionClient),
                new MemberProfileService(memberProfileClient),
                new ChatMemoryService()
        );
    }

    @Test
    void shouldAnswerCurrentUsername() {
        when(memberProfileClient.getProfile(1001L)).thenReturn(ApiResponse.success(
                new MemberProfileDTO(1001L, "deploy_user", "13900000000", "演示用户", "ENABLED", 0)
        ));

        var response = chatService.chat(1001L, new ChatRequest(null, "我是谁？"));

        assertEquals(ChatIntent.MEMBER_PROFILE, response.intent());
        assertEquals("你是 deploy_user。", response.answer());
        verify(chatModel, never()).call(any(Prompt.class));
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

        var response = chatService.chat(1001L, new ChatRequest(null, "帮我查一下华为 Mate80 多少钱"));

        assertEquals(ChatIntent.PRODUCT_DETAIL, response.intent());
        assertTrue(response.answer().contains("华为 Mate 80"));
        assertTrue(response.answer().contains("活动价"));
        assertTrue(response.answer().contains("3499.30"));
        verify(chatModel, never()).call(any(Prompt.class));
    }

    @Test
    void shouldReturnProductList() {
        when(storefrontProductClient.search(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(ApiResponse.success(new PageResponse<>(List.of(product()), 1, 1, 5, 1)));

        var response = chatService.chat(1001L, new ChatRequest(null, "有什么商品"));

        assertEquals(ChatIntent.PRODUCT_SEARCH, response.intent());
        assertEquals(1, response.products().size());
        assertTrue(response.answer().contains("华为 Mate 80"));
    }

    @Test
    void shouldUseModelForGeneralChat() {
        when(chatModel.call(any(Prompt.class))).thenReturn(modelResponse("很高兴和你聊天。"));

        var response = chatService.chat(1001L, new ChatRequest(null, "今天心情不错"));

        assertEquals(ChatIntent.GENERAL_CHAT, response.intent());
        assertEquals("很高兴和你聊天。", response.answer());
    }

    @Test
    void shouldFallbackWhenNoProductMatches() {
        when(storefrontProductClient.search(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(ApiResponse.success(new PageResponse<>(List.of(), 0, 1, 5, 0)));

        var response = chatService.chat(1001L, new ChatRequest(null, "查一下不存在的商品"));

        assertEquals(ChatIntent.FALLBACK, response.intent());
        assertTrue(response.answer().contains("没有找到"));
    }

    @Test
    void shouldFallbackWhenModelFails() {
        when(chatModel.call(any(Prompt.class))).thenThrow(new RuntimeException("timeout"));

        var response = chatService.chat(1001L, new ChatRequest(null, "随便聊聊"));

        assertEquals(ChatIntent.FALLBACK, response.intent());
        assertTrue(response.answer().contains("暂时无法"));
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
}
