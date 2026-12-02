package com.fairwaiting.QueueRoom.strategy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FifoStrategyTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ZSetOperations<String, String> zSetOperations;

    private FifoStrategy fifoStrategy;

    @BeforeEach
    void setUp() {
        fifoStrategy = new FifoStrategy(redisTemplate);
    }

    @Test
    void peekNextUsers_returnsUsersInFifoOrder() {
        // Arrange
        Set<String> fakeLine = new LinkedHashSet<>(List.of("Ravi", "Asha", "Kiran"));
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(zSetOperations.range("waiting_room_zset", 0, 2)).thenReturn(fakeLine);

        // Act
        List<String> result = fifoStrategy.peekNextUsers(3);

        // Assert
        assertEquals(List.of("Ravi", "Asha", "Kiran"), result);
    }

    @Test
    void peekNextUsers_whenRedisReturnsNull_returnsEmptyList() {
        // Arrange
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(zSetOperations.range("waiting_room_zset", 0, 4)).thenReturn(null);

        // Act
        List<String> result = fifoStrategy.peekNextUsers(5);

        // Assert
        assertTrue(result.isEmpty());
    }

    @Test
    void getUserJoinedAt_returnsScoreFromRedis() {
        // Arrange
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(zSetOperations.score("waiting_room_zset", "Ravi")).thenReturn(1700000000.0);

        // Act
        Double joinedAt = fifoStrategy.getUserJoinedAt("Ravi");

        // Assert
        assertEquals(1700000000.0, joinedAt);
    }

    @Test
    void removeUsers_whenListIsEmpty_doesNotCallRedis() {
        // Act
        fifoStrategy.removeUsers(List.of());

        // Assert
        verifyNoInteractions(redisTemplate);
    }

    @Test
    void removeUsers_removesGivenUsersFromRedis() {
        // Arrange
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);

        // Act
        fifoStrategy.removeUsers(List.of("Ravi", "Asha"));

        // Assert
        verify(zSetOperations).remove("waiting_room_zset", "Ravi", "Asha");
    }
}