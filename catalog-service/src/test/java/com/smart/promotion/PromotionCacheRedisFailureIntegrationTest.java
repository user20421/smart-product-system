package com.smart.promotion;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import com.smart.common.test.TestResources;
import com.smart.product.service.CatalogReadProtector;
import com.smart.promotion.controller.response.PromotionWindowResponse;
import com.smart.promotion.service.PromotionCacheService;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.DockerClientFactory;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PromotionCacheRedisFailureIntegrationTest {

    private GenericContainer<?> redis;
    private int redisPort;
    private LettuceConnectionFactory connectionFactory;
    private RedissonClient redissonClient;

    @BeforeEach
    void setUpRedis() {
        redisPort = TestResources.availablePort();
        redis = new GenericContainer<>(DockerImageName.parse("redis:7.4.12"))
                .withExposedPorts(6379)
                .withCommand("redis-server", "--save", "", "--appendonly", "no")
                .withCreateContainerCmdModifier(command -> command.getHostConfig().withPortBindings(
                        new PortBinding(Ports.Binding.bindIpAndPort("127.0.0.1", redisPort), ExposedPort.tcp(6379))
                ))
                .withLabel("com.smart.test-resource", "integration");
        redis.start();
        connectionFactory = new LettuceConnectionFactory(redis.getHost(), redisPort);
        connectionFactory.setTimeout(1000L);
        connectionFactory.afterPropertiesSet();
        redissonClient = createRedissonClient();
    }

    @AfterEach
    void closeRedis() {
        if (redissonClient != null) {
            redissonClient.shutdown();
        }
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
        if (redis != null) {
            redis.close();
        }
    }

    @Test
    void shouldReturnLoadedResultWhenRedisFailsDuringLockedRebuild() throws Exception {
        StringRedisTemplate redisTemplate = new StringRedisTemplate(connectionFactory);
        PromotionCacheService service = new PromotionCacheService(
                redisTemplate, redissonClient, new ObjectMapper().findAndRegisterModules(),
                new CatalogReadProtector(), "failure-test:"
        );
        LocalDateTime startAt = LocalDateTime.of(2026, 12, 30, 12, 0);
        PromotionWindowResponse expected = new PromotionWindowResponse(startAt, startAt.plusMinutes(30), List.of());
        CountDownLatch loaderEntered = new CountDownLatch(1);
        CountDownLatch finishLoader = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        RedissonClient secondClient = null;
        try {
            Future<PromotionWindowResponse> result = executor.submit(() -> service.get(startAt, () -> {
                loaderEntered.countDown();
                awaitLoader(finishLoader);
                return expected;
            }));
            assertTrue(loaderEntered.await(5, TimeUnit.SECONDS));

            DockerClientFactory.instance().client()
                    .stopContainerCmd(redis.getContainerId()).exec();
            DockerClientFactory.instance().client()
                    .startContainerCmd(redis.getContainerId()).exec();
            awaitRedisRecovery();

            secondClient = createRedissonClient();
            RLock secondLock = secondClient.getLock("failure-test:202612301200:lock");
            long lockDeadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            boolean secondAcquired = false;
            while (!secondAcquired && System.nanoTime() < lockDeadline) {
                try {
                    secondAcquired = secondLock.tryLock(0, TimeUnit.SECONDS);
                    if (!secondAcquired) {
                        Thread.sleep(100);
                    }
                } catch (RuntimeException exception) {
                    Thread.sleep(100);
                }
            }
            assertTrue(secondAcquired);
            assertTrue(secondLock.isHeldByCurrentThread());

            finishLoader.countDown();
            assertSame(expected, result.get(10, TimeUnit.SECONDS));
            PromotionWindowResponse cached = service.get(startAt, () -> {
                throw new AssertionError("恢复后的缓存未命中");
            });
            org.junit.jupiter.api.Assertions.assertEquals(expected, cached);
            secondLock.unlock();
        } finally {
            finishLoader.countDown();
            if (secondClient != null) {
                secondClient.shutdown();
            }
            executor.shutdownNow();
        }
    }

    private RedissonClient createRedissonClient() {
        Config config = new Config();
        config.setLockWatchdogTimeout(1000);
        config.useSingleServer()
                .setAddress("redis://" + redis.getHost() + ":" + redisPort)
                .setConnectTimeout(1000)
                .setTimeout(1000)
                .setRetryAttempts(1)
                .setRetryInterval(200);
        return Redisson.create(config);
    }

    private void awaitRedisRecovery() {
        await().atMost(Duration.ofSeconds(10)).until(() -> {
            RedisClient client = RedisClient.create(
                    "redis://" + redis.getHost() + ":" + redisPort
            );
            try (StatefulRedisConnection<String, String> connection = client.connect()) {
                return "PONG".equals(connection.sync().ping());
            } catch (RuntimeException exception) {
                return false;
            } finally {
                client.shutdown();
            }
        });
    }

    private void awaitLoader(CountDownLatch finishLoader) {
        try {
            finishLoader.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("测试加载被中断", exception);
        }
    }
}
