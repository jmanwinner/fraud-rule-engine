package za.co.winnaar.fraudengine.service;

import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.repository.TransactionEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for VelocityCounter.
 * Redis and the repository are mocked.
 */

class VelocityCounterTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final TransactionEventRepository repository = mock(TransactionEventRepository.class);
    private final VelocityCounter velocityCounter = new VelocityCounter(redis, repository);

    @Test
    @SuppressWarnings("unchecked")
    void redisDown_fallsBackToDatabaseCount() {
        TransactionEvent event = sampleEvent();
        ZSetOperations<String, String> zset = mock(ZSetOperations.class);
        when(redis.opsForZSet()).thenReturn(zset);
        when(zset.add(anyString(), anyString(), anyDouble()))
                .thenThrow(new RedisConnectionFailureException("Connection refused"));
        when(repository.countByCustomerIdAndOccurredAtGreaterThanEqual(eq(event.customerId()), any(Instant.class)))
                .thenReturn(3L);

        long count = velocityCounter.recordAndCount(event, Duration.ofMinutes(10));

        assertThat(count).isEqualTo(3L);
    }

    private TransactionEvent sampleEvent() {
        return new TransactionEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "txn_test",
                Instant.parse("2026-07-14T12:00:00Z"),
                new BigDecimal("500.00"),
                "ZAR",
                "GROCERIES",
                new TransactionEvent.Merchant("Test Merchant", "5411"),
                new TransactionEvent.Location("ZA", "Cape Town", -33.9249, 18.4241),
                "CARD",
                "4242"
        );
    }
}
