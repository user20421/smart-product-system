package com.smart.inventory.inspection;

import com.smart.inventory.infrastructure.mapper.InventoryInspectionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryInspectionService {

    private final InventoryInspectionMapper inspectionMapper;

    public InventoryInspectionService(InventoryInspectionMapper inspectionMapper) {
        this.inspectionMapper = inspectionMapper;
    }

    @Transactional(readOnly = true)
    public InventoryRiskResponse risks(int days, int limit) {
        if (days < 1 || days > 30) {
            throw new IllegalArgumentException("库存巡检窗口必须在1到30天之间");
        }
        if (limit < 1 || limit > 5) {
            throw new IllegalArgumentException("库存风险结果最多返回5条");
        }
        return new InventoryRiskResponse(days, 10, inspectionMapper.selectRisks(days, limit));
    }
}
