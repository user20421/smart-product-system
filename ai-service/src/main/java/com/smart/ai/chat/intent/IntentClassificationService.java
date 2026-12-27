package com.smart.ai.chat.intent;

import com.smart.ai.chat.service.ChatMemoryService;
import com.smart.ai.chat.service.ConversationContextService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class IntentClassificationService {

    private static final Logger log = LoggerFactory.getLogger(IntentClassificationService.class);
    private static final SystemMessage CLASSIFIER_RULES = new SystemMessage("""
            你是商城会员 AI 的意图分类器，只输出符合要求的 JSON，不执行任何业务。
            count=0 表示不执行业务，count=1 表示一个业务意图，count=2 表示两个或更多业务意图。
            intent 只能选择 CHAT、UNKNOWN、NO_ACTION、MULTIPLE、WHO_AM_I、PRODUCT_LIST、PRODUCT_SEARCH、PRODUCT_DETAIL、ORDER_QUERY_RECENT、ORDER_QUERY_DETAIL、CART_ADD_PREVIEW。
            CHAT 用于闲聊，count=0，answer 填自然、简洁的简体中文回答。
            UNKNOWN 用于无法理解或意图不明，NO_ACTION 用于明确否定业务操作，二者 count=0，不填 answer。
            MULTIPLE 用于两个或更多业务意图，count=2，不填 answer。
            WHO_AM_I 查询当前会员用户名；PRODUCT_LIST 查询商品列表；PRODUCT_SEARCH 按 keyword 搜索商品；
            PRODUCT_DETAIL 查询商品价格或详情，params 可包含 keyword 或上下文中的 productId；
            ORDER_QUERY_RECENT 查询最近订单，params.limit 为 1 到 100 的整数；
            ORDER_QUERY_DETAIL 查询订单详情、状态、物流或售后，params.orderId 为真实订单 ID。
            CART_ADD_PREVIEW 仅用于加购，params 可包含 productId 或 keyword、skuId 或 skuKeyword、quantity（1到99，省略时为1）。
            其他修改、删除、取消、支付或售后写操作一律返回 UNKNOWN，不得编造支持。
            示例：“华为Mate80白色256GB加购一件”应返回 count=1、intent=CART_ADD_PREVIEW、
            params={"keyword":"华为Mate80","skuKeyword":"白色256GB","quantity":1}。
            params 必须是对象。除 CHAT 的 answer 外，不要生成业务数据或声称已经执行操作。
            只要用户提到具体商品名称或编号并询问价格、怎么样、详情、规格或是否值得买，就必须选择 PRODUCT_DETAIL。
            商品信息必须来自查询结果，禁止用常识评价商品，禁止编造处理器、屏幕、拍照、库存等参数。
            示例：“华为Mate80怎么样”应返回 count=1、intent=PRODUCT_DETAIL、params={"keyword":"华为Mate80"}。
            示例：“帮我看看最近三单”应返回 count=1、intent=ORDER_QUERY_RECENT、params={"limit":3}。
            示例：“不帮我查询最近的3个下单”应返回 count=0、intent=NO_ACTION、params={}，不填 answer。
            如果 recentProducts 中只有一个商品，例如 id=10000、name=华为 Mate 80，
            那么“它多少钱”应返回 count=1、intent=PRODUCT_DETAIL、params={"productId":10000}。
            最新用户消息是唯一的意图来源。近期对话和业务上下文只用于解释“它、第一个、刚才那个”等指代和保持闲聊连贯。
            不能因为历史中出现某个业务，就把它继承到最新问题。只有明确否定的操作才使用 NO_ACTION。
            无法唯一确定商品、订单或意图时返回 UNKNOWN，禁止猜测或编造 ID。
            查询数量 20 等较大但合法的数字应正常提取，不要改成多个意图，也不要拒绝。
            """);

    private final ChatClient chatClient;
    private final ChatMemoryService chatMemoryService;
    private final ConversationContextService contextService;

    public IntentClassificationService(
            ChatClient.Builder chatClientBuilder,
            ChatMemoryService chatMemoryService,
            ConversationContextService contextService
    ) {
        this.chatClient = chatClientBuilder.build();
        this.chatMemoryService = chatMemoryService;
        this.contextService = contextService;
    }

    public Optional<IntentResponse> classify(Long memberId, String conversationId, String latestMessage) {
        try {
            List<Message> messages = new ArrayList<>();
            messages.add(CLASSIFIER_RULES);
            messages.addAll(chatMemoryService.recentHistory(memberId, conversationId, 4));
            messages.add(new UserMessage("业务上下文：" + contextService.prompt(memberId, conversationId)
                    + "\n最新用户消息：" + latestMessage));
            IntentResponse response = chatClient.prompt().messages(messages).call().entity(IntentResponse.class);
            return Optional.ofNullable(response);
        } catch (RuntimeException exception) {
            log.warn("AI intent classification failed", exception);
            return Optional.empty();
        }
    }
}
