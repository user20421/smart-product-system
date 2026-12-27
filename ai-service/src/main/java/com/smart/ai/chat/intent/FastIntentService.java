package com.smart.ai.chat.intent;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class FastIntentService {

    private static final Set<String> MEMBER_QUESTIONS = Set.of("我是谁", "我叫什么", "我的用户名", "我的账号", "你知道我是谁吗");
    private static final Set<String> ASSISTANT_QUESTIONS = Set.of("你是谁", "你叫什么", "你是做什么的", "你能做什么");
    private static final Set<String> PRODUCT_LIST_QUESTIONS = Set.of(
            "有什么商品", "商品列表", "推荐商品", "商品推荐", "最新商品", "看看商品", "有哪些商品"
    );
    private static final List<Pattern> NEGATED_RECENT_ORDER_PATTERNS = List.of(
            Pattern.compile("^不帮我查询最近的[1-9]\\d*个下单$"),
            Pattern.compile("^不帮我查询一下最近的[1-9]\\d*个下单$"),
            Pattern.compile("^不帮我查询最近的[1-9]\\d*个订单$"),
            Pattern.compile("^不帮我查询一下最近的[1-9]\\d*个订单$")
    );
    private static final List<Pattern> RECENT_ORDER_PATTERNS = List.of(
            Pattern.compile("^帮我查询一下最近的([1-9]\\d*)个下单$"),
            Pattern.compile("^帮我查询一下最近的([1-9]\\d*)个订单$"),
            Pattern.compile("^查询最近([1-9]\\d*)个订单$")
    );

    public Optional<IntentResponse> match(String text) {
        String normalized = text.replaceAll("[\\s？?。！!，,、]+", "");
        if (MEMBER_QUESTIONS.contains(normalized)) {
            return Optional.of(IntentResponse.of(1, IntentName.WHO_AM_I, Map.of()));
        }
        if (ASSISTANT_QUESTIONS.contains(normalized)) {
            return Optional.of(new IntentResponse(0, IntentName.CHAT, Map.of(),
                    "我是 Smart Product 商城的智能助手，可以陪你闲聊，也能帮你查询商品和订单信息。"));
        }
        if (PRODUCT_LIST_QUESTIONS.contains(normalized)) {
            return Optional.of(IntentResponse.of(1, IntentName.PRODUCT_LIST, Map.of()));
        }
        for (Pattern pattern : NEGATED_RECENT_ORDER_PATTERNS) {
            if (pattern.matcher(text.trim()).matches()) {
                return Optional.of(IntentResponse.of(0, IntentName.NO_ACTION, Map.of()));
            }
        }
        for (Pattern pattern : RECENT_ORDER_PATTERNS) {
            Matcher matcher = pattern.matcher(text.trim());
            if (matcher.matches()) {
                return Optional.of(IntentResponse.of(1, IntentName.ORDER_QUERY_RECENT, Map.of("limit", matcher.group(1))));
            }
        }
        return Optional.empty();
    }
}
