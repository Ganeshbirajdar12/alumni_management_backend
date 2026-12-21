package com.example.AlumniManagementSytem.DTOs.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateProfilePictureRequest {

    @NotBlank(message = "Profile picture URL is required")
    @Size(max = 500, message = "Profile picture URL must not exceed 500 characters")
    private String profilePicture;
}
