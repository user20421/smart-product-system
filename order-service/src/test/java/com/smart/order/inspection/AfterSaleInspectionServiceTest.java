package com.smart.order.inspection;

import com.smart.order.domain.enums.AfterSaleStatus;
import com.smart.order.infrastructure.mapper.AfterSaleMapper;
import com.smart.order.infrastructure.po.AfterSaleEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AfterSaleInspectionServiceTest {

    @Mock
    private AfterSaleMapper afterSaleMapper;

    @Test
    void shouldReturnPendingAndStaleCounts() {
        when(afterSaleMapper.selectCount(any())).thenReturn(2L, 1L);
        AfterSaleEntity entity = new AfterSaleEntity();
        entity.setId(1L);
        entity.setAfterSaleNo("AS1");
        entity.setOrderNo("ORD1");
        entity.setStatus(AfterSaleStatus.PENDING);
        entity.setCreatedAt(LocalDateTime.now().minusHours(30));
        when(afterSaleMapper.selectList(any())).thenReturn(List.of(entity));
        AfterSaleInspectionService service = new AfterSaleInspectionService(afterSaleMapper);

        AfterSaleBacklogResponse response = service.backlog(24, 5);

        assertEquals(2, response.pendingCount());
        assertEquals(1, response.staleCount());
        assertEquals(1, response.records().size());
        assertTrue(response.oldestPendingHours() >= 24);
    }

    @Test
    void shouldRejectInvalidInput() {
        AfterSaleInspectionService service = new AfterSaleInspectionService(afterSaleMapper);

        assertThrows(IllegalArgumentException.class, () -> service.backlog(0, 5));
        assertThrows(IllegalArgumentException.class, () -> service.backlog(24, 6));
    }
}
