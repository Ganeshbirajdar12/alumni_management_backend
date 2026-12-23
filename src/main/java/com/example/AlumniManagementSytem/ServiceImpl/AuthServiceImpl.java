package com.example.AlumniManagementSytem.ServiceImpl;

import com.example.AlumniManagementSytem.DTOs.request.ChangePasswordRequest;
import com.example.AlumniManagementSytem.DTOs.request.LoginRequest;
import com.example.AlumniManagementSytem.DTOs.request.RefreshTokenRequest;
import com.example.AlumniManagementSytem.DTOs.request.RegisterRequest;
import com.example.AlumniManagementSytem.DTOs.response.AuthResponse;
import com.example.AlumniManagementSytem.DTOs.response.UserResponse;
import com.example.AlumniManagementSytem.Exception.BadRequestException;
import com.example.AlumniManagementSytem.Exception.DuplicateResourceException;
import com.example.AlumniManagementSytem.Exception.ResourceNotFoundException;
import com.example.AlumniManagementSytem.Exception.UnauthorizedException;
import com.example.AlumniManagementSytem.Model.RefreshToken;
import com.example.AlumniManagementSytem.Model.User;
import com.example.AlumniManagementSytem.Repository.RefreshTokenRepository;
import com.example.AlumniManagementSytem.Repository.UserRepository;
import com.example.AlumniManagementSytem.Security.JwtTokenProvider;
import com.example.AlumniManagementSytem.Service.AuthService;
import com.example.AlumniManagementSytem.Service.CaptchaService;
import com.example.AlumniManagementSytem.enums.TokenType;
import com.example.AlumniManagementSytem.enums.UserRole;
import com.example.AlumniManagementSytem.util.UrlValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuthenticationManager authenticationManager;
    private final EmailService emailService;
    private final CaptchaService captchaService;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.getEmail().toLowerCase().trim();
        String phone = UrlValidator.normalizeBlankToNull(request.getPhoneNumber());
        String graduationYear = UrlValidator.normalizeBlankToNull(request.getGraduationYear());
        String department = UrlValidator.normalizeBlankToNull(request.getDepartment());
        String degree = UrlValidator.normalizeBlankToNull(request.getDegree());
        String rollNumber = UrlValidator.normalizeBlankToNull(request.getRollNumber());

        log.info("Registering new user with email: {}", normalizedEmail);

        // Check if email already exists
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("User", "email", normalizedEmail);
        }

        // Check if phone number already exists
        if (phone != null && userRepository.existsByPhoneNumber(phone)) {
            throw new DuplicateResourceException("User", "phone number", phone);
        }

        // Check if roll number already exists (if provided)
        if (rollNumber != null && userRepository.existsByRollNumber(rollNumber)) {
            throw new DuplicateResourceException("User", "roll number", rollNumber);
        }

        // Create new user
        User user = User.builder()
                .email(normalizedEmail)
                .password(passwordEncoder.encode(request.getPassword()))
                .firstName(request.getFirstName().trim())
                .lastName(request.getLastName().trim())
                .phoneNumber(phone)
                .role(UserRole.ROLE_STUDENT)
                .graduationYear(graduationYear)
                .department(department)
                .degree(degree)
                .rollNumber(rollNumber)
                .emailVerified(false)
                .profileCompleted(false)
                .emailNotifications(true)
                .isActive(true)
                .isDeleted(false)
                .build();

        // Save user
        user = userRepository.save(user);
        log.info("User registered successfully with ID: {}", user.getId());

        // Send verification email (non-fatal if SMTP unavailable)
        try {
            String verifyToken = jwtTokenProvider.generateEmailVerificationToken(user.getEmail());
            emailService.sendEmailVerification(user.getEmail(), user.getFullName(), verifyToken);
        } catch (Exception e) {
            log.warn("Could not send verification email to {}: {}", user.getEmail(), e.getMessage());
        }

        // Authenticate user
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.getPassword())
        );

        SecurityContextHolder.getContext().setAuthentication(authentication);

        // Generate tokens
        String accessToken = jwtTokenProvider.generateAccessToken(authentication);
        String refreshToken = generateRefreshToken(user);

        // Build response
        return buildAuthResponse(user, accessToken, refreshToken, true);
    }

    @Override
    @Transactional(noRollbackFor = {BadCredentialsException.class, UnauthorizedException.class})
    public AuthResponse login(LoginRequest request) {
        // Verify single-use CAPTCHA before credential checks
        if (!captchaService.validateAndConsume(request.getCaptchaId(), request.getCaptchaAnswer())) {
            throw new BadRequestException("Invalid or expired CAPTCHA. Please try again.");
        }

        String normalizedEmail = request.getEmail().toLowerCase().trim();
        log.info("User login attempt with email: {}", normalizedEmail);

        // Return same 401 message for unknown email to prevent user enumeration
        User user = userRepository.findByEmail(normalizedEmail)
                .filter(u -> Boolean.FALSE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        // Check if user is active
        if (Boolean.FALSE.equals(user.getIsActive())) {
            log.warn("Login attempt on deactivated account: {}", normalizedEmail);
            throw new UnauthorizedException("Account is deactivated. Please contact support.");
        }

        // Check if account is locked
        if (!user.isAccountNonLocked()) {
            log.warn("Login attempt on locked account: {}", normalizedEmail);
            throw new UnauthorizedException("Account is temporarily locked due to too many failed attempts. " +
                    "Please try again after 30 minutes or contact support.");
        }

        try {
            // Authenticate
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, request.getPassword())
            );

            SecurityContextHolder.getContext().setAuthentication(authentication);

            // Record successful login
            user.recordLoginSuccess(request.getIpAddress());
            userRepository.save(user);

            // Revoke all previous refresh tokens for security
            refreshTokenRepository.revokeAllUserTokens(user.getId());

            // Generate new tokens
            String accessToken = jwtTokenProvider.generateAccessToken(authentication);
            String refreshToken = generateRefreshToken(user);

            log.info("User logged in successfully: {}", user.getEmail());

            return buildAuthResponse(user, accessToken, refreshToken, false);

        } catch (BadCredentialsException e) {
            // Persist failed login attempt and potential lockout (noRollbackFor prevents rollback!)
            user.recordLoginFailure();
            userRepository.save(user);

            log.warn("Failed login attempt ({}/5) for user: {}", user.getFailedLoginAttempts(), normalizedEmail);
            throw e;
        }
    }

    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        String requestRefreshToken = request.getRefreshToken();

        if (!jwtTokenProvider.validateToken(requestRefreshToken)
                || !TokenType.REFRESH_TOKEN.name().equals(jwtTokenProvider.getTokenType(requestRefreshToken))) {
            throw new UnauthorizedException("Invalid refresh token");
        }

        return refreshTokenRepository.findByToken(requestRefreshToken)
                .map(token -> {
                    User user = token.getUser();

                    // Validate token flags
                    if (Boolean.TRUE.equals(token.getIsRevoked())) {
                        throw new UnauthorizedException("Refresh token has been revoked");
                    }

                    if (Boolean.TRUE.equals(token.getIsUsed())) {
                        // Token reuse detected - revoke all tokens (committed thanks to noRollbackFor!)
                        refreshTokenRepository.revokeAllUserTokens(user.getId());
                        log.warn("Token reuse detected for user: {}", user.getEmail());
                        throw new UnauthorizedException("Token reuse detected. All sessions have been invalidated.");
                    }

                    if (token.isExpired()) {
                        throw new UnauthorizedException("Refresh token has expired. Please login again.");
                    }

                    // Ensure account is still active, not deleted, and not locked
                    if (Boolean.FALSE.equals(user.getIsActive()) || Boolean.TRUE.equals(user.getIsDeleted())) {
                        refreshTokenRepository.revokeAllUserTokens(user.getId());
                        throw new UnauthorizedException("Account is deactivated. Please contact support.");
                    }

                    if (!user.isAccountNonLocked()) {
                        throw new UnauthorizedException("Account is temporarily locked. Please try again later.");
                    }

                    // Mark current token as used (token rotation)
                    token.setIsUsed(true);
                    refreshTokenRepository.save(token);

                    // Generate new tokens INCLUDING authorities claim
                    var authorities = user.getAuthorities().stream()
                            .map(GrantedAuthority::getAuthority)
                            .collect(Collectors.toSet());
                    String accessToken = jwtTokenProvider.generateAccessToken(user.getEmail(), authorities);
                    String newRefreshToken = generateRefreshToken(user);

                    log.info("Token refreshed successfully for user: {}", user.getEmail());

                    return buildAuthResponse(user, accessToken, newRefreshToken, false);
                })
                .orElseThrow(() -> {
                    log.warn("Refresh token not found in store");
                    return new UnauthorizedException("Invalid refresh token");
                });
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isEmpty()) {
            refreshTokenRepository.revokeToken(refreshToken);
            log.info("User logged out successfully, refresh token revoked");
        }
    }

    @Override
    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        User user = userRepository.findByEmail(email.toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        // Verify current password
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }

        // Check if new password is same as old
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new BadRequestException("New password must be different from current password");
        }

        // Validate new password matches confirmation
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("New password and confirmation don't match");
        }

        // Update password
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        // Revoke all tokens for security
        refreshTokenRepository.revokeAllUserTokens(user.getId());

        log.info("Password changed successfully for user: {}", email);
    }

    @Override
    @Transactional
    public void verifyEmail(String token) {
        if (!jwtTokenProvider.validateToken(token)
                || !TokenType.EMAIL_VERIFICATION_TOKEN.name().equals(jwtTokenProvider.getTokenType(token))) {
            throw new BadRequestException("Invalid or expired email verification token");
        }

        String email = jwtTokenProvider.getEmailFromToken(token);

        User user = userRepository.findByEmail(email.toLowerCase())
                .filter(u -> Boolean.FALSE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (Boolean.TRUE.equals(user.getEmailVerified())) {
            throw new BadRequestException("Email is already verified");
        }

        user.setEmailVerified(true);
        userRepository.save(user);

        log.info("Email verified successfully for user: {}", email);
    }

    @Override
    @Transactional
    public void forgotPassword(String email) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Email is required");
        }
        String normalizedEmail = email.toLowerCase().trim();

        // Silently succeed if user doesn't exist to prevent user enumeration
        userRepository.findByEmail(normalizedEmail)
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()) && Boolean.FALSE.equals(u.getIsDeleted()))
                .ifPresent(user -> {
                    String resetToken = jwtTokenProvider.generatePasswordResetToken(user.getEmail());
                    emailService.sendPasswordResetEmail(user.getEmail(), user.getFullName(), resetToken);
                    log.info("Password reset email triggered for user: {}", normalizedEmail);
                });
    }

    @Override
    @Transactional
    public void resetPassword(String token, String newPassword) {
        if (!jwtTokenProvider.validateToken(token)
                || !TokenType.PASSWORD_RESET_TOKEN.name().equals(jwtTokenProvider.getTokenType(token))) {
            throw new BadRequestException("Invalid or expired password reset token");
        }

        String email = jwtTokenProvider.getEmailFromToken(token);

        User user = userRepository.findByEmail(email.toLowerCase())
                .filter(u -> Boolean.FALSE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setAccountLocked(false);
        user.setAccountLockedUntil(null);
        user.setFailedLoginAttempts(0);
        userRepository.save(user);

        // Revoke all tokens
        refreshTokenRepository.revokeAllUserTokens(user.getId());

        log.info("Password reset successfully for user: {}", email);
    }

    // ==================== Private Helper Methods ====================

    private String generateRefreshToken(User user) {
        String token = jwtTokenProvider.generateRefreshToken(user.getEmail());

        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .token(token)
                .tokenType(TokenType.REFRESH_TOKEN.name())
                .expiryDate(Instant.now().plusMillis(jwtTokenProvider.getRefreshTokenExpiration()))
                .isRevoked(false)
                .isUsed(false)
                .build();

        refreshTokenRepository.save(refreshToken);
        user.addRefreshToken(refreshToken);

        return token;
    }

    private AuthResponse buildAuthResponse(User user, String accessToken,
                                           String refreshToken, boolean isFirstLogin) {
        UserResponse userResponse = mapToUserResponse(user);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresAt(Instant.now().plusMillis(jwtTokenProvider.getAccessTokenExpiration()))
                .user(userResponse)
                .firstLogin(isFirstLogin)
                .build();
    }

    private UserResponse mapToUserResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .fullName(user.getFullName())
                .phoneNumber(user.getPhoneNumber())
                .role(user.getRole())
                .graduationYear(user.getGraduationYear())
                .department(user.getDepartment())
                .degree(user.getDegree())
                .rollNumber(user.getRollNumber())
                .currentCompany(user.getCurrentCompany())
                .currentPosition(user.getCurrentPosition())
                .industry(user.getIndustry())
                .yearsOfExperience(user.getYearsOfExperience())
                .location(user.getLocation())
                .profilePicture(user.getProfilePicture())
                .bio(user.getBio())
                .skills(user.getSkills())
                .linkedinUrl(user.getLinkedinUrl())
                .githubUrl(user.getGithubUrl())
                .twitterUrl(user.getTwitterUrl())
                .personalWebsite(user.getPersonalWebsite())
                .emailVerified(user.getEmailVerified())
                .profileCompleted(user.getProfileCompleted())
                .lastLoginAt(user.getLastLoginAt())
                .emailNotifications(user.getEmailNotifications())
                .isActive(user.getIsActive())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}