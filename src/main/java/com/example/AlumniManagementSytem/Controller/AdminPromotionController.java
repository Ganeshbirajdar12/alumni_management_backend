package com.example.AlumniManagementSytem.Controller;

import com.example.AlumniManagementSytem.DTOs.request.RejectPromotionRequest;
import com.example.AlumniManagementSytem.DTOs.response.PromotionRequestResponse;
import com.example.AlumniManagementSytem.Exception.ResourceNotFoundException;
import com.example.AlumniManagementSytem.Model.User;
import com.example.AlumniManagementSytem.Repository.UserRepository;
import com.example.AlumniManagementSytem.Service.PromotionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/promotions")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
public class AdminPromotionController {

    private final PromotionService promotionService;
    private final UserRepository userRepository;

    /**
     * Get all pending promotion requests
     * GET /api/v1/admin/promotions/pending
     */
    @GetMapping("/pending")
    public ResponseEntity<List<PromotionRequestResponse>> getPending() {
        return ResponseEntity.ok(promotionService.getPendingRequests());
    }

    /**
     * Approve a promotion
     * POST /api/v1/admin/promotions/{id}/approve
     */
    @PostMapping("/{id}/approve")
    public ResponseEntity<PromotionRequestResponse> approve(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body,
            Authentication auth) {

        Long adminId = getCurrentUserId(auth);
        String remarks = body != null ? body.get("remarks") : null;

        return ResponseEntity.ok(promotionService.approve(id, adminId, remarks));
    }

    /**
     * Reject a promotion
     * POST /api/v1/admin/promotions/{id}/reject
     */
    @PostMapping("/{id}/reject")
    public ResponseEntity<PromotionRequestResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody RejectPromotionRequest body,
            Authentication auth) {

        Long adminId = getCurrentUserId(auth);
        return ResponseEntity.ok(promotionService.reject(id, adminId, body.getReason()));
    }

    private Long getCurrentUserId(Authentication auth) {
        if (auth == null || auth.getName() == null) {
            throw new ResourceNotFoundException("Authentication required");
        }
        User admin = userRepository.findByEmail(auth.getName().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return admin.getId();
    }
}