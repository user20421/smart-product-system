package com.smart.inventory.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.smart.common.api.PageResponse;
import com.smart.common.api.PageWindow;
import com.smart.common.exception.BusinessException;
import com.smart.inventory.controller.admin.request.StockAdjustRequest;
import com.smart.inventory.controller.admin.response.InventoryFlowResponse;
import com.smart.inventory.controller.admin.response.InventoryStockResponse;
import com.smart.inventory.controller.admin.response.StockAdjustResponse;
import com.smart.inventory.domain.InventoryDomainService;
import com.smart.inventory.domain.enums.InventoryOperationType;
import com.smart.inventory.domain.enums.WarehouseStatus;
import com.smart.inventory.infrastructure.mapper.InventoryFlowMapper;
import com.smart.inventory.infrastructure.mapper.InventoryStockMapper;
import com.smart.inventory.infrastructure.mapper.WarehouseMapper;
import com.smart.inventory.infrastructure.po.InventoryFlowEntity;
import com.smart.inventory.infrastructure.po.InventoryStockEntity;
import com.smart.inventory.infrastructure.po.WarehouseEntity;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class InventoryStockService {

    private final InventoryStockMapper inventoryStockMapper;
    private final InventoryFlowMapper inventoryFlowMapper;
    private final WarehouseMapper warehouseMapper;
    private final InventoryDomainService inventoryDomainService;

    public InventoryStockService(
            InventoryStockMapper inventoryStockMapper,
            InventoryFlowMapper inventoryFlowMapper,
            WarehouseMapper warehouseMapper,
            InventoryDomainService inventoryDomainService
    ) {
        this.inventoryStockMapper = inventoryStockMapper;
        this.inventoryFlowMapper = inventoryFlowMapper;
        this.warehouseMapper = warehouseMapper;
        this.inventoryDomainService = inventoryDomainService;
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryStockResponse> getStocks(
            long pageNum,
            long pageSize,
            Long warehouseId,
            Long skuId
    ) {
        PageWindow.validate(pageNum, pageSize, PageWindow.ADMIN_MAX_RESULTS);
        Page<InventoryStockEntity> page = inventoryStockMapper.selectPage(
                new Page<>(pageNum, pageSize),
                Wrappers.lambdaQuery(InventoryStockEntity.class)
                        .eq(warehouseId != null, InventoryStockEntity::getWarehouseId, warehouseId)
                        .eq(skuId != null, InventoryStockEntity::getSkuId, skuId)
                        .orderByAsc(InventoryStockEntity::getWarehouseId)
                        .orderByAsc(InventoryStockEntity::getSkuId)
        );
        return new PageResponse<>(
                page.getRecords().stream().map(InventoryStockResponse::fromEntity).toList(),
                page.getTotal(),
                page.getCurrent(),
                page.getSize(),
                page.getPages()
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryFlowResponse> getFlows(
            long pageNum,
            long pageSize,
            Long warehouseId,
            Long skuId
    ) {
        PageWindow.validate(pageNum, pageSize, PageWindow.ADMIN_MAX_RESULTS);
        LambdaQueryWrapper<InventoryFlowEntity> query = Wrappers.lambdaQuery(InventoryFlowEntity.class)
                .eq(warehouseId != null, InventoryFlowEntity::getWarehouseId, warehouseId)
                .eq(skuId != null, InventoryFlowEntity::getSkuId, skuId)
                .orderByDesc(InventoryFlowEntity::getCreatedAt)
                .orderByDesc(InventoryFlowEntity::getId);
        Page<InventoryFlowEntity> page = inventoryFlowMapper.selectPage(new Page<>(pageNum, pageSize), query);
        return new PageResponse<>(
                page.getRecords().stream().map(InventoryFlowResponse::fromEntity).toList(),
                page.getTotal(),
                page.getCurrent(),
                page.getSize(),
                page.getPages()
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public StockAdjustResponse inbound(StockAdjustRequest request, Long operatorId) {
        return adjust(request, InventoryOperationType.INBOUND, operatorId);
    }

    @Transactional(rollbackFor = Exception.class)
    public StockAdjustResponse outbound(StockAdjustRequest request, Long operatorId) {
        return adjust(request, InventoryOperationType.OUTBOUND, operatorId);
    }

    private StockAdjustResponse adjust(
            StockAdjustRequest request,
            InventoryOperationType operationType,
            Long operatorId
    ) {
        validateWarehouse(request.warehouseId());
        InventoryFlowEntity existingFlow = getFlowByRequestNo(request.requestNo());
        if (existingFlow != null) {
            inventoryDomainService.validateReplay(
                    existingFlow,
                    request.warehouseId(),
                    request.skuId(),
                    request.quantity(),
                    operationType
            );
            return StockAdjustResponse.from(
                    existingFlow,
                    getRequiredStock(request.warehouseId(), request.skuId())
            );
        }

        long changeQty = operationType == InventoryOperationType.INBOUND
                ? request.quantity()
                : -request.quantity();
        if (operationType == InventoryOperationType.INBOUND) {
            increaseStock(request, operatorId);
        } else {
            decreaseStock(request, operatorId);
        }

        InventoryStockEntity afterStock = getRequiredStock(request.warehouseId(), request.skuId());
        long beforeQty = afterStock.getAvailableQty() - changeQty;
        InventoryFlowEntity flow = new InventoryFlowEntity();
        flow.setId(IdWorker.getId());
        flow.setFlowNo("FLOW" + flow.getId());
        flow.setRequestNo(request.requestNo().trim());
        flow.setWarehouseId(request.warehouseId());
        flow.setSkuId(request.skuId());
        flow.setBizType("MANUAL");
        flow.setOperationType(operationType);
        flow.setChangeQty(changeQty);
        flow.setBeforeQty(beforeQty);
        flow.setAfterQty(afterStock.getAvailableQty());
        flow.setOperatorId(operatorId);
        flow.setRemark(StringUtils.hasText(request.remark()) ? request.remark().trim() : null);
        inventoryFlowMapper.insert(flow);
        return StockAdjustResponse.from(flow, afterStock);
    }

    private void increaseStock(StockAdjustRequest request, Long operatorId) {
        int affectedRows = inventoryStockMapper.increaseAvailable(
                request.warehouseId(), request.skuId(), request.quantity(), operatorId
        );
        if (affectedRows > 0) {
            return;
        }

        InventoryStockEntity stock = new InventoryStockEntity();
        stock.setId(IdWorker.getId());
        stock.setWarehouseId(request.warehouseId());
        stock.setSkuId(request.skuId());
        stock.setAvailableQty(request.quantity());
        stock.setLockedQty(0L);
        stock.setVersion(0);
        stock.setDeleted(0);
        try {
            inventoryStockMapper.insert(stock);
        } catch (DuplicateKeyException exception) {
            inventoryStockMapper.increaseAvailable(
                    request.warehouseId(), request.skuId(), request.quantity(), operatorId
            );
        }
    }

    private void decreaseStock(StockAdjustRequest request, Long operatorId) {
        int affectedRows = inventoryStockMapper.decreaseAvailable(
                request.warehouseId(), request.skuId(), request.quantity(), operatorId
        );
        if (affectedRows > 0) {
            return;
        }

        InventoryStockEntity stock = getRequiredStock(request.warehouseId(), request.skuId());
        throw new BusinessException(
                "INSUFFICIENT_STOCK",
                "库存不足，当前可用库存为" + stock.getAvailableQty(),
                HttpStatus.CONFLICT
        );
    }

    private InventoryStockEntity getRequiredStock(Long warehouseId, Long skuId) {
        InventoryStockEntity stock = inventoryStockMapper.selectOne(
                Wrappers.lambdaQuery(InventoryStockEntity.class)
                        .eq(InventoryStockEntity::getWarehouseId, warehouseId)
                        .eq(InventoryStockEntity::getSkuId, skuId)
        );
        if (stock == null) {
            throw new BusinessException(
                    "INVENTORY_NOT_FOUND",
                    "指定仓库中不存在该SKU的库存记录",
                    HttpStatus.NOT_FOUND
            );
        }
        return stock;
    }

    private InventoryFlowEntity getFlowByRequestNo(String requestNo) {
        return inventoryFlowMapper.selectOne(
                Wrappers.lambdaQuery(InventoryFlowEntity.class)
                        .eq(InventoryFlowEntity::getRequestNo, requestNo.trim())
        );
    }

    private void validateWarehouse(Long warehouseId) {
        WarehouseEntity warehouse = warehouseMapper.selectById(warehouseId);
        if (warehouse == null) {
            throw new BusinessException("WAREHOUSE_NOT_FOUND", "仓库不存在", HttpStatus.NOT_FOUND);
        }
        if (warehouse.getStatus() != WarehouseStatus.ENABLED) {
            throw new BusinessException("WAREHOUSE_DISABLED", "仓库已停用", HttpStatus.CONFLICT);
        }
    }
}
