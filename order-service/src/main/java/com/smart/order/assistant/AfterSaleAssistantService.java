package com.smart.order.assistant;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.exception.BusinessException;
import com.smart.order.domain.enums.AfterSaleStatus;
import com.smart.order.infrastructure.mapper.AfterSaleAssistantSettingMapper;
import com.smart.order.infrastructure.mapper.AfterSaleItemMapper;
import com.smart.order.infrastructure.mapper.AfterSaleItemQuantity;
import com.smart.order.infrastructure.mapper.AfterSaleMapper;
import com.smart.order.infrastructure.mapper.OrderItemMapper;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.mapper.PaymentRecordMapper;
import com.smart.order.infrastructure.mapper.RefundRecordMapper;
import com.smart.order.infrastructure.po.AfterSaleAssistantSettingEntity;
import com.smart.order.infrastructure.po.AfterSaleEntity;
import com.smart.order.infrastructure.po.AfterSaleItemEntity;
import com.smart.order.infrastructure.po.OrderEntity;
import com.smart.order.infrastructure.po.OrderItemEntity;
import com.smart.order.infrastructure.po.PaymentRecordEntity;
import com.smart.order.infrastructure.po.RefundRecordEntity;
import com.smart.order.service.AfterSaleService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AfterSaleAssistantService {

    private static final Long SETTING_ID = 1L;
    private static final Set<AfterSaleStatus> COMMITTED_STATUSES = Set.of(
            AfterSaleStatus.PENDING, AfterSaleStatus.APPROVED, AfterSaleStatus.COMPLETED
    );

    private final AfterSaleMapper afterSaleMapper;
    private final AfterSaleItemMapper afterSaleItemMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final RefundRecordMapper refundRecordMapper;
    private final AfterSaleAssistantSettingMapper settingMapper;
    private final AfterSalePolicyService policyService;
    private final AfterSaleService afterSaleService;
    private final AfterSaleReviewAuditService auditService;

    public AfterSaleAssistantService(
            AfterSaleMapper afterSaleMapper,
            AfterSaleItemMapper afterSaleItemMapper,
            OrderMapper orderMapper,
            OrderItemMapper orderItemMapper,
            PaymentRecordMapper paymentRecordMapper,
            RefundRecordMapper refundRecordMapper,
            AfterSaleAssistantSettingMapper settingMapper,
            AfterSalePolicyService policyService,
            AfterSaleService afterSaleService,
            AfterSaleReviewAuditService auditService
    ) {
        this.afterSaleMapper = afterSaleMapper;
        this.afterSaleItemMapper = afterSaleItemMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.refundRecordMapper = refundRecordMapper;
        this.settingMapper = settingMapper;
        this.policyService = policyService;
        this.afterSaleService = afterSaleService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public AfterSaleReviewContext context(Long afterSaleId) {
        AfterSaleEntity afterSale = requiredAfterSale(afterSaleId);
        OrderEntity order = orderMapper.selectById(afterSale.getOrderId());
        List<AfterSaleItemEntity> afterSaleItems = afterSaleItemMapper.selectList(
                Wrappers.lambdaQuery(AfterSaleItemEntity.class)
                        .eq(AfterSaleItemEntity::getAfterSaleId, afterSaleId)
                        .orderByAsc(AfterSaleItemEntity::getId)
        );
        Map<Long, OrderItemEntity> orderItems = afterSaleItems.isEmpty()
                ? Map.of()
                : orderItemMapper.selectByIds(afterSaleItems.stream().map(AfterSaleItemEntity::getOrderItemId).toList())
                        .stream().collect(Collectors.toMap(OrderItemEntity::getId, Function.identity()));
        Map<Long, Integer> committed = afterSaleItemMapper.selectCommittedByOrderId(afterSale.getOrderId())
                .stream().collect(Collectors.toMap(AfterSaleItemQuantity::orderItemId, AfterSaleItemQuantity::quantity));
        List<AfterSaleReviewItem> items = afterSaleItems.stream()
                .map(item -> reviewItem(afterSale, item, orderItems.get(item.getOrderItemId()), committed))
                .toList();
        PaymentRecordEntity payment = paymentRecordMapper.selectOne(
                Wrappers.lambdaQuery(PaymentRecordEntity.class).eq(PaymentRecordEntity::getOrderId, afterSale.getOrderId())
        );
        List<AfterSaleEntity> orderHistory = afterSaleMapper.selectList(
                Wrappers.lambdaQuery(AfterSaleEntity.class).eq(AfterSaleEntity::getOrderId, afterSale.getOrderId())
        );
        long overlappingPending = orderHistory.stream()
                .filter(item -> !item.getId().equals(afterSaleId) && item.getStatus() == AfterSaleStatus.PENDING)
                .count();
        long memberPrevious = Math.max(0, afterSaleMapper.selectCount(
                Wrappers.lambdaQuery(AfterSaleEntity.class).eq(AfterSaleEntity::getMemberId, afterSale.getMemberId())
        ) - 1);
        long memberRejected = afterSaleMapper.selectCount(
                Wrappers.lambdaQuery(AfterSaleEntity.class)
                        .eq(AfterSaleEntity::getMemberId, afterSale.getMemberId())
                        .eq(AfterSaleEntity::getStatus, AfterSaleStatus.REJECTED)
        );
        AfterSaleAssistantSettingEntity setting = requiredSetting();
        AfterSaleReviewContext base = new AfterSaleReviewContext(
                afterSale.getId(), afterSale.getAfterSaleNo(), afterSale.getOrderId(), afterSale.getOrderNo(),
                afterSale.getMemberId(), afterSale.getVersion(), afterSale.getStatus().getCode(),
                afterSale.getReason() == null ? "" : afterSale.getReason(), afterSale.getTotalQuantity(),
                afterSale.getRefundAmount(), text(afterSale.getCreatedAt()), text(order.getReceivedAt()),
                Math.max(0, Duration.between(afterSale.getCreatedAt(), LocalDateTime.now()).toHours()),
                order.getStatus().getCode(), order.getTotalAmount() == null ? BigDecimal.ZERO : order.getTotalAmount(),
                payment == null ? "" : payment.getStatus(),
                payment == null || payment.getAmount() == null ? BigDecimal.ZERO : payment.getAmount(),
                memberPrevious, memberRejected, overlappingPending, items,
                "MANUAL", "", List.of(), setting.getMode(), setting.getAutoApproveMaxAmount(),
                setting.getAfterSaleMaxAgeDays(), setting.getAutoRejectEnabled()
        );
        AfterSalePolicyService.PolicyEvaluation evaluation = policyService.evaluate(base, setting);
        return new AfterSaleReviewContext(
                base.afterSaleId(), base.afterSaleNo(), base.orderId(), base.orderNo(), base.memberId(),
                base.afterSaleVersion(), base.afterSaleStatus(), base.reason(), base.totalQuantity(), base.refundAmount(),
                base.createdAt(), base.receivedAt(), base.ageHours(), base.orderStatus(), base.orderTotalAmount(),
                base.paymentStatus(), base.paymentAmount(), base.memberPreviousCount(), base.memberRejectedCount(),
                base.overlappingPendingCount(), base.items(), evaluation.recommendation(), evaluation.reason(),
                evaluation.ruleCodes(), base.mode(), base.autoApproveMaxAmount(), base.afterSaleMaxAgeDays(),
                base.autoRejectEnabled()
        );
    }

    public AssistantSettingResponse settings() {
        return toResponse(requiredSetting());
    }

    @Transactional(readOnly = true)
    public AfterSaleAutomaticStatisticsResponse automaticStatistics() {
        AssistantMode mode = requiredSetting().getMode();
        long pending = afterSaleMapper.selectCount(Wrappers.lambdaQuery(AfterSaleEntity.class)
                .eq(AfterSaleEntity::getStatus, AfterSaleStatus.PENDING));
        Map<String, Long> counts = auditService.automaticDailyStatusCounts().stream()
                .collect(Collectors.toMap(item -> item.status(), item -> item.count()));
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        long failed = counts.getOrDefault("FAILED", 0L) + counts.getOrDefault("UNKNOWN", 0L)
                + counts.getOrDefault("EXPIRED", 0L);
        return new AfterSaleAutomaticStatisticsResponse(
                mode.getCode(), pending, total, counts.getOrDefault("SUCCEEDED", 0L),
                counts.getOrDefault("WAITING_ADMIN", 0L), failed
        );
    }

    @Transactional(readOnly = true)
    public List<Long> pendingAutomatic(int limit, AssistantMode mode) {
        if (limit < 1 || limit > 20) {
            throw new IllegalArgumentException("自动任务批量大小必须在 1 到 20 之间");
        }
        if (mode != AssistantMode.PREVIEW && mode != AssistantMode.ALL_AUTO) {
            throw new IllegalArgumentException("当前模式不支持自动领取");
        }
        return auditService.pendingAutomatic(limit, mode);
    }

    @Transactional(rollbackFor = Exception.class)
    public AssistantSettingResponse updateSettings(Long adminId, UpdateAssistantSettingRequest request) {
        AfterSaleAssistantSettingEntity setting = requiredSetting();
        if (!setting.getVersion().equals(request.version())) {
            throw conflict("配置已被其他管理员修改，请刷新后重试");
        }
        setting.setMode(request.mode());
        setting.setAutoApproveMaxAmount(request.autoApproveMaxAmount());
        setting.setAfterSaleMaxAgeDays(request.afterSaleMaxAgeDays());
        setting.setAutoRejectEnabled(request.autoRejectEnabled());
        setting.setUpdatedAt(LocalDateTime.now());
        setting.setUpdatedBy(adminId);
        if (settingMapper.updateById(setting) == 0) {
            throw conflict("配置已被其他管理员修改，请刷新后重试");
        }
        return toResponse(requiredSetting());
    }

    public AfterSaleReviewResult execute(AfterSaleReviewExecutionRequest request) {
        AfterSaleEntity current = requiredAfterSale(request.afterSaleId());
        if (request.decision().equals("REJECT") && current.getStatus() == AfterSaleStatus.REJECTED
                || request.decision().equals("APPROVE") && current.getStatus() == AfterSaleStatus.COMPLETED) {
            return result(current.getId());
        }
        if (request.decision().equals("APPROVE") && current.getStatus() == AfterSaleStatus.APPROVED) {
            afterSaleService.approve(current.getId());
            return result(current.getId());
        }
        if (!current.getVersion().equals(request.expectedVersion())) {
            throw conflict("售后申请已变化，请重新审核");
        }
        if (request.automatic()) {
            if (!Set.of(AssistantMode.SINGLE_AUTO, AssistantMode.ALL_AUTO).contains(requiredSetting().getMode())) {
                throw conflict("自动审核模式已关闭，本次未执行");
            }
            String recommendation = context(current.getId()).policyRecommendation();
            if (!recommendation.equals(request.decision())) {
                throw conflict("当前审核规则已变化，本次自动操作未执行");
            }
        }
        if (request.decision().equals("APPROVE")) {
            afterSaleService.approveReviewed(current.getId(), request.expectedVersion());
        } else {
            afterSaleService.rejectReviewed(current.getId(), request.expectedVersion());
        }
        return result(current.getId());
    }

    @Transactional(readOnly = true)
    public AfterSaleReviewResult result(Long afterSaleId) {
        AfterSaleEntity afterSale = requiredAfterSale(afterSaleId);
        RefundRecordEntity refund = refundRecordMapper.selectOne(
                Wrappers.lambdaQuery(RefundRecordEntity.class).eq(RefundRecordEntity::getAfterSaleId, afterSaleId)
        );
        return new AfterSaleReviewResult(
                afterSale.getId(), afterSale.getAfterSaleNo(), afterSale.getStatus().getCode(), afterSale.getVersion(),
                afterSale.getRefundAmount(), refund == null ? "" : refund.getStatus(),
                refund == null ? "" : refund.getRefundNo(), text(afterSale.getCompletedAt())
        );
    }

    public void audit(Long adminId, AfterSaleReviewAuditRequest request) {
        auditService.record(adminId, request);
    }

    public List<AfterSaleReviewAuditResponse> auditRecords(String reviewId, Long adminId) {
        return auditService.list(reviewId, adminId);
    }

    private AfterSaleReviewItem reviewItem(
            AfterSaleEntity afterSale,
            AfterSaleItemEntity item,
            OrderItemEntity orderItem,
            Map<Long, Integer> committed
    ) {
        int committedQuantity = committed.getOrDefault(item.getOrderItemId(), 0);
        int currentCommitted = COMMITTED_STATUSES.contains(afterSale.getStatus()) ? item.getQuantity() : 0;
        int otherCommitted = Math.max(0, committedQuantity - currentCommitted);
        int orderedQuantity = orderItem == null || orderItem.getQuantity() == null ? 0 : orderItem.getQuantity();
        return new AfterSaleReviewItem(
                item.getOrderItemId(), item.getSkuId(), orderItem == null ? "" : orderItem.getSkuName(),
                item.getQuantity(), orderedQuantity, otherCommitted,
                orderedQuantity - otherCommitted - item.getQuantity(),
                orderItem == null || orderItem.getUnitPrice() == null ? BigDecimal.ZERO : orderItem.getUnitPrice(),
                item.getRefundAmount()
        );
    }

    private AfterSaleEntity requiredAfterSale(Long id) {
        AfterSaleEntity afterSale = afterSaleMapper.selectById(id);
        if (afterSale == null) {
            throw new BusinessException("AFTER_SALE_NOT_FOUND", "售后申请不存在", HttpStatus.NOT_FOUND);
        }
        return afterSale;
    }

    private AfterSaleAssistantSettingEntity requiredSetting() {
        AfterSaleAssistantSettingEntity setting = settingMapper.selectById(SETTING_ID);
        if (setting == null) {
            throw new IllegalStateException("售后助手配置不存在");
        }
        return setting;
    }

    private AssistantSettingResponse toResponse(AfterSaleAssistantSettingEntity setting) {
        return new AssistantSettingResponse(
                setting.getId(), setting.getMode(), setting.getAutoApproveMaxAmount(),
                setting.getAfterSaleMaxAgeDays(), setting.getAutoRejectEnabled(), setting.getVersion(), setting.getUpdatedAt()
        );
    }

    private String text(LocalDateTime value) {
        return value == null ? "" : value.toString();
    }

    private BusinessException conflict(String message) {
        return new BusinessException("AFTER_SALE_REVIEW_CONFLICT", message, HttpStatus.CONFLICT);
    }
}
