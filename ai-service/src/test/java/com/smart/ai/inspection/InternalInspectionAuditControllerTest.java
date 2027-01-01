package com.smart.ai.inspection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class InternalInspectionAuditControllerTest {

    @Mock
    private CatalogMaintenanceClient maintenanceClient;

    @Test
    void shouldForwardAuditAndAdminIdToCatalog() {
        InternalInspectionAuditController controller = new InternalInspectionAuditController(maintenanceClient);
        InspectionAuditRequest request = new InspectionAuditRequest(
                "action-1", "REINDEX", "EXECUTING", "执行中", Map.of(), Map.of(),
                "2027-01-02T00:00:00Z", "2027-01-02T00:05:00Z", "2027-01-02T00:01:00Z", true
        );

        controller.record(1001L, request);

        verify(maintenanceClient).recordAudit(1001L, request);
    }
}
