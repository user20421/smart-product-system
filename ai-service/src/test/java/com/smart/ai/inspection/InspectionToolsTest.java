package com.smart.ai.inspection;

import com.smart.common.api.ApiResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InspectionToolsTest {

    @Mock
    private InventoryInspectionClient inventoryClient;
    @Mock
    private OrderInspectionClient orderClient;
    @Mock
    private CatalogInspectionClient catalogClient;
    @Mock
    private CatalogMaintenanceClient maintenanceClient;

    @Test
    void shouldUseDefaultsForAllInspections() {
        InspectionTools tools = new InspectionTools(inventoryClient, orderClient, catalogClient, maintenanceClient);
        when(maintenanceClient.reindex()).thenReturn(ApiResponse.success(new ReindexResponse(0)));

        tools.inventoryRisks(null, null);
        tools.afterSaleBacklog(null, null);
        tools.searchConsistency();
        tools.reindexProducts();

        verify(inventoryClient).risks(7, 5);
        verify(orderClient).afterSales(24, 5);
        verify(catalogClient).searchConsistency();
        verify(maintenanceClient).reindex();
    }
}
