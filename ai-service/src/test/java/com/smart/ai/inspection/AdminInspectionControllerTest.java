package com.smart.ai.inspection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AdminInspectionControllerTest {

    @Mock
    private AgentInspectionClient agentInspectionClient;

    @Test
    void shouldForwardAdminIdToPython() {
        AdminInspectionController controller = new AdminInspectionController(agentInspectionClient);

        controller.run(1001L);
        controller.latest(1001L);

        verify(agentInspectionClient).run(1001L);
        verify(agentInspectionClient).latest(1001L);
    }
}
