package com.example.AlumniManagementSytem.Controller;

import com.example.AlumniManagementSytem.DTOs.request.VerifyOtpRequest;
import com.example.AlumniManagementSytem.DTOs.response.PromotionRequestResponse;
import com.example.AlumniManagementSytem.Service.PromotionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/promotion")
@RequiredArgsConstructor
public class PromotionController {

    private final PromotionService promotionService;

    /**
     * STEP 1: Student requests OTP
     * POST /api/v1/promotion/request-otp
     */
    @PostMapping("/request-otp")
    public ResponseEntity<Map<String, String>> requestOtp(Authentication authentication) {
        String email = authentication.getName();
        promotionService.requestOtp(email);
        return ResponseEntity.ok(Map.of(
                "message", "OTP sent to your email. Valid for 10 minutes.",
                "status", "success"
        ));
    }

    /**
     * Resend OTP for an active PENDING_OTP request
     * POST /api/v1/promotion/resend-otp
     */
    @PostMapping("/resend-otp")
    public ResponseEntity<Map<String, String>> resendOtp(Authentication authentication) {
        promotionService.resendOtp(authentication.getName());
        return ResponseEntity.ok(Map.of(
                "message", "A new OTP has been sent to your email. Valid for 10 minutes.",
                "status", "success"
        ));
    }

    /**
     * STEP 2: Student verifies OTP
     * POST /api/v1/promotion/verify-otp
     */
    @PostMapping("/verify-otp")
    public ResponseEntity<PromotionRequestResponse> verifyOtp(
            @Valid @RequestBody VerifyOtpRequest request,
            Authentication authentication) {

        String email = authentication.getName();
        PromotionRequestResponse response = promotionService.verifyOtp(email, request.getOtp());
        return ResponseEntity.ok(response);
    }

    /**
     * Check my promotion status
     * GET /api/v1/promotion/status
     */
    @GetMapping("/status")
    public ResponseEntity<PromotionRequestResponse> getStatus(Authentication authentication) {
        String email = authentication.getName();
        return ResponseEntity.ok(promotionService.getMyStatus(email));
    }
}