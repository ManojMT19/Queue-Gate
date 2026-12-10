package com.fairwaiting.QueueRoom.controller;

import com.fairwaiting.QueueRoom.dto.EnterRequest;
import com.fairwaiting.QueueRoom.service.PassService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/enter")
public class EnterController
{
    private final PassService passService;

    public EnterController(PassService passService)
    {
        this.passService = passService;
    }

    @PostMapping
    public ResponseEntity<String> enter(@Valid @RequestBody EnterRequest request)
    {
        boolean isValid = passService.validatePass(request.getUserId(), request.getPass());

        if (isValid)
        {
            return ResponseEntity.ok("Welcome! You successfully entered the event.");
        }

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid or expired pass");
    }
}