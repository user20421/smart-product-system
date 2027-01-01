package com.smart.ai.inspection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AdminInspectionActionControllerTest {

    @Mock
    private AgentInspectionActionClient actionClient;

    @Test
    void shouldForwardActionAndAdminIdToPython() {
        AdminInspectionActionController controller = new AdminInspectionActionController(actionClient);

        controller.prepare(1001L);
        controller.confirm("action-1", 1001L);
        controller.cancel("action-1", 1001L);
        controller.refresh("action-1", 1001L);

        verify(actionClient).prepare(1001L);
        verify(actionClient).confirm("action-1", 1001L);
        verify(actionClient).cancel("action-1", 1001L);
        verify(actionClient).refresh("action-1", 1001L);
    }
}
