package com.example.AlumniManagementSytem.DTOs.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequest {

    @NotBlank(message = "Message is required")
    @Size(max = 1000, message = "Message must not exceed 1000 characters")
    private String message;

    @Size(max = 200, message = "Invalid interaction reference")
    private String previousInteractionId;

    private Boolean escalateToAdmin;

    @Size(max = 6, message = "Recent history cannot exceed 6 items")
    private List<@Size(max = 500) String> recentHistory;
}
