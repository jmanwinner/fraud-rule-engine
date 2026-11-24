package za.co.winnaar.fraudengine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Component;
import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.repository.TransactionEventRepository;

import java.time.Duration;
import java.time.Instant;

/**
 * Counts a customer's transactions in the velocity window with a Redis sorted set,
 * falls back to the database count if Redis is down.
 */

@Slf4j
@Component
@RequiredArgsConstructor
public class VelocityCounter {

    private final StringRedisTemplate redis;
    private final TransactionEventRepository transactionEventRepository;

    public long recordAndCount(TransactionEvent event, Duration window) {
        Instant windowStart = event.timestamp().minus(window);
        try {
            String key = "velocity:" + event.customerId();
            ZSetOperations<String, String> zset = redis.opsForZSet();

            // eventId as the member so a retry doesn't count twice
            zset.add(key, event.eventId().toString(), event.timestamp().toEpochMilli());
            zset.removeRangeByScore(key, Double.NEGATIVE_INFINITY, windowStart.toEpochMilli() - 1);
            redis.expire(key, window);

            Long count = zset.zCard(key);
            return count == null ? 0 : count;
        } catch (DataAccessException ex) {
            log.warn("Redis unavailable, falling back to database velocity count: {}", ex.getMessage());
            return transactionEventRepository.countByCustomerIdAndOccurredAtGreaterThanEqual(
                    event.customerId(), windowStart);
        }
    }
}
