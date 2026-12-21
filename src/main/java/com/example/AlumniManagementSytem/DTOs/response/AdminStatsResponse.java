package com.example.AlumniManagementSytem.DTOs.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminStatsResponse {
    private long totalUsers;
    private long totalStudents;
    private long totalAlumni;
    private long totalAdmins;
    private long totalEvents;
    private long pendingPromotions;
}
