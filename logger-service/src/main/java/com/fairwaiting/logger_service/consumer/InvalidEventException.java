package com.fairwaiting.logger_service.consumer;

public class InvalidEventException extends RuntimeException
{
    public InvalidEventException (String message , Throwable cause)
    {
        super(message,cause);
    }
    public InvalidEventException(String message)
    {
        super(message);
    }

}
