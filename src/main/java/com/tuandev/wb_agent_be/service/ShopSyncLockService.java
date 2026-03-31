package com.tuandev.wb_agent_be.service;

import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.time.Duration;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

@Service
public class ShopSyncLockService {

    private static final Duration LOCK_TTL = Duration.ofMinutes(30);
    private static final RedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class
    );

    private final ReactiveStringRedisTemplate redisTemplate;
    private final String lockPrefix;

    public ShopSyncLockService(
            ReactiveStringRedisTemplate redisTemplate,
            @Value("${sync.lock-prefix:wb}") String lockPrefix) {
        this.redisTemplate = redisTemplate;
        this.lockPrefix = lockPrefix;
    }

    public Optional<String> acquireCardsSyncLock(Long shopId) {
        return acquireLock(lockKey("cards", shopId));
    }

    public Optional<String> acquireStocksSyncLock(Long shopId) {
        return acquireLock(lockKey("stocks", shopId));
    }

    public Optional<String> acquireAnalyticsSyncLock(Long shopId) {
        return acquireLock(lockKey("analytics", shopId));
    }

    public Optional<String> acquireMonitoringLock(Long shopId) {
        return acquireLock(lockKey("monitoring", shopId));
    }

    public void releaseCardsSyncLock(Long shopId, String token) {
        releaseLock(lockKey("cards", shopId), token);
    }

    public void releaseStocksSyncLock(Long shopId, String token) {
        releaseLock(lockKey("stocks", shopId), token);
    }

    public void releaseAnalyticsSyncLock(Long shopId, String token) {
        releaseLock(lockKey("analytics", shopId), token);
    }

    public void releaseMonitoringLock(Long shopId, String token) {
        releaseLock(lockKey("monitoring", shopId), token);
    }

    private Optional<String> acquireLock(String key) {
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = redisTemplate.opsForValue()
                    .setIfAbsent(key, token, LOCK_TTL)
                    .block();
            return Boolean.TRUE.equals(acquired) ? Optional.of(token) : Optional.empty();
        } catch (Exception ex) {
            throw new IllegalStateException("WB sync lock is unavailable", ex);
        }
    }

    private void releaseLock(String key, String token) {
        try {
            redisTemplate.execute(RELEASE_SCRIPT, Collections.singletonList(key), token).blockLast();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to release WB sync lock", ex);
        }
    }

    private String lockKey(String syncName, Long shopId) {
        return lockPrefix + ":sync:" + syncName + ":lock:" + shopId;
    }
}
