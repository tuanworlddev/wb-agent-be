package com.tuandev.wb_agent_be.service;

import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;

@Service
public class WbShopRateLimiterService {

    private static final RedisScript<Long> ACQUIRE_SCRIPT = new DefaultRedisScript<>(
            """
            local capacity = tonumber(ARGV[1])
            local refill_ms = tonumber(ARGV[2])
            local now_ms = tonumber(ARGV[3])
            local values = redis.call('HMGET', KEYS[1], 'tokens', 'updated_at')
            local tokens = tonumber(values[1])
            local updated_at = tonumber(values[2])

            if tokens == nil then
                tokens = capacity
                updated_at = now_ms
            else
                local elapsed = now_ms - updated_at
                if elapsed > 0 then
                    local refill = math.floor(elapsed / refill_ms)
                    if refill > 0 then
                        tokens = math.min(capacity, tokens + refill)
                        updated_at = updated_at + (refill * refill_ms)
                    end
                end
            end

            local wait_ms = 0
            if tokens < 1 then
                wait_ms = refill_ms - (now_ms - updated_at)
                if wait_ms < 0 then
                    wait_ms = refill_ms
                end
            else
                tokens = tokens - 1
            end

            redis.call('HMSET', KEYS[1], 'tokens', tokens, 'updated_at', updated_at)
            redis.call('PEXPIRE', KEYS[1], refill_ms * capacity * 2)
            return wait_ms
            """,
            Long.class
    );

    private final ReactiveStringRedisTemplate redisTemplate;

    public WbShopRateLimiterService(ReactiveStringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void acquireCardsPermit(Long shopId) {
        acquirePermit("wb:rate:cards:" + shopId, 5L, 600L);
    }

    public void acquireStocksPermit(Long shopId) {
        acquirePermit("wb:rate:stocks:" + shopId, 20L, 200L);
    }

    public void acquireWarehousesPermit(Long shopId) {
        acquirePermit("wb:rate:warehouses:" + shopId, 20L, 200L);
    }

    public void acquireAnalyticsPermit(Long shopId) {
        acquirePermit("wb:rate:analytics:" + shopId, 3L, 20_000L);
    }

    private void acquirePermit(String key, long capacity, long refillIntervalMs) {
        while (true) {
            long waitMs = acquireWaitMillis(key, capacity, refillIntervalMs);
            if (waitMs <= 0) {
                return;
            }
            sleep(waitMs);
        }
    }

    private long acquireWaitMillis(String key, long capacity, long refillIntervalMs) {
        try {
            Long waitMs = redisTemplate.execute(
                    ACQUIRE_SCRIPT,
                    Collections.singletonList(key),
                    String.valueOf(capacity),
                    String.valueOf(refillIntervalMs),
                    String.valueOf(System.currentTimeMillis())
            ).blockFirst();
            return waitMs == null ? 0L : waitMs;
        } catch (Exception ex) {
            throw new IllegalStateException("WB rate limiter is unavailable", ex);
        }
    }

    private void sleep(long waitMs) {
        try {
            Thread.sleep(waitMs);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for WB rate limit", ex);
        }
    }
}
