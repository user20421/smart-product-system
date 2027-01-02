package com.smart.order.assistant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.order.infrastructure.mapper.AfterSaleReviewAuditMapper;
import com.smart.order.infrastructure.po.AfterSaleReviewAuditEntity;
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
class AfterSaleReviewAuditServiceTest {

    @Mock
    private AfterSaleReviewAuditMapper auditMapper;

    @Test
    void shouldAppendAndListReviewAudit() {
        AfterSaleReviewAuditService service = new AfterSaleReviewAuditService(auditMapper, new ObjectMapper());
        AfterSaleReviewAuditRequest request = new AfterSaleReviewAuditRequest(
                "R1", 2L, 0, "ALL_AUTO", "SUCCEEDED", "APPROVE", "审核完成",
                Map.of("summary", "通过"), Map.of(), Map.of("rule", "OK"), Map.of(), ""
        );

        service.record(1L, request);

        ArgumentCaptor<AfterSaleReviewAuditEntity> captor = ArgumentCaptor.forClass(AfterSaleReviewAuditEntity.class);
        verify(auditMapper).insert(captor.capture());
        assertTrue(captor.getValue().getAnalysisJson().contains("summary"));
        assertEquals("APPROVE", captor.getValue().getDecision());

        AfterSaleReviewAuditEntity entity = captor.getValue();
        entity.setId(1L);
        entity.setCreatedAt(LocalDateTime.now());
        when(auditMapper.selectList(any())).thenReturn(List.of(entity));
        List<AfterSaleReviewAuditResponse> result = service.list("R1", 1L);
        assertEquals(1, result.size());
        assertEquals("审核完成", result.getFirst().summary());
    }

    @Test
    void shouldReadPendingAutomaticByMode() {
        AfterSaleReviewAuditService service = new AfterSaleReviewAuditService(auditMapper, new ObjectMapper());
        when(auditMapper.findPendingAutomatic(2, "ALL_AUTO")).thenReturn(List.of(11L, 22L));

        assertEquals(List.of(11L, 22L), service.pendingAutomatic(2, AssistantMode.ALL_AUTO));
        verify(auditMapper).findPendingAutomatic(2, "ALL_AUTO");
    }
}
