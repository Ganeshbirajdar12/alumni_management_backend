package com.example.AlumniManagementSytem.ServiceImpl;

import com.example.AlumniManagementSytem.DTOs.response.PromotionRequestResponse;
import com.example.AlumniManagementSytem.Exception.BadRequestException;
import com.example.AlumniManagementSytem.Exception.ResourceNotFoundException;
import com.example.AlumniManagementSytem.Model.PromotionRequest;
import com.example.AlumniManagementSytem.Model.User;
import com.example.AlumniManagementSytem.Repository.PromotionRequestRepository;
import com.example.AlumniManagementSytem.Repository.UserRepository;
import com.example.AlumniManagementSytem.Service.AuditService;
import com.example.AlumniManagementSytem.Service.PromotionService;
import com.example.AlumniManagementSytem.enums.UserRole;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PromotionServiceImpl implements PromotionService {

    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PromotionRequestRepository promotionRepository;
    private final EmailService emailService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    // ==================== STUDENT SIDE ====================

    @Override
    @Transactional
    public void requestOtp(String studentEmail) {
        log.info("OTP requested by: {}", studentEmail);

        // 1. Find user
        User student = userRepository.findByEmail(studentEmail.toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // 2. Only ROLE_STUDENT may request promotion to alumni
        if (student.getRole() == UserRole.ROLE_ALUMNI) {
            throw new BadRequestException("You are already an alumni!");
        }
        if (student.getRole() != UserRole.ROLE_STUDENT) {
            throw new BadRequestException("Only student accounts can request alumni promotion");
        }

        // 3. Expire stale PENDING_OTP requests before checking duplicates
        promotionRepository.findTopByUserIdAndStatusOrderByRequestedAtDesc(student.getId(), "PENDING_OTP")
                .ifPresent(existing -> {
                    if (LocalDateTime.now().isAfter(existing.getOtpExpiresAt())) {
                        existing.setStatus("EXPIRED");
                        promotionRepository.save(existing);
                    }
                });

        // 4. Check for existing active pending requests
        boolean hasPending = promotionRepository.existsByUserIdAndStatusIn(
                student.getId(),
                Arrays.asList("PENDING_OTP", "PENDING_APPROVAL")
        );
        if (hasPending) {
            throw new BadRequestException("You already have a pending promotion request");
        }

        // 5. Enforce 24h cooldown only after a REJECTED request
        promotionRepository.findTopByUserIdOrderByRequestedAtDesc(student.getId())
                .filter(last -> "REJECTED".equals(last.getStatus()))
                .ifPresent(lastRequest -> {
                    LocalDateTime refTime = lastRequest.getResolvedAt() != null
                            ? lastRequest.getResolvedAt()
                            : lastRequest.getRequestedAt();
                    LocalDateTime cooldownEnd = refTime.plusHours(24);
                    if (LocalDateTime.now().isBefore(cooldownEnd)) {
                        long minutesLeft = java.time.Duration.between(
                                LocalDateTime.now(), cooldownEnd).toMinutes();
                        throw new BadRequestException(
                                "Please wait " + minutesLeft + " more minutes before requesting again");
                    }
                });

        // 6. Generate OTP (6 digits via SecureRandom, stored BCrypt-hashed)
        String otp = generateOtp();

        // 7. Save promotion request
        PromotionRequest request = new PromotionRequest();
        request.setUserId(student.getId());
        request.setEmail(student.getEmail());
        request.setOtp(passwordEncoder.encode(otp));
        request.setOtpAttempts(0);
        request.setOtpExpiresAt(LocalDateTime.now().plusMinutes(10));
        request.setOtpVerified(false);
        request.setStatus("PENDING_OTP");
        request.setRequestedAt(LocalDateTime.now());
        promotionRepository.save(request);

        // 8. Send OTP email
        emailService.sendPromotionOtp(student.getEmail(), student.getFullName(), otp);

        log.info("OTP sent to {} (expires in 10 min)", studentEmail);
    }

    @Override
    @Transactional
    public void resendOtp(String studentEmail) {
        User student = userRepository.findByEmail(studentEmail.toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (student.getRole() != UserRole.ROLE_STUDENT) {
            throw new BadRequestException("Only student accounts can request alumni promotion");
        }

        PromotionRequest request = promotionRepository
                .findTopByUserIdAndStatusOrderByRequestedAtDesc(student.getId(), "PENDING_OTP")
                .orElseThrow(() -> new BadRequestException("No pending OTP request found. Please start a new request."));

        String newOtp = generateOtp();
        request.setOtp(passwordEncoder.encode(newOtp));
        request.setOtpAttempts(0);
        request.setOtpExpiresAt(LocalDateTime.now().plusMinutes(10));
        promotionRepository.save(request);

        emailService.sendPromotionOtp(student.getEmail(), student.getFullName(), newOtp);
        log.info("Resent OTP to {}", studentEmail);
    }

    @Override
    @Transactional(noRollbackFor = BadRequestException.class)
    public PromotionRequestResponse verifyOtp(String studentEmail, String otp) {
        log.info("OTP verification for: {}", studentEmail);

        // 1. Find student
        User student = userRepository.findByEmail(studentEmail.toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // 2. Find latest PENDING_OTP request
        PromotionRequest request = promotionRepository
                .findTopByUserIdAndStatusOrderByRequestedAtDesc(student.getId(), "PENDING_OTP")
                .orElseThrow(() -> new BadRequestException("No pending OTP request found"));

        // 3. Check if OTP expired
        if (LocalDateTime.now().isAfter(request.getOtpExpiresAt())) {
            request.setStatus("EXPIRED");
            promotionRepository.save(request);
            throw new BadRequestException("OTP has expired. Please request a new one.");
        }

        // 4. Enforce brute-force retry limit
        int attempts = request.getOtpAttempts() != null ? request.getOtpAttempts() : 0;
        if (attempts >= MAX_OTP_ATTEMPTS) {
            request.setStatus("EXPIRED");
            promotionRepository.save(request);
            throw new BadRequestException("Too many invalid attempts. Please request a new OTP.");
        }

        // 5. Verify OTP against BCrypt hash
        if (!passwordEncoder.matches(otp, request.getOtp())) {
            attempts++;
            request.setOtpAttempts(attempts);
            if (attempts >= MAX_OTP_ATTEMPTS) {
                request.setStatus("EXPIRED");
                promotionRepository.save(request);
                throw new BadRequestException("Too many invalid attempts. Please request a new OTP.");
            }
            promotionRepository.save(request);
            throw new BadRequestException("Invalid OTP (" + (MAX_OTP_ATTEMPTS - attempts) + " attempts remaining)");
        }

        // 6. Mark OTP as verified, status = PENDING_APPROVAL
        request.setOtpVerified(true);
        request.setStatus("PENDING_APPROVAL");
        promotionRepository.save(request);

        // 7. Send pending approval email
        emailService.sendPendingApprovalEmail(student.getEmail(), student.getFullName());

        log.info("OTP verified for {} - now pending admin approval", studentEmail);

        return mapToResponse(request, student);
    }

    @Override
    public PromotionRequestResponse getMyStatus(String studentEmail) {
        User student = userRepository.findByEmail(studentEmail.toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        PromotionRequest request = promotionRepository
                .findTopByUserIdOrderByRequestedAtDesc(student.getId())
                .orElse(null);

        if (request == null) {
            return null;
        }

        return mapToResponse(request, student);
    }

    // ==================== ADMIN SIDE ====================

    @Override
    public List<PromotionRequestResponse> getPendingRequests() {
        return promotionRepository.findByStatusOrderByRequestedAtAsc("PENDING_APPROVAL")
                .stream()
                .map(req -> {
                    User user = userRepository.findById(req.getUserId()).orElse(null);
                    return mapToResponse(req, user);
                })
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public PromotionRequestResponse approve(Long requestId, Long adminId, String remarks) {
        log.info("Admin {} approving request {}", adminId, requestId);

        // 1. Find request
        PromotionRequest request = promotionRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found"));

        // 2. Check status
        if (!"PENDING_APPROVAL".equals(request.getStatus())) {
            throw new BadRequestException("This request is not pending approval");
        }

        // 3. Find user
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // 4. Promote to alumni
        user.setRole(UserRole.ROLE_ALUMNI);
        userRepository.save(user);

        // 5. Update request
        request.setStatus("APPROVED");
        request.setAdminId(adminId);
        request.setAdminRemarks(remarks);
        request.setResolvedAt(LocalDateTime.now());
        promotionRepository.save(request);

        // 6. Audit log
        User admin = userRepository.findById(adminId).orElse(null);
        auditService.log(
                adminId,
                admin != null ? admin.getEmail() : "SYSTEM",
                "PROMOTION_APPROVED",
                user.getId(),
                user.getEmail(),
                "Promotion approved" + (remarks != null && !remarks.isBlank() ? ": " + remarks : "")
        );

        // 7. Send approval email
        emailService.sendApprovalEmail(user.getEmail(), user.getFullName());

        log.info("User {} promoted to ALUMNI by admin {}", user.getEmail(), adminId);

        return mapToResponse(request, user);
    }

    @Override
    @Transactional
    public PromotionRequestResponse reject(Long requestId, Long adminId, String reason) {
        log.info("Admin {} rejecting request {}", adminId, requestId);

        // 1. Find request
        PromotionRequest request = promotionRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found"));

        // 2. Check status
        if (!"PENDING_APPROVAL".equals(request.getStatus())) {
            throw new BadRequestException("This request is not pending approval");
        }

        // 3. Find user
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // 4. Update request
        request.setStatus("REJECTED");
        request.setAdminId(adminId);
        request.setAdminRemarks(reason);
        request.setResolvedAt(LocalDateTime.now());
        promotionRepository.save(request);

        // 5. Audit log
        User admin = userRepository.findById(adminId).orElse(null);
        auditService.log(
                adminId,
                admin != null ? admin.getEmail() : "SYSTEM",
                "PROMOTION_REJECTED",
                user.getId(),
                user.getEmail(),
                "Promotion rejected: " + reason
        );

        // 6. Send rejection email
        emailService.sendRejectionEmail(user.getEmail(), user.getFullName(), reason);

        log.info("Promotion rejected for user: {} by admin {}", user.getEmail(), adminId);

        return mapToResponse(request, user);
    }

    // ==================== HELPERS ====================

    private String generateOtp() {
        int otp = 100000 + SECURE_RANDOM.nextInt(900000);
        return String.valueOf(otp);
    }

    private PromotionRequestResponse mapToResponse(PromotionRequest request, User user) {
        return PromotionRequestResponse.builder()
                .id(request.getId())
                .userId(request.getUserId())
                .email(request.getEmail())
                .fullName(user != null ? user.getFullName() : null)
                .department(user != null ? user.getDepartment() : null)
                .graduationYear(user != null ? user.getGraduationYear() : null)
                .status(request.getStatus())
                .adminRemarks(request.getAdminRemarks())
                .requestedAt(request.getRequestedAt())
                .resolvedAt(request.getResolvedAt())
                .build();
    }
}