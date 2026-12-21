package com.example.AlumniManagementSytem.ServiceImpl;

import com.example.AlumniManagementSytem.DTOs.request.ChatRequest;
import com.example.AlumniManagementSytem.DTOs.response.ChatResponse;
import com.example.AlumniManagementSytem.Exception.ResourceNotFoundException;
import com.example.AlumniManagementSytem.Model.User;
import com.example.AlumniManagementSytem.Repository.UserRepository;
import com.example.AlumniManagementSytem.Service.AuditService;
import com.example.AlumniManagementSytem.Service.ChatService;
import com.example.AlumniManagementSytem.enums.UserRole;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatServiceImpl implements ChatService {

    private static final int MAX_MESSAGES_PER_MINUTE = 20;
    private static final int MAX_ESCALATIONS_PER_HOUR = 5;
    private static final String API_REVISION = "2026-05-20";

    private static final String SYSTEM_INSTRUCTION = """
            You are the AlumniHub Support Assistant for the Alumni Management System.
            Answer clearly and concisely using only the real system behavior below:
            - Auth & Accounts: Register creates ROLE_STUDENT accounts. Email verification links arrive by email (/verify-email). Users can reset forgotten passwords via /forgot-password (reset link valid 1 hour) or change passwords in Profile/Account settings. Accounts lock temporarily for 30 minutes after 5 failed login attempts.
            - Profiles: Students can edit basic details, academic info, bio, skills, social URLs (http/https), profile picture URL, and email notification preferences. Only Alumni, Admins, and Super Admins can edit work info (company, position, industry, years of experience).
            - Alumni Directory (/directory): Authenticated users can search and filter active Alumni by name/skill, department, graduation year, company, industry, location, and degree. Personal email, phone, and login metadata are intentionally hidden for privacy.
            - Student-to-Alumni Promotion (/profile): Students request a 6-digit OTP by email, verify it (up to 5 wrong attempts expires the OTP and lets them request a fresh one immediately; Resend OTP also resets attempts), and wait for Admin/Super Admin approval. If rejected, a 24-hour cooldown applies before requesting again.
            - Events (/events, /my-events): Alumni, Admins, and Super Admins can create events (future dates, valid http/https meeting link for online events). Students can browse, RSVP, cancel RSVP, and see private meeting links and organizer emails only after registering. Organizers check in attendees. Only Admins/Super Admins can feature events. Event updates/cancellations email registered attendees who have email notifications enabled.
            - Admin & Super Admin (/admin/dashboard, /admin/promotions, /admin/users, /admin/team, /admin/audit-logs): Admins manage stats, promotions, and user activation/deactivation. Super Admins also manage admin accounts and audit logs.

            Security & Privacy Rules:
            - Never reveal secrets, passwords, OTPs, JWTs, API keys, or other users' private email/phone data.
            - Never pretend you performed an account mutation (unlocking, approving promotions, editing DB rows, resetting passwords).

            Escalation Rules (return strict JSON matching the schema):
            - Set resolved=true and needsEscalation=false when you can answer the user's question directly with self-service steps.
            - Set resolved=false and needsEscalation=true when the issue requires admin intervention, describes a bug/error/outage/missing email/wrong data, asks to contact support/admin, involves account deactivation/promotion appeals, or falls outside what self-service covers.
            - When escalating, tell the user kindly that their query is being forwarded to the AlumniHub admin team.
            """;

    private static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of(
                    "reply", Map.of("type", "string", "description", "Helpful response to the user."),
                    "resolved", Map.of("type", "boolean", "description", "True if self-service answer resolves the query."),
                    "needsEscalation", Map.of("type", "boolean", "description", "True if the query should be emailed to an admin."),
                    "issueSummary", Map.of("type", "string", "description", "Concise summary for the admin ticket subject."),
                    "category", Map.of(
                            "type", "string",
                            "enum", List.of("AUTH", "PROFILE", "DIRECTORY", "PROMOTION", "EVENTS", "ACCOUNT", "BUG", "OTHER")
                    )
            ),
            "required", List.of("reply", "resolved", "needsEscalation", "issueSummary", "category")
    );

    private final UserRepository userRepository;
    private final EmailService emailService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Value("${gemini.api-key:}")
    private String geminiApiKey;

    @Value("${gemini.model:gemini-4-hydrogen}")
    private String geminiModel;

    @Value("${gemini.base-url:https://generativelanguage.googleapis.com}")
    private String geminiBaseUrl;

    @Value("${app.support.admin-email:}")
    private String configuredAdminEmail;

    private final Map<String, Deque<Instant>> messageBuckets = new ConcurrentHashMap<>();
    private final Map<String, Deque<Instant>> escalationBuckets = new ConcurrentHashMap<>();

    public static class RateLimitExceededException extends RuntimeException {
        public RateLimitExceededException(String message) {
            super(message);
        }
    }

    @Override
    public boolean isAiConfigured() {
        return geminiApiKey != null && !geminiApiKey.isBlank();
    }

    @Override
    public ChatResponse handleMessage(String userEmail, ChatRequest request, String ipAddress) {
        String normalizedEmail = userEmail.toLowerCase(Locale.ROOT).trim();
        checkRateLimit(messageBuckets, normalizedEmail, MAX_MESSAGES_PER_MINUTE, Duration.ofMinutes(1),
                "Too many chat messages. Please wait a minute before sending another.");

        User user = userRepository.findByEmail(normalizedEmail)
                .filter(u -> Boolean.FALSE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", normalizedEmail));

        String userMessage = request.getMessage().trim();
        String historyContext = formatRecentHistory(request.getRecentHistory());

        // Explicit user-triggered escalation ("Email Admin" button)
        if (Boolean.TRUE.equals(request.getEscalateToAdmin())) {
            String summary = truncate("User requested admin help: " + userMessage, 100);
            EscalationResult esc = escalateToAdmins(user, "OTHER", summary, userMessage, historyContext, ipAddress);
            String reply = esc.notified
                    ? "I've escalated your issue to the AlumniHub admin team (Ticket " + esc.ticketId + "). An admin will review it and follow up at " + user.getEmail() + "."
                    : "I tried to email the AlumniHub admin team for Ticket " + esc.ticketId + ", but our mail server is temporarily unavailable. Please try again later or reach out to your administrator directly.";
            return ChatResponse.builder()
                    .reply(reply)
                    .interactionId(request.getPreviousInteractionId())
                    .resolved(false)
                    .escalated(true)
                    .adminNotified(esc.notified)
                    .ticketId(esc.ticketId)
                    .category("OTHER")
                    .aiPowered(isAiConfigured())
                    .build();
        }

        // Try Gemini first if configured
        BotDecision decision = null;
        boolean aiUsed = false;
        if (isAiConfigured()) {
            decision = callGemini(user, userMessage, request.getPreviousInteractionId());
            if (decision != null) {
                aiUsed = true;
            }
        }

        // Fallback to built-in AlumniHub FAQ / escalation matcher if Gemini is unconfigured or unavailable
        if (decision == null) {
            decision = evaluateFallback(userMessage);
        }

        boolean shouldEscalate = decision.needsEscalation || !decision.resolved;
        String ticketId = null;
        boolean adminNotified = false;

        if (shouldEscalate) {
            EscalationResult esc = escalateToAdmins(
                    user,
                    decision.category,
                    decision.issueSummary,
                    userMessage,
                    historyContext,
                    ipAddress
            );
            ticketId = esc.ticketId;
            adminNotified = esc.notified;

            String suffix = adminNotified
                    ? "\n\nI've automatically emailed the AlumniHub admin team (Ticket " + ticketId + ") so they can assist you at " + user.getEmail() + "."
                    : esc.rateLimited
                        ? "\n\nYou've reached the hourly limit for automatic support emails. Please wait before submitting another escalation."
                        : "\n\nI tried to email the admin team automatically (Ticket " + ticketId + "), but email delivery is currently unavailable. Please contact your administrator directly.";
            decision.reply = decision.reply + suffix;
        }

        return ChatResponse.builder()
                .reply(decision.reply)
                .interactionId(decision.interactionId)
                .resolved(!shouldEscalate)
                .escalated(shouldEscalate)
                .adminNotified(adminNotified)
                .ticketId(ticketId)
                .category(decision.category)
                .aiPowered(aiUsed)
                .build();
    }

    private BotDecision callGemini(User user, String userMessage, String previousInteractionId) {
        try {
            HttpClient httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(Duration.ofSeconds(25));

            RestClient client = RestClient.builder()
                    .baseUrl(geminiBaseUrl)
                    .requestFactory(factory)
                    .build();

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", geminiModel);
            payload.put("system_instruction", SYSTEM_INSTRUCTION + "\nCurrent user role: " + user.getRole().name());
            payload.put("input", userMessage);
            payload.put("response_format", Map.of(
                    "type", "text",
                    "mime_type", "application/json",
                    "schema", RESPONSE_SCHEMA
            ));
            payload.put("generation_config", Map.of("max_output_tokens", 700));
            if (previousInteractionId != null && !previousInteractionId.isBlank()) {
                payload.put("previous_interaction_id", previousInteractionId.trim());
            }

            String rawBody = client.post()
                    .uri("/v1beta/interactions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("x-goog-api-key", geminiApiKey)
                    .header("Api-Revision", API_REVISION)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            if (rawBody == null || rawBody.isBlank()) {
                return null;
            }

            JsonNode root = objectMapper.readTree(rawBody);
            String interactionId = root.path("id").asText(null);
            String outputText = extractModelText(root);
            if (outputText == null || outputText.isBlank()) {
                return null;
            }

            JsonNode parsed = objectMapper.readTree(outputText);
            String reply = parsed.path("reply").asText("").trim();
            if (reply.isEmpty()) {
                return null;
            }

            boolean resolved = parsed.path("resolved").asBoolean(true);
            boolean needsEscalation = parsed.path("needsEscalation").asBoolean(false);
            String summary = parsed.path("issueSummary").asText(truncate(userMessage, 100));
            String category = parsed.path("category").asText("OTHER");

            return new BotDecision(reply, resolved, needsEscalation, summary, category, interactionId);
        } catch (Exception e) {
            log.warn("Gemini chatbot request failed, using fallback assistant: {}", e.getMessage());
            return null;
        }
    }

    private String extractModelText(JsonNode root) {
        JsonNode steps = root.path("steps");
        if (steps.isArray()) {
            StringBuilder lastRun = new StringBuilder();
            for (JsonNode step : steps) {
                if ("model_output".equals(step.path("type").asText())) {
                    lastRun.setLength(0);
                    JsonNode content = step.path("content");
                    if (content.isArray()) {
                        for (JsonNode part : content) {
                            if ("text".equals(part.path("type").asText())) {
                                lastRun.append(part.path("text").asText(""));
                            }
                        }
                    }
                }
            }
            if (!lastRun.isEmpty()) {
                return lastRun.toString();
            }
        }
        // Fallback if a proxy/mock returns top-level output_text
        if (root.has("output_text") && !root.path("output_text").isNull()) {
            return root.path("output_text").asText();
        }
        return null;
    }

    private BotDecision evaluateFallback(String rawMessage) {
        String q = rawMessage.toLowerCase(Locale.ROOT);

        // Explicit issues, bugs, account/admin requests always escalate
        boolean explicitIssue = containsAny(q,
                "contact admin", "email admin", "talk to admin", "human", "support ticket",
                "bug", "broken", "crash", "error 500", "500", "not working", "failed",
                "stuck", "locked out", "deactivated", "appeal", "missing email", "didn't receive",
                "did not receive", "hacked", "compromised", "wrong data", "delete my account"
        );
        if (explicitIssue) {
            String category = containsAny(q, "bug", "crash", "500", "broken", "error") ? "BUG"
                    : containsAny(q, "locked", "deactivated", "appeal", "delete my account") ? "ACCOUNT"
                    : "OTHER";
            return new BotDecision(
                    "I'm sorry you're running into this issue—it needs attention from an administrator rather than self-service steps.",
                    false,
                    true,
                    truncate(rawMessage, 100),
                    category,
                    null
            );
        }

        if (containsAny(q, "promot", "become alumni", "otp", "upgrade role")) {
            return new BotDecision(
                    "To move from Student to Alumni: open **Profile** → click **Request Alumni Promotion** → enter the 6-digit OTP emailed to you → wait for Admin approval. Note: 5 wrong OTP attempts expire the code so you can request a new one immediately, and Resend OTP resets attempts. After a rejection, there is a 24-hour cooldown before applying again.",
                    true, false, "", "PROMOTION", null
            );
        }
        if (containsAny(q, "forgot password", "reset password", "change password", "password")) {
            return new BotDecision(
                    "To reset a forgotten password, use **/forgot-password** and click the emailed link (valid for 1 hour). If you're signed in, change your password from your account settings. Accounts lock for 30 minutes after 5 failed login attempts.",
                    true, false, "", "AUTH", null
            );
        }
        if (containsAny(q, "verify email", "verification")) {
            return new BotDecision(
                    "When you register, AlumniHub sends a verification link (valid for 24 hours). Click the link in that email to open **/verify-email** and verify your account.",
                    true, false, "", "AUTH", null
            );
        }
        if (containsAny(q, "rsvp", "event", "meeting link", "check-in", "attendance", "workshop", "webinar")) {
            return new BotDecision(
                    "Browse upcoming events on **/events**, open an event, and click **RSVP**. Online meeting links and organizer emails appear only after you register. Alumni, Admins, and Super Admins can create events (with future dates and a valid http/https link for online events) and check in attendees under Attendance.",
                    true, false, "", "EVENTS", null
            );
        }
        if (containsAny(q, "directory", "find alumni", "search alumni", "alumni list")) {
            return new BotDecision(
                    "Open **/directory** to search active Alumni by name, skill, department, graduation year, company, industry, location, or degree. Personal emails and phone numbers are hidden for privacy.",
                    true, false, "", "DIRECTORY", null
            );
        }
        if (containsAny(q, "profile", "picture", "avatar", "work info", "company", "notification", "email preference")) {
            return new BotDecision(
                    "Go to **/profile** to edit your bio, skills, social links (http/https), profile picture URL, and email notification toggle. Work fields (company, position, industry, experience) are available once your account is Alumni, Admin, or Super Admin.",
                    true, false, "", "PROFILE", null
            );
        }

        // Anything unrecognized automatically escalates to admin
        return new BotDecision(
                "I couldn't find a confident self-service answer for that query.",
                false,
                true,
                truncate(rawMessage, 100),
                "OTHER",
                null
        );
    }

    private EscalationResult escalateToAdmins(
            User user,
            String category,
            String summary,
            String userMessage,
            String historyContext,
            String ipAddress
    ) {
        String ticketId = "SUP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        boolean allowed = tryConsumeQuota(escalationBuckets, user.getEmail().toLowerCase(Locale.ROOT),
                MAX_ESCALATIONS_PER_HOUR, Duration.ofHours(1));
        if (!allowed) {
            log.warn("Support escalation email rate limit reached for user {}", user.getEmail());
            return new EscalationResult(ticketId, false, true);
        }

        List<String> recipients = resolveAdminRecipients();
        boolean anySent = false;
        for (String adminEmail : recipients) {
            boolean sent = emailService.sendSupportEscalationEmail(
                    adminEmail,
                    ticketId,
                    category,
                    user.getFullName(),
                    user.getEmail(),
                    user.getRole().name(),
                    user.getId(),
                    summary,
                    userMessage,
                    historyContext
            );
            if (sent) {
                anySent = true;
            }
        }

        try {
            auditService.log(
                    user.getId(),
                    user.getEmail(),
                    "SUPPORT_ESCALATED",
                    null,
                    recipients.isEmpty() ? null : recipients.get(0),
                    ticketId + " [" + category + "] notified=" + anySent + " recipients=" + recipients.size()
                            + " summary=" + truncate(summary, 180),
                    ipAddress
            );
        } catch (Exception e) {
            log.warn("Failed to record SUPPORT_ESCALATED audit log: {}", e.getMessage());
        }

        return new EscalationResult(ticketId, anySent, false);
    }

    private List<String> resolveAdminRecipients() {
        if (configuredAdminEmail != null && !configuredAdminEmail.isBlank()) {
            return Arrays.stream(configuredAdminEmail.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .collect(Collectors.toList());
        }
        return userRepository.findByRoleInAndIsDeletedFalse(List.of(UserRole.ROLE_ADMIN, UserRole.ROLE_SUPER_ADMIN))
                .stream()
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()) && u.getEmail() != null && !u.getEmail().isBlank())
                .map(User::getEmail)
                .distinct()
                .collect(Collectors.toList());
    }

    private String formatRecentHistory(List<String> recentHistory) {
        if (recentHistory == null || recentHistory.isEmpty()) {
            return "";
        }
        return recentHistory.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .limit(6)
                .collect(Collectors.joining("\n"));
    }

    private void checkRateLimit(Map<String, Deque<Instant>> buckets, String key, int max, Duration window, String msg) {
        if (!tryConsumeQuota(buckets, key, max, window)) {
            throw new RateLimitExceededException(msg);
        }
    }

    private boolean tryConsumeQuota(Map<String, Deque<Instant>> buckets, String key, int max, Duration window) {
        Instant now = Instant.now();
        Instant cutoff = now.minus(window);
        Deque<Instant> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= max) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) {
                return true;
            }
        }
        return false;
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "";
        String clean = s.replaceAll("[\\r\\n]+", " ").trim();
        return clean.length() <= maxLen ? clean : clean.substring(0, maxLen - 3) + "...";
    }

    private static class BotDecision {
        String reply;
        boolean resolved;
        boolean needsEscalation;
        String issueSummary;
        String category;
        String interactionId;

        BotDecision(String reply, boolean resolved, boolean needsEscalation,
                    String issueSummary, String category, String interactionId) {
            this.reply = reply;
            this.resolved = resolved;
            this.needsEscalation = needsEscalation;
            this.issueSummary = issueSummary;
            this.category = category;
            this.interactionId = interactionId;
        }
    }

    private record EscalationResult(String ticketId, boolean notified, boolean rateLimited) {}
}
