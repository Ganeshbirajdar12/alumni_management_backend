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

    public LoginRequest(String email, String password, String deviceInfo, String ipAddress) {
        this.email = email != null ? email.trim() : null;
        this.password = password;
        this.deviceInfo = deviceInfo;
        this.ipAddress = ipAddress;
    }

    public void setEmail(String email) {
        this.email = email != null ? email.trim() : null;
    }
}