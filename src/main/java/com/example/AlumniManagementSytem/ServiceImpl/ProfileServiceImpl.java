package com.example.AlumniManagementSytem.ServiceImpl;


import com.example.AlumniManagementSytem.DTOs.request.ProfileUpdateRequest;
import com.example.AlumniManagementSytem.DTOs.response.ProfileResponse;
import com.example.AlumniManagementSytem.Exception.BadRequestException;
import com.example.AlumniManagementSytem.Exception.DuplicateResourceException;
import com.example.AlumniManagementSytem.Exception.ResourceNotFoundException;
import com.example.AlumniManagementSytem.Model.User;
import com.example.AlumniManagementSytem.Repository.UserRepository;
import com.example.AlumniManagementSytem.Service.ProfileService;
import com.example.AlumniManagementSytem.enums.UserRole;
import com.example.AlumniManagementSytem.util.UrlValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProfileServiceImpl implements ProfileService {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public ProfileResponse getProfile(String email) {
        User user = userRepository.findByEmail(email.toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        return mapToProfileResponse(user);
    }

    @Override
    @Transactional(readOnly = true)
    public ProfileResponse getProfileById(Long id) {
        User user = userRepository.findById(id)
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()) && Boolean.FALSE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        return mapToPublicProfileResponse(user);
    }

    @Override
    @Transactional
    public ProfileResponse updateProfile(String email, ProfileUpdateRequest request) {
        User user = userRepository.findByEmail(email.toLowerCase())
                .filter(u -> Boolean.FALSE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        boolean canEditWorkInfo = user.getRole() != UserRole.ROLE_STUDENT;

        // Validate URLs before mutating entity
        UrlValidator.validateHttpUrlOrNull(request.getProfilePicture(), "Profile picture URL");
        UrlValidator.validateHttpUrlOrNull(request.getLinkedinUrl(), "LinkedIn URL");
        UrlValidator.validateHttpUrlOrNull(request.getGithubUrl(), "GitHub URL");
        UrlValidator.validateHttpUrlOrNull(request.getTwitterUrl(), "Twitter URL");
        UrlValidator.validateHttpUrlOrNull(request.getPersonalWebsite(), "Personal website URL");

        // Always allowed fields
        if (request.getFirstName() != null && !request.getFirstName().isBlank()) {
            user.setFirstName(request.getFirstName().trim());
        }
        if (request.getLastName() != null && !request.getLastName().isBlank()) {
            user.setLastName(request.getLastName().trim());
        }
        if (request.getPhoneNumber() != null) {
            String phone = UrlValidator.normalizeBlankToNull(request.getPhoneNumber());
            if (phone != null && !phone.equals(user.getPhoneNumber()) && userRepository.existsByPhoneNumber(phone)) {
                throw new DuplicateResourceException("User", "phone number", phone);
            }
            user.setPhoneNumber(phone);
        }
        if (request.getGraduationYear() != null) {
            user.setGraduationYear(UrlValidator.normalizeBlankToNull(request.getGraduationYear()));
        }
        if (request.getDepartment() != null) {
            user.setDepartment(UrlValidator.normalizeBlankToNull(request.getDepartment()));
        }
        if (request.getDegree() != null) {
            user.setDegree(UrlValidator.normalizeBlankToNull(request.getDegree()));
        }
        if (request.getRollNumber() != null) {
            String roll = UrlValidator.normalizeBlankToNull(request.getRollNumber());
            if (roll != null && !roll.equals(user.getRollNumber()) && userRepository.existsByRollNumber(roll)) {
                throw new DuplicateResourceException("User", "roll number", roll);
            }
            user.setRollNumber(roll);
        }
        if (request.getLocation() != null) user.setLocation(UrlValidator.normalizeBlankToNull(request.getLocation()));
        if (request.getProfilePicture() != null) user.setProfilePicture(UrlValidator.normalizeBlankToNull(request.getProfilePicture()));
        if (request.getBio() != null) user.setBio(UrlValidator.normalizeBlankToNull(request.getBio()));
        if (request.getSkills() != null) user.setSkills(UrlValidator.normalizeBlankToNull(request.getSkills()));
        if (request.getLinkedinUrl() != null) user.setLinkedinUrl(UrlValidator.normalizeBlankToNull(request.getLinkedinUrl()));
        if (request.getGithubUrl() != null) user.setGithubUrl(UrlValidator.normalizeBlankToNull(request.getGithubUrl()));
        if (request.getTwitterUrl() != null) user.setTwitterUrl(UrlValidator.normalizeBlankToNull(request.getTwitterUrl()));
        if (request.getPersonalWebsite() != null) user.setPersonalWebsite(UrlValidator.normalizeBlankToNull(request.getPersonalWebsite()));
        if (request.getEmailNotifications() != null) user.setEmailNotifications(request.getEmailNotifications());

        // Work info — allowed for ALUMNI, ADMIN, SUPER_ADMIN, FACULTY (students restricted)
        if (canEditWorkInfo) {
            if (request.getCurrentCompany() != null) user.setCurrentCompany(UrlValidator.normalizeBlankToNull(request.getCurrentCompany()));
            if (request.getCurrentPosition() != null) user.setCurrentPosition(UrlValidator.normalizeBlankToNull(request.getCurrentPosition()));
            if (request.getIndustry() != null) user.setIndustry(UrlValidator.normalizeBlankToNull(request.getIndustry()));
            if (request.getYearsOfExperience() != null) user.setYearsOfExperience(request.getYearsOfExperience());
        } else {
            boolean triedToUpdateWorkInfo =
                    request.getCurrentCompany() != null ||
                            request.getCurrentPosition() != null ||
                            request.getIndustry() != null ||
                            request.getYearsOfExperience() != null;

            if (triedToUpdateWorkInfo) {
                throw new BadRequestException(
                        "Only alumni can update professional information. " +
                                "Please request a promotion to unlock these fields."
                );
            }
        }

        // Update profile completion flag
        user.setProfileCompleted(isProfileComplete(user));

        user = userRepository.save(user);
        log.info("Profile updated for {} (role: {})", email, user.getRole());

        return mapToProfileResponse(user);
    }

    @Override
    @Transactional
    public ProfileResponse updateProfilePicture(String email, String profilePictureUrl) {
        UrlValidator.validateHttpUrlOrNull(profilePictureUrl, "Profile picture URL");

        User user = userRepository.findByEmail(email.toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        user.setProfilePicture(UrlValidator.normalizeBlankToNull(profilePictureUrl));
        user = userRepository.save(user);

        log.info("Profile picture updated for user: {}", email);
        return mapToProfileResponse(user);
    }

    @Override
    @Transactional
    public void deleteProfilePicture(String email) {
        User user = userRepository.findByEmail(email.toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        user.setProfilePicture(null);
        userRepository.save(user);

        log.info("Profile picture deleted for user: {}", email);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isProfileComplete(String email) {
        User user = userRepository.findByEmail(email.toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        return isProfileComplete(user);
    }

    private boolean isProfileComplete(User user) {
        boolean basicComplete =
                user.getFirstName() != null && !user.getFirstName().isEmpty() &&
                user.getLastName() != null && !user.getLastName().isEmpty() &&
                user.getPhoneNumber() != null && !user.getPhoneNumber().isEmpty() &&
                user.getGraduationYear() != null && !user.getGraduationYear().isEmpty() &&
                user.getDepartment() != null && !user.getDepartment().isEmpty() &&
                user.getLocation() != null && !user.getLocation().isEmpty();

        if (user.getRole() == UserRole.ROLE_STUDENT) {
            return basicComplete;
        }
        return basicComplete &&
                user.getCurrentCompany() != null && !user.getCurrentCompany().isEmpty() &&
                user.getCurrentPosition() != null && !user.getCurrentPosition().isEmpty();
    }

    private ProfileResponse mapToPublicProfileResponse(User user) {
        return ProfileResponse.builder()
                .id(user.getId())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .fullName(user.getFullName())
                .role(user.getRole())
                .graduationYear(user.getGraduationYear())
                .department(user.getDepartment())
                .degree(user.getDegree())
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
                .profileCompleted(user.getProfileCompleted())
                .build();
    }

    private ProfileResponse mapToProfileResponse(User user) {
        return ProfileResponse.builder()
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
                .emailNotifications(user.getEmailNotifications())
                .lastLoginAt(user.getLastLoginAt())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}