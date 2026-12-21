package com.example.AlumniManagementSytem.DTOs.request;

import lombok.Data;

@Data
public class DirectorySearchRequest {
    private String searchTerm;
    private String department;
    private String graduationYear;
    private String company;
    private String industry;
    private String location;
    private String degree;
    private String sortBy = "firstName";
    private String sortDirection = "asc";
    private Integer page = 0;
    private Integer size = 9;
}
