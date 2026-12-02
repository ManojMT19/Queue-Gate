package com.fairwaiting.QueueRoom.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class PassServiceTest
{
    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String , String> valueOperations;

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
    void validatePass_whenTokenMatches_returnsTrue()
    {
        // Arrange
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("pass:Ravi")).thenReturn("valid-token-123");

        // Act
        boolean isValid = passService.validatePass("Ravi", "valid-token-123");

        // Assert
        assertTrue(isValid);
    }

    @Test
    void validatePass_whenTokenDoesNotMatch_returnsFalse() {
        // Arrange
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("pass:Asha")).thenReturn("real-token-456");

        // Act
        boolean isValid = passService.validatePass("Asha", "wrong-token");

        // Assert
        assertFalse(isValid);
    }

    @Test
    void deletePass_deletesPassKeyFromRedis()
    {
        // Act
        passService.deletePass("Ravi");

        // Assert
        verify(redisTemplate).delete("pass:Ravi");
    }

}
