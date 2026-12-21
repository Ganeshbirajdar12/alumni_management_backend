package com.example.AlumniManagementSytem.Controller;

import com.example.AlumniManagementSytem.DTOs.request.DirectorySearchRequest;
import com.example.AlumniManagementSytem.DTOs.response.AlumniDirectoryResponse;
import com.example.AlumniManagementSytem.DTOs.response.DirectoryFilterOptionsResponse;
import com.example.AlumniManagementSytem.DTOs.response.PaginatedResponse;
import com.example.AlumniManagementSytem.Service.DirectoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/directory")
@RequiredArgsConstructor
@Tag(name = "Alumni Directory", description = "Search and browse alumni profiles")
public class DirectoryController {

    private final DirectoryService directoryService;

    @PostMapping("/search")
    @Operation(summary = "Search and filter alumni directory")
    public ResponseEntity<PaginatedResponse<AlumniDirectoryResponse>> searchAlumni(
            @RequestBody(required = false) DirectorySearchRequest request) {
        return ResponseEntity.ok(directoryService.searchAlumni(
                request != null ? request : new DirectorySearchRequest()
        ));
    }

    @GetMapping("/featured")
    @Operation(summary = "Get featured alumni")
    public ResponseEntity<List<AlumniDirectoryResponse>> getFeaturedAlumni() {
        return ResponseEntity.ok(directoryService.getFeaturedAlumni());
    }

    @GetMapping("/filters")
    @Operation(summary = "Get distinct filter options for alumni directory")
    public ResponseEntity<DirectoryFilterOptionsResponse> getFilterOptions() {
        return ResponseEntity.ok(directoryService.getFilterOptions());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get public alumni directory profile by ID")
    public ResponseEntity<AlumniDirectoryResponse> getAlumniById(@PathVariable Long id) {
        return ResponseEntity.ok(directoryService.getAlumniById(id));
    }
}
