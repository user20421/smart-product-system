package com.smart.ai.chat.service;

import com.smart.ai.chat.dto.ChatRequest;
import com.smart.ai.chat.dto.ChatResponse;
import com.smart.ai.chat.model.ChatIntent;
import com.smart.ai.tool.MemberProfileService;
import com.smart.ai.tool.ProductQueryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    private static final SystemMessage SYSTEM_MESSAGE = new SystemMessage(
            "你是 Smart Product 商城的智能助手，使用简体中文，回答简洁友好。"
                    + "可以闲聊和提供商城使用帮助，但不要编造商品价格、库存、订单或用户信息。"
                    + "不知道的信息请明确说明，并建议用户到商城首页搜索。"
    );
    private static final Set<String> MEMBER_QUESTIONS = Set.of("我是谁", "我叫什么", "我的用户名", "我的账号", "你知道我是谁吗");
    private static final Set<String> ASSISTANT_QUESTIONS = Set.of("你是谁", "你叫什么", "你是做什么的", "你能做什么");

    private final ChatClient chatClient;
    private final ProductQueryService productQueryService;
    private final MemberProfileService memberProfileService;
    private final ChatMemoryService chatMemoryService;

    public ChatService(
            ChatClient.Builder chatClientBuilder,
            ProductQueryService productQueryService,
            MemberProfileService memberProfileService,
            ChatMemoryService chatMemoryService
    ) {
        this.chatClient = chatClientBuilder.build();
        this.productQueryService = productQueryService;
        this.memberProfileService = memberProfileService;
        this.chatMemoryService = chatMemoryService;
    }

    public ChatResponse chat(Long memberId, ChatRequest request) {
        String conversationId = StringUtils.hasText(request.conversationId())
                ? request.conversationId().trim()
                : UUID.randomUUID().toString();
        String text = request.message().trim();
        if (text.isEmpty()) {
            return respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                    "请告诉我你想咨询的内容，例如“华为 Mate 80 多少钱”。");
        }
        String normalized = text.replaceAll("[\\s？?。！!，,、]+", "");
        if (MEMBER_QUESTIONS.contains(normalized)) {
            return answerMemberProfile(memberId, conversationId, text);
        }
        if (ASSISTANT_QUESTIONS.contains(normalized)) {
            return respond(memberId, conversationId, text, ChatIntent.GENERAL_CHAT,
                    "我是 Smart Product 商城的智能助手，可以陪你闲聊，也能帮你查询商品信息。");
        }
        if (productQueryService.isProductRelated(text)) {
            return answerProductQuery(memberId, conversationId, text);
        }
        return answerGeneralChat(memberId, conversationId, text);
    }

    private ChatResponse answerMemberProfile(Long memberId, String conversationId, String text) {
        try {
            String username = memberProfileService.getUsername(memberId);
            return respond(memberId, conversationId, text, ChatIntent.MEMBER_PROFILE, "你是 " + username + "。");
        } catch (RuntimeException exception) {
            log.warn("Unable to read member profile: {}", exception.getClass().getSimpleName());
            return respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                    "暂时无法读取会员信息，请稍后重试。");
        }
    }

    private ChatResponse answerProductQuery(Long memberId, String conversationId, String text) {
        try {
            String keyword = productQueryService.extractKeyword(text);
            ProductQueryService.ProductSearchResult result = productQueryService.search(keyword);
            if (result.products().isEmpty()) {
                return respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                        productQueryService.formatAnswer(result.products(), result.total(), false));
            }
            boolean detail = productQueryService.isDetailRequest(text)
                    || (!productQueryService.isProductListRequest(text) && !keyword.isBlank());
            String answer = productQueryService.formatAnswer(result.products(), result.total(), detail);
            ChatIntent intent = detail ? ChatIntent.PRODUCT_DETAIL : ChatIntent.PRODUCT_SEARCH;
            chatMemoryService.append(memberId, conversationId, new UserMessage(text), new org.springframework.ai.chat.messages.AssistantMessage(answer));
            return new ChatResponse(conversationId, intent, answer, result.products());
        } catch (RuntimeException exception) {
            log.warn("Unable to query products: {}", exception.getClass().getSimpleName());
            return respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                    "暂时无法查询商品，请稍后重试，也可以直接到商城首页搜索。");
        }
    }

    private ChatResponse answerGeneralChat(Long memberId, String conversationId, String text) {
        try {
            List<Message> messages = new ArrayList<>();
            messages.add(SYSTEM_MESSAGE);
            messages.addAll(chatMemoryService.history(memberId, conversationId));
            messages.add(new UserMessage(text));
            String answer = chatClient.prompt().messages(messages).call().content();
            if (!StringUtils.hasText(answer)) {
                return respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                        "我暂时没想到合适的回答，可以换个问题，或者让我帮你查询商品。");
            }
            return respond(memberId, conversationId, text, ChatIntent.GENERAL_CHAT, answer);
        } catch (RuntimeException exception) {
            log.warn("AI model request failed", exception);
            return respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                    "暂时无法完成这次对话，请稍后重试。你也可以让我查询商品名称、编号或价格。");
        }
    }

    private ChatResponse respond(Long memberId, String conversationId, String text, ChatIntent intent, String answer) {
        chatMemoryService.append(memberId, conversationId, new UserMessage(text), new org.springframework.ai.chat.messages.AssistantMessage(answer));
        return new ChatResponse(conversationId, intent, answer, List.of());
    }
}
