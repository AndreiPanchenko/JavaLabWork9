package com.n8nproxy.controller;

import com.n8nproxy.dto.MessageRequest;
import com.n8nproxy.dto.N8nResponse;
import com.n8nproxy.service.N8nService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class WebhookController {

    private final N8nService n8nService;

    public WebhookController(N8nService n8nService) {
        this.n8nService = n8nService;
    }

    @PostMapping("/webhook")
    public ResponseEntity<N8nResponse> sendToN8n(@RequestBody MessageRequest request) {
        try {
            N8nResponse response = n8nService.sendMessageToN8n(request);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();  // ← это покажет ошибку в консоли IDEA
            return ResponseEntity.internalServerError().build();
        }
    }

    // Временный DTO для ошибки
    static class ErrorResponse {
        private String error;
        public ErrorResponse(String error) { this.error = error; }
        public String getError() { return error; }
    }
}