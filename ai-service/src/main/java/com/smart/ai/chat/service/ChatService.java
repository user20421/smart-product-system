package com.smart.ai.chat.service;

import com.smart.ai.chat.dto.ChatRequest;
import com.smart.ai.chat.dto.ChatResponse;
import com.smart.ai.chat.intent.BusinessIntentService;
import com.smart.ai.chat.intent.BusinessResult;
import com.smart.ai.chat.intent.FastIntentService;
import com.smart.ai.chat.intent.IntentClassificationService;
import com.smart.ai.chat.intent.IntentName;
import com.smart.ai.chat.intent.IntentResponse;
import com.smart.ai.chat.action.PendingActionService;
import com.smart.ai.chat.intent.IntentValidator;
import com.smart.ai.chat.model.ChatIntent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private final FastIntentService fastIntentService;
    private final IntentClassificationService classificationService;
    private final BusinessIntentService businessIntentService;
    private final ChatMemoryService chatMemoryService;
    private final ConversationContextService contextService;
    private final PendingActionService pendingActionService;

    public ChatService(
            FastIntentService fastIntentService,
            IntentClassificationService classificationService,
            BusinessIntentService businessIntentService,
            ChatMemoryService chatMemoryService,
            ConversationContextService contextService,
            PendingActionService pendingActionService
    ) {
        this.fastIntentService = fastIntentService;
        this.classificationService = classificationService;
        this.businessIntentService = businessIntentService;
        this.chatMemoryService = chatMemoryService;
        this.contextService = contextService;
        this.pendingActionService = pendingActionService;
    }

    public ChatResponse chat(Long memberId, ChatRequest request) {
        String conversationId = request.conversationId() == null || request.conversationId().isBlank()
                ? UUID.randomUUID().toString()
                : request.conversationId().trim();
        String text = request.message().trim();
        if (text.isEmpty()) {
            return respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                    "请告诉我你想咨询的内容，例如“华为 Mate 80 多少钱”。");
        }

        Optional<IntentResponse> matched = fastIntentService.match(text);
        if (matched.isEmpty()) {
            matched = contextService.uniqueProductIdFor(memberId, conversationId, text)
                    .map(productId -> IntentResponse.of(1, IntentName.PRODUCT_DETAIL, Map.of("productId", productId)));
        }
        IntentResponse intent = matched
                .orElseGet(() -> classificationService.classify(memberId, conversationId, text).orElse(null));
        if (intent == null) {
            return respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                    "暂时无法完成这次对话，请稍后重试。你也可以让我查询商品或订单。");
        }
        if (!IntentValidator.hasValidStructure(intent)) {
            return respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                    "我暂时无法确定你的意思，请补充具体操作或查询对象。");
        }
        if (intent.count() == 2) {
            return respond(memberId, conversationId, text, ChatIntent.MULTIPLE_INTENT,
                    "检测到多个业务意图，请一次只发送一个指令。");
        }
        if (intent.count() == 0) {
            return switch (intent.intent()) {
                case CHAT -> respond(memberId, conversationId, text, ChatIntent.GENERAL_CHAT, intent.answer());
                case NO_ACTION -> respond(memberId, conversationId, text, ChatIntent.NO_ACTION,
                        "好的，不执行这项操作。");
                default -> respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                        "我暂时无法确定你的意思，请补充具体操作或查询对象。");
            };
        }

        try {
            BusinessResult result = businessIntentService.handle(memberId, conversationId, intent);
            contextService.remember(memberId, conversationId, result.intent(), result.products(), result.orders());
            chatMemoryService.append(memberId, conversationId, new UserMessage(text), new AssistantMessage(result.answer()));
            return new ChatResponse(
                    conversationId,
                    result.intent(),
                    result.answer(),
                    result.products(),
                    result.orders(),
                    result.truncated(),
                    result.viewAllUrl(),
                    result.action()
            );
        } catch (RuntimeException exception) {
            log.warn("Business intent execution failed: {}", exception.getClass().getSimpleName());
            return respond(memberId, conversationId, text, ChatIntent.FALLBACK,
                    "暂时无法查询相关信息，请检查输入或稍后重试。");
        }
    }

    public void clearConversation(Long memberId, String conversationId) {
        chatMemoryService.clear(memberId, conversationId);
        contextService.clear(memberId, conversationId);
        pendingActionService.cancelForConversation(memberId, conversationId);
    }

    private ChatResponse respond(Long memberId, String conversationId, String text, ChatIntent intent, String answer) {
        chatMemoryService.append(memberId, conversationId, new UserMessage(text), new AssistantMessage(answer));
        return new ChatResponse(conversationId, intent, answer, List.of(), List.of(), false, null, null);
    }
}
