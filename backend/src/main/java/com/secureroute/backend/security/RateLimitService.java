package com.secureroute.backend.security;

import com.secureroute.backend.config.SecurityHardeningProperties;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimitService {

    private static final long WINDOW_MILLIS = 60_000L;

    private final SecurityHardeningProperties properties;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public RateLimitService(SecurityHardeningProperties properties) {
        this.properties = properties;
    }

    public boolean allowLoginAttempt(String key) {
        return allow(key, Math.max(1, properties.loginRateLimitPerMinute()));
    }

    public boolean allowRegisterAttempt(String key) {
        return allow(key, Math.max(1, properties.registerRateLimitPerMinute()));
    }

    public void resetLoginAttempts(String key) {
        buckets.remove(key);
    }

    private boolean allow(String key, int maxPerMinute) {
        long now = Instant.now().toEpochMilli();
        Deque<Long> deque = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (deque) {
            while (!deque.isEmpty() && now - deque.peekFirst() >= WINDOW_MILLIS) {
                deque.pollFirst();
            }
            if (deque.size() >= maxPerMinute) {
                return false;
            }
            deque.addLast(now);
            return true;
        }
    }
}
