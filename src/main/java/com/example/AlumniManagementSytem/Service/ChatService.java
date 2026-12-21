package com.example.AlumniManagementSytem.Service;

import com.example.AlumniManagementSytem.DTOs.request.ChatRequest;
import com.example.AlumniManagementSytem.DTOs.response.ChatResponse;

public interface ChatService {

    ChatResponse handleMessage(String userEmail, ChatRequest request, String ipAddress);

    boolean isAiConfigured();
}
