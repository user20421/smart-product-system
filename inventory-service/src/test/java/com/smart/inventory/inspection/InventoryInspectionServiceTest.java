package com.smart.inventory.inspection;

import com.smart.inventory.infrastructure.mapper.InventoryInspectionMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryInspectionServiceTest {

    @Mock
    private InventoryInspectionMapper inspectionMapper;

    @Test
    void shouldReturnRiskWindowAndRecords() {
        InventoryRiskItem item = new InventoryRiskItem();
        item.setSkuId(20000L);
        item.setWarehouseId(1000L);
        item.setAvailableQty(12L);
        item.setOutflowQty(56L);
        item.setDailyOutflow(new BigDecimal("8.00"));
        item.setCoverageDays(new BigDecimal("1.50"));
        item.setRecommendedQty(68L);
        when(inspectionMapper.selectRisks(7, 5)).thenReturn(List.of(item));
        InventoryInspectionService service = new InventoryInspectionService(inspectionMapper);

        InventoryRiskResponse response = service.risks(7, 5);

        assertEquals(7, response.windowDays());
        assertEquals(10, response.targetCoverageDays());
        assertEquals(1, response.records().size());
        assertEquals(68L, response.records().getFirst().getRecommendedQty());
        verify(inspectionMapper).selectRisks(7, 5);
    }

    @Test
    void shouldRejectInvalidWindow() {
        InventoryInspectionService service = new InventoryInspectionService(inspectionMapper);

        assertThrows(IllegalArgumentException.class, () -> service.risks(0, 5));
        assertThrows(IllegalArgumentException.class, () -> service.risks(7, 0));
        assertThrows(IllegalArgumentException.class, () -> service.risks(7, 6));
    }
}
