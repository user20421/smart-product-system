package com.smart.order.assistant;

import com.smart.order.infrastructure.po.AfterSaleAssistantSettingEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AfterSalePolicyServiceTest {

    private final AfterSalePolicyService service = new AfterSalePolicyService();

    @Test
    void shouldApproveCompleteLowRiskApplication() {
        assertEquals("APPROVE", evaluate(context()).recommendation());
    }

    @Test
    void shouldRejectQuantityAboveRemaining() {
        AfterSaleReviewContext context = context();
        AfterSaleReviewItem item = context.items().getFirst();
        AfterSaleReviewItem invalid = new AfterSaleReviewItem(
                item.orderItemId(), item.skuId(), item.skuName(), 2, 1, 0, -1, item.unitPrice(),
                new BigDecimal("198.00")
        );
        context = replaceItems(context, List.of(invalid), 2, new BigDecimal("198.00"), new BigDecimal("198.00"));

        assertEquals("REJECT", evaluate(context).recommendation());
        assertEquals("AFTER_SALE_QUANTITY_EXCEEDED", evaluate(context).ruleCodes().getFirst());
    }

    @Test
    void shouldSendHighAmountAndExpiredApplicationToDifferentOutcomes() {
        AfterSaleReviewContext highAmount = replaceItems(context(), List.of(new AfterSaleReviewItem(
                1L, 10L, "商品", 1, 1, 0, 0, new BigDecimal("500.00"), new BigDecimal("500.00")
        )), 1, new BigDecimal("500.00"), new BigDecimal("500.00"));
        assertEquals("MANUAL", evaluate(highAmount).recommendation());

        AfterSaleReviewContext expired = new AfterSaleReviewContext(
                1L, "AS1", 2L, "ORD1", 3L, 0, "PENDING", "不想要了", 1, new BigDecimal("99.00"),
                "2026-12-01T00:00:00", "", 200, "COMPLETED", new BigDecimal("99.00"), "SUCCESS",
                new BigDecimal("99.00"), 0, 0, 0, context().items(), "MANUAL", "", List.of(), AssistantMode.SINGLE_AUTO,
                new BigDecimal("100.00"), 7, true
        );
        assertEquals("REJECT", evaluate(expired).recommendation());
        assertEquals("AFTER_SALE_EXPIRED", evaluate(expired).ruleCodes().getFirst());
    }

    @Test
    void shouldDefaultToManualForMissingReason() {
        AfterSaleReviewContext context = new AfterSaleReviewContext(
                1L, "AS1", 2L, "ORD1", 3L, 0, "PENDING", "", 1, new BigDecimal("99.00"),
                "2027-01-01T00:00:00", "", 1, "COMPLETED", new BigDecimal("99.00"), "SUCCESS",
                new BigDecimal("99.00"), 0, 0, 0, context().items(), "MANUAL", "", List.of(), AssistantMode.SINGLE_AUTO,
                new BigDecimal("100.00"), 7, true
        );
        assertEquals("MANUAL", evaluate(context).recommendation());
        assertTrue(evaluate(context).ruleCodes().contains("REASON_MISSING"));
    }

    @Test
    void shouldNotProcessAlreadyHandledApplication() {
        AfterSaleReviewContext context = new AfterSaleReviewContext(
                1L, "AS1", 2L, "ORD1", 3L, 0, "COMPLETED", "已完成", 1, new BigDecimal("99.00"),
                "2027-01-01T00:00:00", "", 1, "COMPLETED", new BigDecimal("99.00"), "SUCCESS",
                new BigDecimal("99.00"), 0, 0, 0, context().items(), "MANUAL", "", List.of(), AssistantMode.SINGLE_AUTO,
                new BigDecimal("100.00"), 7, true
        );
        assertEquals("NO_ACTION", evaluate(context).recommendation());
    }

    private AfterSalePolicyService.PolicyEvaluation evaluate(AfterSaleReviewContext context) {
        AfterSaleAssistantSettingEntity setting = new AfterSaleAssistantSettingEntity();
        setting.setAutoApproveMaxAmount(new BigDecimal("100.00"));
        setting.setAfterSaleMaxAgeDays(7);
        return service.evaluate(context, setting);
    }

    private AfterSaleReviewContext replaceItems(
            AfterSaleReviewContext context,
            List<AfterSaleReviewItem> items,
            int quantity,
            BigDecimal refund,
            BigDecimal payment
    ) {
        return new AfterSaleReviewContext(
                context.afterSaleId(), context.afterSaleNo(), context.orderId(), context.orderNo(), context.memberId(),
                context.afterSaleVersion(), context.afterSaleStatus(), context.reason(), quantity, refund,
                context.createdAt(), context.receivedAt(), context.ageHours(), context.orderStatus(), context.orderTotalAmount(),
                context.paymentStatus(), payment, context.memberPreviousCount(), context.memberRejectedCount(),
                context.overlappingPendingCount(), items, context.policyRecommendation(), context.rejectReason(),
                context.ruleCodes(), context.mode(), context.autoApproveMaxAmount(), context.afterSaleMaxAgeDays(),
                context.autoRejectEnabled()
        );
    }

    private AfterSaleReviewContext context() {
        AfterSaleReviewItem item = new AfterSaleReviewItem(
                1L, 10L, "测试商品", 1, 1, 0, 0, new BigDecimal("99.00"), new BigDecimal("99.00")
        );
        return new AfterSaleReviewContext(
                1L, "AS1", 2L, "ORD1", 3L, 0, "PENDING", "不想要了", 1, new BigDecimal("99.00"),
                "2027-01-01T00:00:00", "", 1, "COMPLETED", new BigDecimal("99.00"), "SUCCESS",
                new BigDecimal("99.00"), 0, 0, 0, List.of(item), "MANUAL", "", List.of(), AssistantMode.SINGLE_AUTO,
                new BigDecimal("100.00"), 7, true
        );
    }
}
