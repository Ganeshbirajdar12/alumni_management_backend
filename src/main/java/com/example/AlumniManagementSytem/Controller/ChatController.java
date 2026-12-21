package com.example.AlumniManagementSytem.Controller;

import com.example.AlumniManagementSytem.DTOs.request.ChatRequest;
import com.example.AlumniManagementSytem.DTOs.response.ChatResponse;
import com.example.AlumniManagementSytem.Exception.UnauthorizedException;
import com.example.AlumniManagementSytem.Service.ChatService;
import com.example.AlumniManagementSytem.ServiceImpl.ChatServiceImpl;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
@Tag(name = "Support Chatbot", description = "AI-assisted support chatbot with automatic admin email escalation")
public class ChatController {

    private final ChatService chatService;

    @PostMapping
    @Operation(summary = "Send a support message", description = "Answers user queries and automatically emails admins when unresolved")
    public ResponseEntity<?> chat(
            @Valid @RequestBody ChatRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        if (authentication == null || authentication.getName() == null) {
            throw new UnauthorizedException("Authentication required");
        }
        try {
            ChatResponse response = chatService.handleMessage(
                    authentication.getName(),
                    request,
                    getClientIp(httpRequest)
            );
            return ResponseEntity.ok(response);
        } catch (ChatServiceImpl.RateLimitExceededException ex) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of(
                            "status", 429,
                            "error", "Too Many Requests",
                            "message", ex.getMessage(),
                            "path", httpRequest.getRequestURI()
                    ));
        }
    }

    @GetMapping("/status")
    @Operation(summary = "Chatbot status", description = "Indicates whether live AI mode is configured")
    public ResponseEntity<Map<String, Boolean>> status() {
        return ResponseEntity.ok(Map.of(
                "aiConfigured", chatService.isAiConfigured(),
                "supportAvailable", true
        ));
    }

    private String getClientIp(HttpServletRequest request) {
        String xfHeader = request.getHeader("X-Forwarded-For");
        if (xfHeader == null || xfHeader.isBlank()) {
            return request.getRemoteAddr();
        }
        return xfHeader.split(",")[0].trim();
    }
}
