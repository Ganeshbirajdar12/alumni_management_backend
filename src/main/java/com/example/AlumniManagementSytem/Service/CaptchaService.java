package com.example.AlumniManagementSytem.Service;

public interface CaptchaService {

    record CaptchaChallenge(String captchaId, String imageDataUrl, int expiresInSeconds) {}

    CaptchaChallenge generateChallenge();

    boolean validateAndConsume(String captchaId, String answer);
}
