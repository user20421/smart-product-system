package com.smart.product.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.smart.product.infrastructure.mapper.ProductOutboxMapper;
import com.smart.product.infrastructure.po.ProductOutboxEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProductOutboxPublisherTest {

    private ProductOutboxMapper mapper;
    private RabbitTemplate rabbitTemplate;
    private RedissonClient redissonClient;
    private RLock lock;
    private ProductOutboxPublisher publisher;

    @BeforeEach
    void setUp() throws InterruptedException {
        mapper = mock(ProductOutboxMapper.class);
        rabbitTemplate = mock(RabbitTemplate.class);
        redissonClient = mock(RedissonClient.class);
        lock = mock(RLock.class);
        when(redissonClient.getLock("catalog:product-outbox:lock")).thenReturn(lock);
        when(redissonClient.getLock("catalog:product-outbox:cleanup:lock")).thenReturn(lock);
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        publisher = new ProductOutboxPublisher(mapper, rabbitTemplate, redissonClient);
    }

    @Test
    void shouldMarkPublishedOnlyAfterBrokerAcknowledgement() {
        ProductOutboxEntity event = event();
        when(mapper.selectList(any())).thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData data = invocation.getArgument(3);
            data.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString(), any(CorrelationData.class));

        publisher.publishPending();

        assertEquals("PUBLISHED", event.getStatus());
        assertNotNull(event.getPublishedAt());
        verify(lock).unlock();
    }

    @Test
    void shouldRetryWhenBrokerRejectsEvent() {
        ProductOutboxEntity event = event();
        when(mapper.selectList(any())).thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData data = invocation.getArgument(3);
            data.getFuture().complete(new CorrelationData.Confirm(false, "rejected"));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString(), any(CorrelationData.class));

        publisher.publishPending();

        assertEquals("RETRY", event.getStatus());
        assertEquals(1, event.getRetryCount());
        assertNull(event.getPublishedAt());
        verify(lock).unlock();
    }

    @Test
    void shouldSkipWhenAnotherInstanceHoldsLock() throws InterruptedException {
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(false);

        publisher.publishPending();

        verifyNoInteractions(mapper);
    }

    @Test
    void shouldKeepPublishedEventWhenUnlockFails() {
        ProductOutboxEntity event = event();
        when(mapper.selectList(any())).thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData data = invocation.getArgument(3);
            data.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString(), any(CorrelationData.class));
        when(lock.isHeldByCurrentThread())
                .thenThrow(new org.springframework.data.redis.RedisConnectionFailureException("Redis unavailable"));

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> publisher.publishPending());

        assertEquals("PUBLISHED", event.getStatus());
        assertNotNull(event.getPublishedAt());
    }

    @Test
    void shouldDeleteOnlyExpiredPublishedEventsInBatches() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), ProductOutboxEntity.class
        );
        ReflectionTestUtils.setField(publisher, "cleanupBatchSize", 2);
        when(redissonClient.getLock("catalog:product-outbox:cleanup:lock")).thenReturn(lock);
        when(mapper.selectObjs(any())).thenReturn(List.of(1L, 2L), List.of());
        when(mapper.deleteByIds(org.mockito.ArgumentMatchers.anyCollection())).thenReturn(2);

        int deleted = publisher.cleanupPublished();

        assertEquals(2, deleted);
        verify(mapper).deleteByIds(List.of(1L, 2L));
        verify(mapper, times(2)).selectObjs(org.mockito.ArgumentMatchers.argThat(query -> {
            String sql = query.getSqlSegment();
            return sql.contains("status")
                    && sql.contains("published_at")
                    && sql.contains("LIMIT 2")
                    && query instanceof AbstractWrapper<?, ?, ?> wrapper
                    && wrapper.getParamNameValuePairs().containsValue("PUBLISHED")
                    && !wrapper.getParamNameValuePairs().containsValue("PENDING")
                    && !wrapper.getParamNameValuePairs().containsValue("RETRY");
        }));
        verify(lock).unlock();
    }

    @Test
    void shouldSkipCleanupWhenAnotherInstanceHoldsLock() throws InterruptedException {
        when(redissonClient.getLock("catalog:product-outbox:cleanup:lock")).thenReturn(lock);
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(false);

        int deleted = publisher.cleanupPublished();

        assertEquals(0, deleted);
        verifyNoInteractions(mapper);
    }

    private ProductOutboxEntity event() {
        ProductOutboxEntity event = new ProductOutboxEntity();
        event.setEventId("event-1");
        event.setPayload("{}");
        event.setStatus("PENDING");
        event.setRetryCount(0);
        event.setNextRetryAt(LocalDateTime.now());
        event.setVersion(0);
        return event;
    }
}
