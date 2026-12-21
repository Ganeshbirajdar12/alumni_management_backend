package com.example.AlumniManagementSytem.Service;

import com.example.AlumniManagementSytem.DTOs.request.DirectorySearchRequest;
import com.example.AlumniManagementSytem.DTOs.response.AlumniDirectoryResponse;
import com.example.AlumniManagementSytem.DTOs.response.DirectoryFilterOptionsResponse;
import com.example.AlumniManagementSytem.DTOs.response.PaginatedResponse;

import java.util.List;

public interface DirectoryService {
    PaginatedResponse<AlumniDirectoryResponse> searchAlumni(DirectorySearchRequest request);

    List<AlumniDirectoryResponse> getFeaturedAlumni();

    DirectoryFilterOptionsResponse getFilterOptions();

    AlumniDirectoryResponse getAlumniById(Long id);
}
