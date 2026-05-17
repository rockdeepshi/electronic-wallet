package com.wallet.cache;

import com.wallet.dto.CursorPageResponse;
import com.wallet.dto.TransactionResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Set;

/**
 * Cache-Aside implementation for the transaction first page.
 *
 * <p>Only caches the first page (cursor == null). Subsequent pages
 * are not cached because their cache hit ratio is low and invalidation
 * is complex across multiple cursor positions.
 *
 * <p>Key format: {@code tx:first:{accountId}:{size}}
 * TTL: configurable via {@code cache.transaction.first-page.ttl-seconds}, default 45s.
 */
@Component
public class TransactionFirstPageCache {

    private static final Logger log = LoggerFactory.getLogger(TransactionFirstPageCache.class);
    private static final String KEY_PREFIX = "tx:first:";

    private final RedisTemplate<String, Object> redisTemplate;
    private final Duration ttl;

    public TransactionFirstPageCache(
            RedisTemplate<String, Object> redisTemplate,
            @Value("${cache.transaction.first-page.ttl-seconds:45}") long ttlSeconds) {
        this.redisTemplate = redisTemplate;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    /**
     * Build the Redis cache key for an account's first page.
     */
    private String buildKey(Long accountId, int size) {
        return KEY_PREFIX + accountId + ":" + size;
    }

    /**
     * Attempt to read the first page from cache.
     *
     * @return cached response, or {@code null} on miss / deserialization error
     */
    @SuppressWarnings("unchecked")
    public CursorPageResponse<TransactionResponse> get(Long accountId, int size) {
        String key = buildKey(accountId, size);
        try {
            Object cached = redisTemplate.opsForValue().get(key);
            if (cached instanceof CursorPageResponse) {
                log.debug("Cache HIT for key={}", key);
                return (CursorPageResponse<TransactionResponse>) cached;
            }
            log.debug("Cache MISS for key={}", key);
            return null;
        } catch (Exception e) {
            // Cache failures must NOT break the business flow — fall back to DB
            log.warn("Redis read failed for key={}, falling back to DB", key, e);
            return null;
        }
    }

    /**
     * Write the first page result into cache.
     */
    public void put(Long accountId, int size, CursorPageResponse<TransactionResponse> page) {
        String key = buildKey(accountId, size);
        try {
            redisTemplate.opsForValue().set(key, page, ttl);
            log.debug("Cache PUT for key={}, ttl={}", key, ttl);
        } catch (Exception e) {
            log.warn("Redis write failed for key={}", key, e);
        }
    }

    /**
     * Invalidate all first-page cache entries for a given account.
     *
     * <p>Uses SCAN with MATCH to find all keys matching {@code tx:first:{accountId}:*}
     * because the page size may vary across client calls.
     *
     * <p>Called AFTER_COMMIT so that the DB transaction is guaranteed to have persisted
     * before we evict the stale cache.
     */
    public void invalidate(Long accountId) {
        String pattern = KEY_PREFIX + accountId + ":*";
        try {
            Set<String> keys = redisTemplate.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
                log.debug("Cache INVALIDATE for pattern={}, deleted {} keys", pattern, keys.size());
            }
        } catch (Exception e) {
            // Invalidation failure is acceptable — short TTL will eventually expire stale data
            log.warn("Cache invalidation failed for pattern={}, TTL will expire stale data", pattern, e);
        }
    }
}
