package com.smart.ai.chat.action;

import java.math.BigDecimal;
import java.time.Instant;

public class PendingCartAction {

    public final String actionId;
    public final Long memberId;
    public final String conversationId;
    public final Long productId;
    public final Long skuId;
    public final String productName;
    public final String skuName;
    public final int quantity;
    public final BigDecimal unitPrice;
    public final BigDecimal totalPrice;
    public final Instant productUpdatedAt;
    public final Instant expiresAt;
    public volatile ActionStatus status;
    public volatile String resultMessage;
    public volatile Boolean added;

    public PendingCartAction(
            String actionId,
            Long memberId,
            String conversationId,
            Long productId,
            Long skuId,
            String productName,
            String skuName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal totalPrice,
            Instant productUpdatedAt,
            Instant expiresAt
    ) {
        this.actionId = actionId;
        this.memberId = memberId;
        this.conversationId = conversationId;
        this.productId = productId;
        this.skuId = skuId;
        this.productName = productName;
        this.skuName = skuName;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.totalPrice = totalPrice;
        this.productUpdatedAt = productUpdatedAt;
        this.expiresAt = expiresAt;
        this.status = ActionStatus.PENDING;
        this.resultMessage = "请确认是否加购该商品。";
    }
}
