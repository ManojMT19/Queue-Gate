package com.fairwaiting.QueueRoom.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class PassServiceTest
{
    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private PassService passService;

    @BeforeEach
    void setUp()
    {
        passService = new PassService(redisTemplate);
    }

    @Test
    void createPass_savesTokenInRedisWithFiveMinuteTtl()
    {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        String token = passService.createPass("Ravi");

        assertNotNull(token);
        verify(valueOperations).set("pass:Ravi", token, Duration.ofMinutes(5));
    }

    @Test
    void getPass_returnsStoredTokenFromRedis()
    {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("pass:Ravi")).thenReturn("valid-token-123");

        String token = passService.getPass("Ravi");

        assertEquals("valid-token-123", token);
    }

    @Test
    void validatePass_whenTokenMatches_returnsTrue()
    {
        when(redisTemplate.execute(
                any(RedisScript.class),
                eq(Collections.singletonList("pass:Ravi")),
                eq("valid-token-123")
        )).thenReturn(1L);

        boolean isValid = passService.validatePass("Ravi", "valid-token-123");

        assertTrue(isValid);
    }

    @Test
    void validatePass_whenTokenDoesNotMatch_returnsFalse()
    {
        when(redisTemplate.execute(
                any(RedisScript.class),
                eq(Collections.singletonList("pass:Asha")),
                eq("wrong-token")
        )).thenReturn(0L);

        boolean isValid = passService.validatePass("Asha", "wrong-token");

        assertFalse(isValid);
    }

    @Test
    void validatePass_whenTokenIsNull_returnsFalseWithoutCallingRedis()
    {
        boolean isValid = passService.validatePass("Ravi", null);

        assertFalse(isValid);
        verifyNoInteractions(redisTemplate);
    }

    @Test
    void deletePass_deletesPassKeyFromRedis()
    {
        passService.deletePass("Ravi");

        verify(redisTemplate).delete("pass:Ravi");
    }
}