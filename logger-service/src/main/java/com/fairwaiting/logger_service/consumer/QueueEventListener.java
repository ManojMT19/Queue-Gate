package com.fairwaiting.logger_service.consumer;

import com.fairwaiting.logger_service.entity.QueueEventRecord;
import com.fairwaiting.logger_service.repository.QueueEventRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import static org.apache.logging.log4j.util.Strings.isBlank;

@Component
public class QueueEventListener
{
    private static final Logger log = LoggerFactory.getLogger(QueueEventListener.class);
    private final QueueEventRecordRepository repository;
    private final ObjectMapper objectMapper;

    public QueueEventListener(
            QueueEventRecordRepository repository,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = {"user-joined","user-admitted"})
    public void onMessage(String message)
    {
        QueueEventRecord event = parseAndValidate(message);

        if(repository.existsById(event.getEventId()))
        {
            log.info("Duplicate event ignored: {}", event.getEventId());
            return;
        }

        repository.save(event);
        log.info("Event saved successfully : {}",event.getEventId());
    }
    private QueueEventRecord parseAndValidate(String message)
    {
        if(message == null || message.isBlank())
        {
            throw  new InvalidEventException("Empty message received");
        }

        QueueEventRecord event;
        try{
            event = objectMapper.readValue(message, QueueEventRecord.class);
        }
        catch (JacksonException e)
        {
            throw new InvalidEventException("Malformed JSON : "+message, e);
        }

        if(isBlank(event.getEventId()) || isBlank(event.getUserId()) || isBlank(event.getType()))
        {
            throw new InvalidEventException("Missing required fields in event : "+ message);
        }
        return event;
    }
}
