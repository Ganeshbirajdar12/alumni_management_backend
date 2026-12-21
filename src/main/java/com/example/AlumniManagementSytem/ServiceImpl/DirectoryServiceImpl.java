package com.example.AlumniManagementSytem.ServiceImpl;

import com.example.AlumniManagementSytem.DTOs.request.DirectorySearchRequest;
import com.example.AlumniManagementSytem.DTOs.response.AlumniDirectoryResponse;
import com.example.AlumniManagementSytem.DTOs.response.DirectoryFilterOptionsResponse;
import com.example.AlumniManagementSytem.DTOs.response.PaginatedResponse;
import com.example.AlumniManagementSytem.Exception.ResourceNotFoundException;
import com.example.AlumniManagementSytem.Model.User;
import com.example.AlumniManagementSytem.Repository.UserRepository;
import com.example.AlumniManagementSytem.Service.DirectoryService;
import com.example.AlumniManagementSytem.enums.UserRole;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class DirectoryServiceImpl implements DirectoryService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "firstName", "graduationYear", "currentCompany", "location", "createdAt"
    );

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<AlumniDirectoryResponse> searchAlumni(DirectorySearchRequest request) {
        int page = request.getPage() != null && request.getPage() >= 0 ? request.getPage() : 0;
        int size = request.getSize() != null && request.getSize() > 0 && request.getSize() <= 50
                ? request.getSize()
                : 9;

        String sortBy = request.getSortBy() != null && ALLOWED_SORT_FIELDS.contains(request.getSortBy())
                ? request.getSortBy()
                : "firstName";

        Sort.Direction direction = "desc".equalsIgnoreCase(request.getSortDirection())
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;

        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, sortBy));

        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("role"), UserRole.ROLE_ALUMNI));
            predicates.add(cb.isTrue(root.get("isActive")));
            predicates.add(cb.isFalse(root.get("isDeleted")));

            if (hasText(request.getSearchTerm())) {
                String pattern = "%" + request.getSearchTerm().trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("firstName")), pattern),
                        cb.like(cb.lower(root.get("lastName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("currentCompany"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("currentPosition"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("skills"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("department"), "")), pattern)
                ));
            }
            if (hasText(request.getDepartment())) {
                predicates.add(cb.equal(cb.lower(root.get("department")), request.getDepartment().trim().toLowerCase()));
            }
            if (hasText(request.getGraduationYear())) {
                predicates.add(cb.equal(root.get("graduationYear"), request.getGraduationYear().trim()));
            }
            if (hasText(request.getCompany())) {
                predicates.add(cb.like(cb.lower(cb.coalesce(root.get("currentCompany"), "")),
                        "%" + request.getCompany().trim().toLowerCase() + "%"));
            }
            if (hasText(request.getIndustry())) {
                predicates.add(cb.equal(cb.lower(root.get("industry")), request.getIndustry().trim().toLowerCase()));
            }
            if (hasText(request.getLocation())) {
                predicates.add(cb.like(cb.lower(cb.coalesce(root.get("location"), "")),
                        "%" + request.getLocation().trim().toLowerCase() + "%"));
            }
            if (hasText(request.getDegree())) {
                predicates.add(cb.equal(cb.lower(root.get("degree")), request.getDegree().trim().toLowerCase()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<AlumniDirectoryResponse> resultPage = userRepository.findAll(spec, pageable)
                .map(this::mapToDirectoryResponse);

        return PaginatedResponse.fromPage(resultPage);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AlumniDirectoryResponse> getFeaturedAlumni() {
        return userRepository.findFeaturedAlumni(PageRequest.of(0, 6))
                .stream()
                .map(this::mapToDirectoryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DirectoryFilterOptionsResponse getFilterOptions() {
        return DirectoryFilterOptionsResponse.builder()
                .departments(userRepository.findDistinctAlumniDepartments())
                .graduationYears(userRepository.findDistinctAlumniGraduationYears())
                .industries(userRepository.findDistinctAlumniIndustries())
                .degrees(userRepository.findDistinctAlumniDegrees())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public AlumniDirectoryResponse getAlumniById(Long id) {
        User alumni = userRepository.findById(id)
                .filter(u -> u.getRole() == UserRole.ROLE_ALUMNI)
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()))
                .filter(u -> Boolean.FALSE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("Alumni", "id", id));
        return mapToDirectoryResponse(alumni);
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private AlumniDirectoryResponse mapToDirectoryResponse(User user) {
        return AlumniDirectoryResponse.builder()
                .id(user.getId())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .fullName(user.getFullName())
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
}
