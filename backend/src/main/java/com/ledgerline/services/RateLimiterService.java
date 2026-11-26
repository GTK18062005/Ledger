package com.ledgerline.services;

import com.ledgerline.dto.RateLimitResult;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class RateLimiterService {

    private final Map<String, SlidingWindowEntry> inMemoryCache = new ConcurrentHashMap<>();

    public RateLimitResult tryAcquire(String category, String clientId, long limitPerMinute) {
        long currentEpochMinute = Instant.now().getEpochSecond() / 60;
        long secondsRemainingInMinute = 60 - (Instant.now().getEpochSecond() % 60);
        String key = "ratelimit:" + category.toLowerCase() + ":" + clientId + ":" + currentEpochMinute;

        cleanOldEntries(currentEpochMinute);
        SlidingWindowEntry entry = inMemoryCache.computeIfAbsent(
                key,
                k -> new SlidingWindowEntry(currentEpochMinute)
        );

        int currentCount = entry.counter.incrementAndGet();
        if (currentCount > limitPerMinute) {
            return RateLimitResult.rejected(limitPerMinute, secondsRemainingInMinute);
        }

        return RateLimitResult.allowed(limitPerMinute, Math.max(0, limitPerMinute - currentCount));
    }

    private void cleanOldEntries(long currentEpochMinute) {
        if (inMemoryCache.size() > 5000) {
            inMemoryCache.entrySet().removeIf(e -> e.getValue().epochMinute < currentEpochMinute - 2);
        }
    }

    private static class SlidingWindowEntry {
        final long epochMinute;
        final AtomicInteger counter = new AtomicInteger(0);

        SlidingWindowEntry(long epochMinute) {
            this.epochMinute = epochMinute;
        }
    }
}
