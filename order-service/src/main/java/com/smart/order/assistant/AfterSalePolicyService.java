package com.smart.order.assistant;

import com.smart.order.domain.enums.AfterSaleStatus;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.po.AfterSaleAssistantSettingEntity;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class AfterSalePolicyService {

    public PolicyEvaluation evaluate(AfterSaleReviewContext context, AfterSaleAssistantSettingEntity setting) {
        List<String> codes = new ArrayList<>();
        if (!AfterSaleStatus.PENDING.getCode().equals(context.afterSaleStatus())) {
            return new PolicyEvaluation("NO_ACTION", "申请已由其他审核流程处理", List.of("ALREADY_HANDLED"));
        }
        if (!OrderStatus.COMPLETED.getCode().equals(context.orderStatus())) {
            return new PolicyEvaluation("REJECT", "订单尚未确认收货，不符合售后条件", List.of("ORDER_NOT_COMPLETED"));
        }
        if (!"SUCCESS".equals(context.paymentStatus()) || context.paymentAmount() == null) {
            return new PolicyEvaluation("REJECT", "没有有效的支付成功记录", List.of("PAYMENT_NOT_SUCCESSFUL"));
        }
        if (context.refundAmount() == null || context.refundAmount().compareTo(BigDecimal.ZERO) <= 0
                || context.totalQuantity() == null || context.totalQuantity() <= 0) {
            return new PolicyEvaluation("REJECT", "退款金额或数量无效", List.of("INVALID_REFUND"));
        }
        BigDecimal itemTotal = BigDecimal.ZERO;
        int itemQuantity = 0;
        for (AfterSaleReviewItem item : context.items()) {
            if (item.requestedQuantity() == null || item.requestedQuantity() <= 0
                    || item.requestedQuantity() > item.orderedQuantity() - item.otherCommittedQuantity()) {
                return new PolicyEvaluation("REJECT", "申请数量超过当前可退数量", List.of("AFTER_SALE_QUANTITY_EXCEEDED"));
            }
            BigDecimal expected = item.unitPrice().multiply(BigDecimal.valueOf(item.requestedQuantity()));
            if (expected.compareTo(item.refundAmount()) != 0) {
                return new PolicyEvaluation("REJECT", "订单快照与退款明细不一致", List.of("REFUND_ITEM_MISMATCH"));
            }
            itemTotal = itemTotal.add(item.refundAmount());
            itemQuantity += item.requestedQuantity();
        }
        if (context.items().isEmpty() || itemTotal.compareTo(context.refundAmount()) != 0
                || itemQuantity != context.totalQuantity()) {
            return new PolicyEvaluation("REJECT", "退款汇总与申请明细不一致", List.of("REFUND_TOTAL_MISMATCH"));
        }
        if (context.refundAmount().compareTo(context.paymentAmount()) > 0) {
            return new PolicyEvaluation("REJECT", "退款金额超过支付金额", List.of("REFUND_EXCEEDS_PAYMENT"));
        }
        if (context.ageHours() > setting.getAfterSaleMaxAgeDays() * 24L) {
            return new PolicyEvaluation("REJECT", "申请已超过当前配置的售后审核期限", List.of("AFTER_SALE_EXPIRED"));
        }
        if (context.overlappingPendingCount() > 0) {
            codes.add("OVERLAPPING_PENDING");
            return new PolicyEvaluation("MANUAL", "同一订单还有其他待审核申请，需要人工核对", codes);
        }
        if (context.refundAmount().compareTo(setting.getAutoApproveMaxAmount()) > 0) {
            codes.add("HIGH_AMOUNT");
            return new PolicyEvaluation("MANUAL", "退款金额超过自动通过上限", codes);
        }
        if (context.reason() == null || context.reason().isBlank()) {
            codes.add("REASON_MISSING");
            return new PolicyEvaluation("MANUAL", "用户未填写退款理由，需要人工确认", codes);
        }
        codes.add("POLICY_APPROVE_ELIGIBLE");
        return new PolicyEvaluation("APPROVE", "订单、支付、金额、数量和售后期限均符合自动通过策略", codes);
    }

    public record PolicyEvaluation(String recommendation, String reason, List<String> ruleCodes) {
    }
}
