package com.example.AlumniManagementSytem.DTOs.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatResponse {

    private String reply;
    private String interactionId;
    private boolean resolved;
    private boolean escalated;
    private boolean adminNotified;
    private String ticketId;
    private String category;
    private boolean aiPowered;
}
