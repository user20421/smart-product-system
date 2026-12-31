package com.smart.product.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.product.infrastructure.mapper.ProductOutboxMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.ProductOutboxEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.promotion.service.PromotionService;
import com.smart.search.infrastructure.messaging.ProductEventMessage;
import com.smart.search.service.ProductSearchCountService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductEventServiceTest {

    @Test
    void shouldRebuildProductsInBatchesAndEvictCachesOnce() throws Exception {
        ProductOutboxMapper outboxMapper = mock(ProductOutboxMapper.class);
        ProductSpuMapper spuMapper = mock(ProductSpuMapper.class);
        ProductPayloadFactory payloadFactory = mock(ProductPayloadFactory.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        PromotionService promotionService = mock(PromotionService.class);
        ProductSearchCountService countService = mock(ProductSearchCountService.class);
        ProductSpuEntity first = product(1L);
        ProductSpuEntity second = product(2L);
        List<ProductSpuEntity> products = List.of(first, second);
        ProductEventMessage.ProductPayload firstPayload = mock(ProductEventMessage.ProductPayload.class);
        ProductEventMessage.ProductPayload secondPayload = mock(ProductEventMessage.ProductPayload.class);
        when(firstPayload.id()).thenReturn(1L);
        when(secondPayload.id()).thenReturn(2L);
        when(spuMapper.selectList(any())).thenReturn(products, List.<ProductSpuEntity>of());
        when(payloadFactory.getProducts(products)).thenReturn(List.of(firstPayload, secondPayload));
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        ProductEventService service = new ProductEventService(
                outboxMapper, spuMapper, payloadFactory, objectMapper, "elasticsearch",
                promotionService, countService
        );

        int count = service.recordAllProducts();

        assertEquals(2, count);
        verify(payloadFactory).getProducts(products);
        verify(payloadFactory, never()).getProduct(any());
        verify(outboxMapper, times(2)).insert(any(ProductOutboxEntity.class));
        verify(promotionService).evictCurrentWindow();
        verify(countService).evict();
    }

    private ProductSpuEntity product(Long id) {
        ProductSpuEntity entity = new ProductSpuEntity();
        entity.setId(id);
        return entity;
    }
}
