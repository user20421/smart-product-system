package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.smart.common.exception.BusinessException;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.mapper.PaymentRecordMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import com.smart.order.infrastructure.po.PaymentRecordEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class PaymentPersistenceService {

    private final OrderMapper orderMapper;
    private final PaymentRecordMapper paymentRecordMapper;

    public PaymentPersistenceService(OrderMapper orderMapper, PaymentRecordMapper paymentRecordMapper) {
        this.orderMapper = orderMapper;
        this.paymentRecordMapper = paymentRecordMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void completePayment(OrderEntity order, String requestNo) {
        order.setStatus(OrderStatus.PAID);
        order.setPaidAt(LocalDateTime.now());
        if (orderMapper.updateById(order) == 0) {
            throw new BusinessException("ORDER_VERSION_CONFLICT", "订单已被修改，请刷新后重试", HttpStatus.CONFLICT);
        }

        PaymentRecordEntity payment = new PaymentRecordEntity();
        payment.setId(IdWorker.getId());
        payment.setPaymentNo("PAY" + payment.getId());
        payment.setOrderId(order.getId());
        payment.setMemberId(order.getMemberId());
        payment.setOrderNo(order.getOrderNo());
        payment.setRequestNo(requestNo);
        payment.setAmount(order.getTotalAmount());
        payment.setChannel("SIMULATED");
        payment.setStatus("SUCCESS");
        paymentRecordMapper.insert(payment);
    }
}
