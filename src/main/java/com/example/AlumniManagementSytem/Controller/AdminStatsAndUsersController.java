package com.example.AlumniManagementSytem.Controller;

import com.example.AlumniManagementSytem.DTOs.response.AdminStatsResponse;
import com.example.AlumniManagementSytem.DTOs.response.PaginatedResponse;
import com.example.AlumniManagementSytem.DTOs.response.UserResponse;
import com.example.AlumniManagementSytem.Exception.BadRequestException;
import com.example.AlumniManagementSytem.Exception.ResourceNotFoundException;
import com.example.AlumniManagementSytem.Model.User;
import com.example.AlumniManagementSytem.Repository.EventRepository;
import com.example.AlumniManagementSytem.Repository.PromotionRequestRepository;
import com.example.AlumniManagementSytem.Repository.RefreshTokenRepository;
import com.example.AlumniManagementSytem.Repository.UserRepository;
import com.example.AlumniManagementSytem.Service.AuditService;
import com.example.AlumniManagementSytem.enums.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
@Tag(name = "Admin Dashboard & Users", description = "Admin statistics and student/alumni management APIs")
public class AdminStatsAndUsersController {

    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final PromotionRequestRepository promotionRequestRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditService auditService;

    @GetMapping("/stats")
    @Operation(summary = "Get admin dashboard statistics")
    public ResponseEntity<AdminStatsResponse> getStats() {
        long totalUsers = userRepository.countByIsDeletedFalse();
        long totalStudents = userRepository.countByRoleAndIsDeletedFalse(UserRole.ROLE_STUDENT);
        long totalAlumni = userRepository.countByRoleAndIsDeletedFalse(UserRole.ROLE_ALUMNI);
        long totalAdmins = userRepository.countByRoleInAndIsDeletedFalse(
                List.of(UserRole.ROLE_ADMIN, UserRole.ROLE_SUPER_ADMIN)
        );
        long totalEvents = eventRepository.countByIsDeletedFalse();
        long pendingPromotions = promotionRequestRepository.countByStatus("PENDING_APPROVAL");

        return ResponseEntity.ok(AdminStatsResponse.builder()
                .totalUsers(totalUsers)
                .totalStudents(totalStudents)
                .totalAlumni(totalAlumni)
                .totalAdmins(totalAdmins)
                .totalEvents(totalEvents)
                .pendingPromotions(pendingPromotions)
                .build());
    }

    @GetMapping("/users")
    @Operation(summary = "List and filter students, alumni, and faculty users")
    public ResponseEntity<PaginatedResponse<UserResponse>> getUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UserRole role) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("isDeleted")));

            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            } else {
                predicates.add(root.get("role").in(
                        UserRole.ROLE_STUDENT, UserRole.ROLE_ALUMNI, UserRole.ROLE_FACULTY
                ));
            }

            if (search != null && !search.trim().isEmpty()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("firstName")), pattern),
                        cb.like(cb.lower(root.get("lastName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("department"), "")), pattern)
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<UserResponse> usersPage = userRepository.findAll(spec, pageable).map(this::mapToUserResponse);
        return ResponseEntity.ok(PaginatedResponse.fromPage(usersPage));
    }

    @PutMapping("/users/{id}/deactivate")
    @Transactional
    @Operation(summary = "Deactivate a student, alumni, or faculty account")
    public ResponseEntity<Map<String, String>> deactivateUser(@PathVariable Long id, Authentication auth) {
        User target = findManageableUser(id);
        target.setIsActive(false);
        userRepository.save(target);
        refreshTokenRepository.revokeAllUserTokens(target.getId());

        User actor = getActor(auth);
        auditService.log(
                actor != null ? actor.getId() : null,
                auth != null ? auth.getName() : "SYSTEM",
                "USER_DEACTIVATED",
                target.getId(),
                target.getEmail(),
                "User account deactivated"
        );

        return ResponseEntity.ok(Map.of("message", "User deactivated"));
    }

    @PutMapping("/users/{id}/activate")
    @Transactional
    @Operation(summary = "Activate a student, alumni, or faculty account")
    public ResponseEntity<Map<String, String>> activateUser(@PathVariable Long id, Authentication auth) {
        User target = findManageableUser(id);
        target.setIsActive(true);
        userRepository.save(target);

        User actor = getActor(auth);
        auditService.log(
                actor != null ? actor.getId() : null,
                auth != null ? auth.getName() : "SYSTEM",
                "USER_ACTIVATED",
                target.getId(),
                target.getEmail(),
                "User account activated"
        );

        return ResponseEntity.ok(Map.of("message", "User activated"));
    }

    private User findManageableUser(Long id) {
        User target = userRepository.findById(id)
                .filter(u -> Boolean.FALSE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        if (target.getRole() == UserRole.ROLE_ADMIN || target.getRole() == UserRole.ROLE_SUPER_ADMIN) {
            throw new BadRequestException("Cannot manage admin accounts from this endpoint");
        }
        return target;
    }

    private User getActor(Authentication auth) {
        if (auth == null || auth.getName() == null) {
            return null;
        }
        return userRepository.findByEmail(auth.getName().toLowerCase()).orElse(null);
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
                .emailVerified(user.getEmailVerified())
                .profileCompleted(user.getProfileCompleted())
                .lastLoginAt(user.getLastLoginAt())
                .emailNotifications(user.getEmailNotifications())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .isActive(user.getIsActive())
                .build();
    }
}
