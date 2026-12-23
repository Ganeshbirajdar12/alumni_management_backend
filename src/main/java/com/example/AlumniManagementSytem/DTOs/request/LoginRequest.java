package com.example.AlumniManagementSytem.DTOs.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
public class LoginRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    private String email;

    @NotBlank(message = "Password is required")
    private String password;

    private String deviceInfo;
    private String ipAddress;

    @NotBlank(message = "CAPTCHA verification is required")
    private String captchaId;

    @NotBlank(message = "Please enter the CAPTCHA code")
    private String captchaAnswer;

    public LoginRequest(
            String email,
            String password,
            String deviceInfo,
            String ipAddress,
            String captchaId,
            String captchaAnswer
    ) {
        this.email = email != null ? email.trim() : null;
        this.password = password;
        this.deviceInfo = deviceInfo;
        this.ipAddress = ipAddress;
        this.captchaId = captchaId != null ? captchaId.trim() : null;
        this.captchaAnswer = captchaAnswer != null ? captchaAnswer.trim() : null;
    }

    public void setEmail(String email) {
        this.email = email != null ? email.trim() : null;
    }
}