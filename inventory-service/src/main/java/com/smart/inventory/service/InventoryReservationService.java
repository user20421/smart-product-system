package com.smart.inventory.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.exception.BusinessException;
import com.smart.inventory.api.dto.InventoryAvailabilityRequest;
import com.smart.inventory.api.dto.InventoryAvailabilityResponse;
import com.smart.inventory.api.dto.InventoryReserveRequest;
import com.smart.inventory.api.dto.InventoryRestockRequest;
import com.smart.inventory.domain.InventoryDomainService;
import com.smart.inventory.domain.enums.InventoryOperationType;
import com.smart.inventory.infrastructure.mapper.InventoryFlowMapper;
import com.smart.inventory.infrastructure.mapper.InventoryStockMapper;
import com.smart.inventory.infrastructure.po.InventoryFlowEntity;
import com.smart.inventory.infrastructure.po.InventoryStockEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class InventoryReservationService {

    private static final String ORDER_BIZ_TYPE = "ORDER";

    private final InventoryStockMapper inventoryStockMapper;
    private final InventoryFlowMapper inventoryFlowMapper;
    private final InventoryDomainService inventoryDomainService;

    public InventoryReservationService(
            InventoryStockMapper inventoryStockMapper,
            InventoryFlowMapper inventoryFlowMapper,
            InventoryDomainService inventoryDomainService
    ) {
        this.inventoryStockMapper = inventoryStockMapper;
        this.inventoryFlowMapper = inventoryFlowMapper;
        this.inventoryDomainService = inventoryDomainService;
    }

    @Transactional(readOnly = true)
    public List<InventoryAvailabilityResponse> getAvailability(InventoryAvailabilityRequest request) {
        Map<Long, List<InventoryStockEntity>> stocksBySku = inventoryStockMapper.selectList(
                        Wrappers.lambdaQuery(InventoryStockEntity.class)
                                .in(InventoryStockEntity::getSkuId, request.skuIds())
                ).stream()
                .collect(Collectors.groupingBy(InventoryStockEntity::getSkuId));
        return stocksBySku.entrySet().stream()
                .map(entry -> new InventoryAvailabilityResponse(
                        entry.getKey(),
                        entry.getValue().stream().mapToLong(InventoryStockEntity::getAvailableQty).sum(),
                        entry.getValue().stream().mapToLong(InventoryStockEntity::getLockedQty).sum()
                ))
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void reserve(InventoryReserveRequest request) {
        String orderNo = request.orderNo().trim();
        String requestNo = requestNo(orderNo, request.skuId(), "R");
        InventoryFlowEntity existing = getFlow(requestNo);
        if (existing != null) {
            inventoryDomainService.validateReplay(
                    existing,
                    existing.getWarehouseId(),
                    request.skuId(),
                    request.quantity().longValue(),
                    InventoryOperationType.RESERVE
            );
            return;
        }

        InventoryStockEntity stock = inventoryStockMapper.findReservableStock(request.skuId(), request.quantity());
        if (stock == null) {
            long available = inventoryStockMapper.selectList(
                            Wrappers.lambdaQuery(InventoryStockEntity.class)
                                    .eq(InventoryStockEntity::getSkuId, request.skuId())
                    ).stream()
                    .mapToLong(InventoryStockEntity::getAvailableQty)
                    .sum();
            throw new BusinessException(
                    "INSUFFICIENT_STOCK",
                    "SKU " + request.skuId() + " 库存不足，当前可用库存为" + available,
                    HttpStatus.CONFLICT
            );
        }
        int affectedRows = inventoryStockMapper.reserveStock(
                stock.getWarehouseId(), request.skuId(), request.quantity(), request.memberId()
        );
        if (affectedRows == 0) {
            throw new BusinessException("INVENTORY_CONFLICT", "库存发生变化，请重试", HttpStatus.CONFLICT);
        }
        InventoryStockEntity afterStock = getRequiredStock(stock.getWarehouseId(), request.skuId());
        saveFlow(
                requestNo,
                orderNo,
                stock.getWarehouseId(),
                request.skuId(),
                -request.quantity().longValue(),
                request.memberId(),
                InventoryOperationType.RESERVE,
                afterStock
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void release(String orderNo) {
        for (InventoryFlowEntity reservation : getReservations(orderNo)) {
            if (getFlow(requestNo(orderNo, reservation.getSkuId(), "D")) != null) {
                continue;
            }
            long quantity = -reservation.getChangeQty();
            String requestNo = requestNo(orderNo, reservation.getSkuId(), "L");
            InventoryFlowEntity existing = getFlow(requestNo);
            if (existing != null) {
                inventoryDomainService.validateReplay(
                        existing,
                        reservation.getWarehouseId(),
                        reservation.getSkuId(),
                        quantity,
                        InventoryOperationType.RELEASE
                );
                continue;
            }
            int affectedRows = inventoryStockMapper.releaseStock(
                    reservation.getWarehouseId(), reservation.getSkuId(), quantity, reservation.getOperatorId()
            );
            if (affectedRows == 0) {
                throw new BusinessException(
                        "INVENTORY_RESERVATION_CONFLICT",
                        "库存预占记录异常，请稍后重试",
                        HttpStatus.CONFLICT
                );
            }
            InventoryStockEntity afterStock = getRequiredStock(reservation.getWarehouseId(), reservation.getSkuId());
            saveFlow(
                    requestNo,
                    orderNo,
                    reservation.getWarehouseId(),
                    reservation.getSkuId(),
                    quantity,
                    reservation.getOperatorId(),
                    InventoryOperationType.RELEASE,
                    afterStock
            );
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void deduct(String orderNo) {
        for (InventoryFlowEntity reservation : getReservations(orderNo)) {
            long quantity = -reservation.getChangeQty();
            if (getFlow(requestNo(orderNo, reservation.getSkuId(), "L")) != null) {
                throw new BusinessException(
                        "INVENTORY_RESERVATION_RELEASED",
                        "订单库存已释放，不能执行扣减",
                        HttpStatus.CONFLICT
                );
            }
            String requestNo = requestNo(orderNo, reservation.getSkuId(), "D");
            InventoryFlowEntity existing = getFlow(requestNo);
            if (existing != null) {
                inventoryDomainService.validateReplay(
                        existing,
                        reservation.getWarehouseId(),
                        reservation.getSkuId(),
                        quantity,
                        InventoryOperationType.DEDUCT
                );
                continue;
            }
            int affectedRows = inventoryStockMapper.deductLockedStock(
                    reservation.getWarehouseId(), reservation.getSkuId(), quantity, reservation.getOperatorId()
            );
            if (affectedRows == 0) {
                throw new BusinessException(
                        "INVENTORY_RESERVATION_CONFLICT",
                        "订单预占库存不足，无法完成支付",
                        HttpStatus.CONFLICT
                );
            }
            InventoryStockEntity afterStock = getRequiredStock(reservation.getWarehouseId(), reservation.getSkuId());
            saveFlow(
                    requestNo,
                    orderNo,
                    reservation.getWarehouseId(),
                    reservation.getSkuId(),
                    -quantity,
                    reservation.getOperatorId(),
                    InventoryOperationType.DEDUCT,
                    afterStock
            );
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void restock(InventoryRestockRequest request) {
        List<InventoryFlowEntity> deductions = inventoryFlowMapper.selectList(
                Wrappers.lambdaQuery(InventoryFlowEntity.class)
                        .eq(InventoryFlowEntity::getBizType, ORDER_BIZ_TYPE)
                        .eq(InventoryFlowEntity::getOperationType, InventoryOperationType.DEDUCT)
                        .eq(InventoryFlowEntity::getRemark, request.orderNo())
                        .eq(InventoryFlowEntity::getSkuId, request.skuId())
        );
        if (deductions.isEmpty()) {
            throw new BusinessException("INVENTORY_DEDUCTION_NOT_FOUND", "未找到原订单库存扣减记录", HttpStatus.CONFLICT);
        }
        Long warehouseId = deductions.get(0).getWarehouseId();
        String requestNo = request.afterSaleNo() + ":T:" + request.skuId();
        InventoryFlowEntity existing = getFlow(requestNo);
        if (existing != null) {
            inventoryDomainService.validateReplay(
                    existing, warehouseId, request.skuId(), request.quantity().longValue(), InventoryOperationType.RESTOCK
            );
            return;
        }
        if (inventoryStockMapper.lockByWarehouseAndSku(warehouseId, request.skuId()) == null) {
            throw new BusinessException("INVENTORY_NOT_FOUND", "库存记录不存在", HttpStatus.NOT_FOUND);
        }
        long deductedQuantity = deductions.stream().mapToLong(flow -> -flow.getChangeQty()).sum();
        long restockedQuantity = inventoryFlowMapper.selectList(
                        Wrappers.lambdaQuery(InventoryFlowEntity.class)
                                .eq(InventoryFlowEntity::getBizType, ORDER_BIZ_TYPE)
                                .eq(InventoryFlowEntity::getOperationType, InventoryOperationType.RESTOCK)
                                .eq(InventoryFlowEntity::getRemark, request.orderNo())
                                .eq(InventoryFlowEntity::getSkuId, request.skuId())
                ).stream()
                .mapToLong(InventoryFlowEntity::getChangeQty)
                .sum();
        if (restockedQuantity + request.quantity() > deductedQuantity) {
            throw new BusinessException("INVENTORY_RESTOCK_EXCEEDED", "累计回补数量不能超过原扣减数量", HttpStatus.CONFLICT);
        }
        if (inventoryStockMapper.increaseAvailable(
                warehouseId, request.skuId(), request.quantity().longValue(), request.memberId()
        ) == 0) {
            throw new BusinessException("INVENTORY_RESTOCK_CONFLICT", "库存回补失败，请重试", HttpStatus.CONFLICT);
        }
        InventoryStockEntity afterStock = getRequiredStock(warehouseId, request.skuId());
        saveFlow(
                requestNo,
                request.orderNo(),
                warehouseId,
                request.skuId(),
                request.quantity().longValue(),
                request.memberId(),
                InventoryOperationType.RESTOCK,
                afterStock
        );
    }

    private List<InventoryFlowEntity> getReservations(String orderNo) {
        return inventoryFlowMapper.selectList(
                Wrappers.lambdaQuery(InventoryFlowEntity.class)
                        .eq(InventoryFlowEntity::getBizType, ORDER_BIZ_TYPE)
                        .eq(InventoryFlowEntity::getOperationType, InventoryOperationType.RESERVE)
                        .eq(InventoryFlowEntity::getRemark, orderNo)
                        .orderByAsc(InventoryFlowEntity::getId)
        );
    }

    private void saveFlow(
            String requestNo,
            String orderNo,
            Long warehouseId,
            Long skuId,
            long changeQty,
            Long memberId,
            InventoryOperationType operationType,
            InventoryStockEntity afterStock
    ) {
        InventoryFlowEntity flow = new InventoryFlowEntity();
        flow.setId(IdWorker.getId());
        flow.setFlowNo("FLOW" + flow.getId());
        flow.setRequestNo(requestNo);
        flow.setWarehouseId(warehouseId);
        flow.setSkuId(skuId);
        flow.setBizType(ORDER_BIZ_TYPE);
        flow.setOperationType(operationType);
        flow.setChangeQty(changeQty);
        flow.setBeforeQty(operationType == InventoryOperationType.DEDUCT
                ? afterStock.getAvailableQty()
                : afterStock.getAvailableQty() - changeQty);
        flow.setAfterQty(afterStock.getAvailableQty());
        flow.setOperatorId(memberId);
        flow.setRemark(orderNo);
        inventoryFlowMapper.insert(flow);
    }

    private InventoryFlowEntity getFlow(String requestNo) {
        return inventoryFlowMapper.selectOne(
                Wrappers.lambdaQuery(InventoryFlowEntity.class).eq(InventoryFlowEntity::getRequestNo, requestNo)
        );
    }

    private InventoryStockEntity getRequiredStock(Long warehouseId, Long skuId) {
        InventoryStockEntity stock = inventoryStockMapper.selectOne(
                Wrappers.lambdaQuery(InventoryStockEntity.class)
                        .eq(InventoryStockEntity::getWarehouseId, warehouseId)
                        .eq(InventoryStockEntity::getSkuId, skuId)
        );
        if (stock == null) {
            throw new BusinessException("INVENTORY_NOT_FOUND", "库存记录不存在", HttpStatus.NOT_FOUND);
        }
        return stock;
    }

    private String requestNo(String orderNo, Long skuId, String operation) {
        return orderNo + ":" + operation + ":" + skuId;
    }
}
