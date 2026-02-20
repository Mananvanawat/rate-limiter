package com.example.ratelimiter.service;

import com.example.ratelimiter.config.RateLimitingProperties;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

import java.time.Instant;
import java.util.Date;

@Service
@AllArgsConstructor
public class RateLimitingBucketService {

    private final String TOKEN_KEY_PREFIX = "rate_limiter:tokens:";
    private final String LAST_REFILL_TIME_KEY_PREFIX = "rate_limiter:last_refill:";
    private final JedisPool jedisPool;
    private final RateLimitingProperties rateLimitingProperties;

    public boolean isAllowed(String clientId) {
        try (var jedis = jedisPool.getResource()) {
            refillToken(jedis, clientId);
           String tokens = jedis.get(TOKEN_KEY_PREFIX + clientId);
           long currentTokens = tokens != null ? Long.parseLong(tokens) : rateLimitingProperties.getCapacity();
           if(currentTokens <= 0) return false;
           long remainingTokens = jedis.decr(TOKEN_KEY_PREFIX + clientId);
           return remainingTokens >= 0;
           // If remainingTokens is less than 0, it means we've exceeded the limit, so we increment back and return false.
        }
    }

    public long getCapacity() {
        return rateLimitingProperties.getCapacity();
    }

    private void refillToken(Jedis jedis, String clientId) {
        String lastTime = jedis.get(LAST_REFILL_TIME_KEY_PREFIX+clientId);
        if(lastTime == null) {
            jedis.set(TOKEN_KEY_PREFIX + clientId, String.valueOf(rateLimitingProperties.getCapacity()));
            jedis.set(LAST_REFILL_TIME_KEY_PREFIX + clientId, String.valueOf(System.currentTimeMillis()));
            return;
        }
        long now = System.currentTimeMillis();
        long diff = now - Long.parseLong(lastTime);
        if(diff <= 0) return;
        long tokensToAdd = (diff * rateLimitingProperties.getRefillRate())/1000;
        if(tokensToAdd <= 0) return;
        String tokens = jedis.get(TOKEN_KEY_PREFIX + clientId);
        long currentTokens = tokens != null ? Long.parseLong(tokens) : rateLimitingProperties.getCapacity();
        long finalTokens = Math.min(currentTokens + tokensToAdd, rateLimitingProperties.getCapacity());
        jedis.set(TOKEN_KEY_PREFIX + clientId, String.valueOf(finalTokens));
        jedis.set(LAST_REFILL_TIME_KEY_PREFIX + clientId, String.valueOf(System.currentTimeMillis()));
    }

    public long getAvailableTokens(String clientId) {
        long tokens = 0;
        try (var jedis = jedisPool.getResource()) {
            String tokensString = jedis.get(TOKEN_KEY_PREFIX+clientId);
            tokens = Long.parseLong(tokensString);
            return tokens;
        }
    }
}
