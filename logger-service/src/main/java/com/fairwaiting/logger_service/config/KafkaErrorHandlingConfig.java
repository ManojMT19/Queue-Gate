package com.fairwaiting.logger_service.config;

import com.fairwaiting.logger_service.consumer.InvalidEventException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.stereotype.Component;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaErrorHandlingConfig
{
    @Bean
    public DefaultErrorHandler errorHandler(KafkaOperations<Object , Object> kafkaTemplate)
    {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate);

        // Wait 1000 ms (1 second) between retries, maximum 2 retries (3 total tries)
        FixedBackOff backOff = new FixedBackOff(1000L, 2L);

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, backOff);

        // Bad JSON or missing fields will never succeed—send straight to .DLT without retrying
        errorHandler.addNotRetryableExceptions(InvalidEventException.class);

        return errorHandler;
    }
}
