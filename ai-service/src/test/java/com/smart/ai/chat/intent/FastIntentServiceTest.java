package com.smart.ai.chat.intent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FastIntentServiceTest {

    private final FastIntentService fastIntentService = new FastIntentService();

    @Test
    void shouldMatchOnlyCompleteOrderTemplate() {
        var response = fastIntentService.match("帮我查询一下最近的3个下单").orElseThrow();

        assertEquals(IntentName.ORDER_QUERY_RECENT, response.intent());
        assertEquals("3", response.params().get("limit"));
        var negative = fastIntentService.match("不帮我查询最近的3个下单").orElseThrow();
        assertEquals(IntentName.NO_ACTION, negative.intent());
        assertTrue(negative.params().isEmpty());
        assertTrue(fastIntentService.match("帮我查询一下最近的三个下单").isEmpty());
        assertTrue(fastIntentService.match("顺便帮我查询一下最近的3个下单").isEmpty());
    }
}
