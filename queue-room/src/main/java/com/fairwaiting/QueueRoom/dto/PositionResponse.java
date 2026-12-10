package com.fairwaiting.QueueRoom.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class PositionResponse
{
    private String status;
    private Long position;
    private Long totalInQueue;
    private String pass;

    public PositionResponse(String status, Long position, Long totalInQueue, String pass)
    {
        this.status = status;
        this.position = position;
        this.totalInQueue = totalInQueue;
        this.pass = pass;
    }

    public static PositionResponse waiting(Long position, Long totalInQueue)
    {
        return new PositionResponse("WAITING", position, totalInQueue, null);
    }

    public static PositionResponse admitted(String pass)
    {
        return new PositionResponse("ADMITTED", null, null, pass);
    }

    public Long getPosition()
    {
        return position;
    }

    public Long getTotalInQueue()
    {
        return totalInQueue;
    }

    public String getStatus()
    {
        return status;
    }

    public String getPass()
    {
        return pass;
    }
}
