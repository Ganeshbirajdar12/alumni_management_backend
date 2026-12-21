package com.example.AlumniManagementSytem.Repository;


import com.example.AlumniManagementSytem.Model.User;
import com.example.AlumniManagementSytem.enums.UserRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import com.example.AlumniManagementSytem.enums.UserRole;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    // Find users by role
    List<User> findByRole(UserRole role);

    Optional<User> findByEmailAndIsActiveTrue(String email);

    Optional<User> findByPhoneNumber(String phoneNumber);

    Optional<User> findByRollNumber(String rollNumber);

    Boolean existsByEmail(String email);

    Boolean existsByPhoneNumber(String phoneNumber);

    Boolean existsByRollNumber(String rollNumber);

    // Check if any user has this role (used by SuperAdminSeeder)
    boolean existsByRole(UserRole role);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.failedLoginAttempts = 0, u.accountLocked = false " +
            "WHERE u.email = :email")
    void resetFailedAttempts(@Param("email") String email);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.failedLoginAttempts = u.failedLoginAttempts + 1 " +
            "WHERE u.email = :email")
    void incrementFailedAttempts(@Param("email") String email);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.accountLocked = true, " +
            "u.accountLockedUntil = :lockTime WHERE u.email = :email")
    void lockAccount(@Param("email") String email,
                     @Param("lockTime") LocalDateTime lockTime);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.lastLoginAt = :loginTime, " +
            "u.lastLoginIp = :ipAddress WHERE u.email = :email")
    void updateLoginInfo(@Param("email") String email,
                         @Param("loginTime") LocalDateTime loginTime,
                         @Param("ipAddress") String ipAddress);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.emailVerified = true WHERE u.email = :email")
    void verifyEmail(@Param("email") String email);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.password = :newPassword WHERE u.email = :email")
    void updatePassword(@Param("email") String email,
                        @Param("newPassword") String newPassword);

    long countByRole(UserRole role);

    long countByIsDeletedFalse();

    long countByRoleAndIsDeletedFalse(UserRole role);

    long countByRoleInAndIsDeletedFalse(List<UserRole> roles);

    List<User> findByRoleInAndIsDeletedFalse(List<UserRole> roles);

    Page<User> findByIsDeletedFalse(Pageable pageable);

    @Query("SELECT DISTINCT u.department FROM User u " +
            "WHERE u.role = com.example.AlumniManagementSytem.enums.UserRole.ROLE_ALUMNI " +
            "AND u.isActive = true AND u.isDeleted = false AND u.department IS NOT NULL AND u.department <> '' " +
            "ORDER BY u.department ASC")
    List<String> findDistinctAlumniDepartments();

    @Query("SELECT DISTINCT u.graduationYear FROM User u " +
            "WHERE u.role = com.example.AlumniManagementSytem.enums.UserRole.ROLE_ALUMNI " +
            "AND u.isActive = true AND u.isDeleted = false AND u.graduationYear IS NOT NULL AND u.graduationYear <> '' " +
            "ORDER BY u.graduationYear DESC")
    List<String> findDistinctAlumniGraduationYears();

    @Query("SELECT DISTINCT u.industry FROM User u " +
            "WHERE u.role = com.example.AlumniManagementSytem.enums.UserRole.ROLE_ALUMNI " +
            "AND u.isActive = true AND u.isDeleted = false AND u.industry IS NOT NULL AND u.industry <> '' " +
            "ORDER BY u.industry ASC")
    List<String> findDistinctAlumniIndustries();

    @Query("SELECT DISTINCT u.degree FROM User u " +
            "WHERE u.role = com.example.AlumniManagementSytem.enums.UserRole.ROLE_ALUMNI " +
            "AND u.isActive = true AND u.isDeleted = false AND u.degree IS NOT NULL AND u.degree <> '' " +
            "ORDER BY u.degree ASC")
    List<String> findDistinctAlumniDegrees();

    @Query("SELECT u FROM User u " +
            "WHERE u.role = com.example.AlumniManagementSytem.enums.UserRole.ROLE_ALUMNI " +
            "AND u.isActive = true AND u.isDeleted = false " +
            "ORDER BY u.profileCompleted DESC, u.createdAt DESC")
    List<User> findFeaturedAlumni(Pageable pageable);
}