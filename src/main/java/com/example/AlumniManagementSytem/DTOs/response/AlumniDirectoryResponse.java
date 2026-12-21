package com.example.AlumniManagementSytem.DTOs.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AlumniDirectoryResponse {
    private Long id;
    private String firstName;
    private String lastName;
    private String fullName;
    private String graduationYear;
    private String department;
    private String degree;
    private String currentCompany;
    private String currentPosition;
    private String industry;
    private Integer yearsOfExperience;
    private String location;
    private String profilePicture;
    private String bio;
    private String skills;
    private String linkedinUrl;
    private String githubUrl;
    private String twitterUrl;
    private String personalWebsite;
    private Boolean profileCompleted;
}
