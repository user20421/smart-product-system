package com.smart.ai.inspection;

import com.smart.common.api.ApiResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminInspectionActionControllerTest {

    @Mock
    private AgentInspectionActionClient actionClient;
    @Mock
    private CatalogMaintenanceClient maintenanceClient;

    @Test
    void shouldForwardActionAndAdminIdToPython() {
        AdminInspectionActionController controller = new AdminInspectionActionController(actionClient, maintenanceClient);
        when(maintenanceClient.auditRecords("action-1", 1001L)).thenReturn(ApiResponse.success(List.of()));

        controller.prepare(1001L);
        controller.current(1001L);
        controller.confirm("action-1", 1001L);
        controller.cancel("action-1", 1001L);
        controller.refresh("action-1", 1001L);
        controller.audit("action-1", 1001L);

        verify(actionClient).prepare(1001L);
        verify(actionClient).current(1001L);
        verify(actionClient).confirm("action-1", 1001L);
        verify(actionClient).cancel("action-1", 1001L);
        verify(actionClient).refresh("action-1", 1001L);
        verify(maintenanceClient).auditRecords("action-1", 1001L);
    }
}
