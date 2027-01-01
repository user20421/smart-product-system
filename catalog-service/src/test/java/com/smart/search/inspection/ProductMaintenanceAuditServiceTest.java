package com.smart.search.inspection;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.product.infrastructure.mapper.ProductMaintenanceAuditMapper;
import com.smart.product.infrastructure.po.ProductMaintenanceAuditEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductMaintenanceAuditServiceTest {

    @Mock
    private ProductMaintenanceAuditMapper auditMapper;

    @Test
    void shouldPersistAndReadAudit() {
        ProductMaintenanceAuditService service = new ProductMaintenanceAuditService(auditMapper, new ObjectMapper());
        MaintenanceAuditRequest request = new MaintenanceAuditRequest(
                "action-1", "REINDEX", "EXECUTING", "执行中", Map.of("difference", 1), Map.of(),
                "2027-01-02T00:00:00Z", "2027-01-02T00:05:00Z", "2027-01-02T00:01:00Z", true
        );

        service.record(1001L, request);

        ArgumentCaptor<ProductMaintenanceAuditEntity> captor = ArgumentCaptor.forClass(ProductMaintenanceAuditEntity.class);
        verify(auditMapper).insert(captor.capture());
        ProductMaintenanceAuditEntity entity = captor.getValue();
        assertEquals("action-1", entity.getActionId());
        assertEquals(1001L, entity.getAdminId());
        assertTrue(entity.getPreviewJson().contains("difference"));
        assertTrue(entity.getAttempted());

        entity.setId(10L);
        entity.setResultJson("{\"generatedEvents\":12030}");
        entity.setCreatedAt(LocalDateTime.now());
        when(auditMapper.selectList(any())).thenReturn(List.of(entity));

        List<MaintenanceAuditResponse> responses = service.list("action-1", 1001L);

        assertEquals(1, responses.size());
        assertEquals(1, responses.getFirst().preview().get("difference"));
        assertEquals(12030, responses.getFirst().result().get("generatedEvents"));
        assertEquals("2027-01-02T00:01:00Z", responses.getFirst().startedAt());
    }
}
