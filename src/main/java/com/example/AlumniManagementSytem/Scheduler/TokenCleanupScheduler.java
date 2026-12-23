package com.example.AlumniManagementSytem.Scheduler;

import com.example.AlumniManagementSytem.Repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
@Lazy(false)
@RequiredArgsConstructor
@Slf4j
public class TokenCleanupScheduler {

    private final RefreshTokenRepository refreshTokenRepository;

    /**
     * Purges expired refresh tokens daily at 03:30 UTC to keep the database clean.
     */
    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void cleanupExpiredTokens() {
        try {
            refreshTokenRepository.deleteExpiredTokens(Instant.now());
            log.info("Expired refresh tokens cleanup completed");
        } catch (Exception e) {
            log.warn("Failed to clean up expired refresh tokens: {}", e.getMessage());
        }
    }
}
