package com.fairwaiting.QueueRoom.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

@Service
public class PassService
{
    private final StringRedisTemplate redisTemplate;

    private static final String PASS_PREFIX = "pass:";

    private static final DefaultRedisScript<Long> VALIDATE_AND_DELETE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then " +
                    "  redis.call('DEL', KEYS[1]) " +
                    "  return 1 " +
                    "end " +
                    "return 0",
            Long.class
    );

    public PassService(StringRedisTemplate redisTemplate)
    {
        this.redisTemplate = redisTemplate;
    }

    public String createPass(String userId)
    {
        String token = UUID.randomUUID().toString();
        String key = PASS_PREFIX + userId;

        redisTemplate.opsForValue().set(key , token , Duration.ofMinutes(5));

        return token;
    }

    public String getPass(String userId)
    {
        String key = PASS_PREFIX + userId;

        return redisTemplate.opsForValue().get(key);
    }

    public boolean validatePass(String userId , String providedToken)
    {
        if (providedToken == null)return false;

        String key = PASS_PREFIX + userId;

        // redisTemplate.execute(script, List<String> keys, Object... args)
        Long result = redisTemplate.execute(VALIDATE_AND_DELETE_SCRIPT, Collections.singletonList(key),providedToken);

        return Long.valueOf(1L).equals(result);
    }

    public void deletePass(String userId)
    {
        String key = PASS_PREFIX + userId;

        redisTemplate.delete(key);
    }
}
