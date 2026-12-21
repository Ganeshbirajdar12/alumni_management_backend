package com.example.AlumniManagementSytem.util;

import com.example.AlumniManagementSytem.Exception.BadRequestException;

import java.net.URI;

public final class UrlValidator {

    private UrlValidator() {
    }

    public static void validateHttpUrlOrNull(String url, String fieldName) {
        if (url == null || url.isBlank()) {
            return;
        }
        String trimmed = url.trim();
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                    || uri.getHost() == null || uri.getHost().isBlank()) {
                throw new BadRequestException(fieldName + " must be a valid http or https URL");
            }
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(fieldName + " must be a valid http or https URL");
        }
    }

    public static String normalizeBlankToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }
}
