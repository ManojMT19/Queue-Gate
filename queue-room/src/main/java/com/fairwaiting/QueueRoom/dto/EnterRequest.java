package com.fairwaiting.QueueRoom.dto;

import jakarta.validation.constraints.NotBlank;

public class EnterRequest
{
    @NotBlank(message = "userId is required")
    private String userId;

    @NotBlank(message = "pass is required")
    private String pass;

    public String getUserId()
    {
        return userId;
    }

    public void setUserId(String userId)
    {
        this.userId = userId;
    }

    public String getPass()
    {
        return pass;
    }

    public void setPass(String pass)
    {
        this.pass = pass;
    }
}