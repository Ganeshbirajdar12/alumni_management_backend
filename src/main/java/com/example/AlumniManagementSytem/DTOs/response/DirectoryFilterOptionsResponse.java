package com.example.AlumniManagementSytem.DTOs.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DirectoryFilterOptionsResponse {
    private List<String> departments;
    private List<String> graduationYears;
    private List<String> industries;
    private List<String> degrees;
}
