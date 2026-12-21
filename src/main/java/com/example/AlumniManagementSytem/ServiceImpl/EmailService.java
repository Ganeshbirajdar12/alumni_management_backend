package com.example.AlumniManagementSytem.ServiceImpl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.from:noreply@alumnihub.com}")
    private String fromAddress;

    @Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    private SimpleMailMessage createMessage(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        return message;
    }

    // ==================== OTP EMAIL ====================
    public void sendPromotionOtp(String toEmail, String studentName, String otp) {
        try {
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "Verify Your Alumni Promotion - AlumniHub",
                    "Hello " + studentName + ",\n\n" +
                            "You requested to be promoted to Alumni status.\n\n" +
                            "Your OTP is: " + otp + "\n\n" +
                            "This OTP is valid for 10 minutes.\n\n" +
                            "If you did not request this, please ignore this email.\n\n" +
                            "Best regards,\n" +
                            "AlumniHub Team"
            );

            mailSender.send(message);
            log.info("OTP email sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send OTP email to {}: {}", toEmail, e.getMessage());
            throw new RuntimeException("Failed to send OTP email: " + e.getMessage());
        }
    }

    // ==================== PENDING APPROVAL EMAIL ====================
    public void sendPendingApprovalEmail(String toEmail, String studentName) {
        try {
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "Verification Complete - Awaiting Approval",
                    "Hi " + studentName + ",\n\n" +
                            "Your email is verified! ✅\n\n" +
                            "Your promotion request is now with our admin team.\n" +
                            "You'll receive an email once it's approved (usually within 24 hours).\n\n" +
                            "Best regards,\n" +
                            "AlumniHub Team"
            );

            mailSender.send(message);
            log.info("Pending approval email sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send pending approval email: {}", e.getMessage());
        }
    }

    // ==================== APPROVED EMAIL ====================
    public void sendApprovalEmail(String toEmail, String studentName) {
        try {
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "🎉 Welcome to AlumniHub Alumni Community!",
                    "Congratulations " + studentName + "!\n\n" +
                            "You are now an official ALUMNUS of AlumniHub.\n\n" +
                            "You can now:\n" +
                            "✓ Update work information\n" +
                            "✓ Post events\n" +
                            "✓ Connect in the alumni directory\n\n" +
                            "Login to explore your new features!\n\n" +
                            "Best regards,\n" +
                            "AlumniHub Team"
            );

            mailSender.send(message);
            log.info("Approval email sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send approval email: {}", e.getMessage());
        }
    }

    // ==================== REJECTED EMAIL ====================
    public void sendRejectionEmail(String toEmail, String studentName, String reason) {
        try {
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "Promotion Request Update - AlumniHub",
                    "Hi " + studentName + ",\n\n" +
                            "Unfortunately, your promotion request was not approved.\n\n" +
                            "Reason: " + (reason != null ? reason : "Not specified") + "\n\n" +
                            "You can request again after 24 hours.\n\n" +
                            "Best regards,\n" +
                            "AlumniHub Team"
            );

            mailSender.send(message);
            log.info("Rejection email sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send rejection email: {}", e.getMessage());
        }
    }

    // ==================== WELCOME EMAIL ====================
    public void sendAdminWelcomeEmail(String toEmail, String adminName, String tempPassword) {
        try {
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "Welcome to AlumniHub Admin Team",
                    "Hi " + adminName + ",\n\n" +
                            "You've been added as an ADMIN to AlumniHub.\n\n" +
                            "Your login credentials:\n" +
                            "    Email:    " + toEmail + "\n" +
                            "    Password: " + tempPassword + "\n\n" +
                            "⚠️  Please change your password after first login.\n\n" +
                            "You can now:\n" +
                            "✓ Approve alumni promotions\n" +
                            "✓ Manage users\n" +
                            "✓ Manage events\n\n" +
                            "Login at: " + frontendUrl + "/login\n\n" +
                            "Best regards,\n" +
                            "AlumniHub Team"
            );

            mailSender.send(message);
            log.info("Admin welcome email sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send admin welcome email to {}: {}", toEmail, e.getMessage());
            throw new RuntimeException("Failed to send email");
        }
    }

    // ==================== ADMIN PASSWORD RESET ====================
    public void sendAdminPasswordResetEmail(String toEmail, String adminName, String tempPassword) {
        try {
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "Your Admin Password Was Reset - AlumniHub",
                    "Hi " + adminName + ",\n\n" +
                            "A Super Admin has reset your AlumniHub admin password.\n\n" +
                            "Temporary password: " + tempPassword + "\n\n" +
                            "Please log in at " + frontendUrl + "/login and change your password immediately.\n\n" +
                            "Best regards,\n" +
                            "AlumniHub Team"
            );
            mailSender.send(message);
            log.info("Admin password reset email sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send admin password reset email to {}: {}", toEmail, e.getMessage());
        }
    }

    // ==================== PASSWORD RESET ====================
    public void sendPasswordResetEmail(String toEmail, String userName, String resetToken) {
        try {
            String link = frontendUrl + "/reset-password?token=" + resetToken;
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "Reset Your Password - AlumniHub",
                    "Hi " + userName + ",\n\n" +
                            "We received a request to reset your AlumniHub password.\n\n" +
                            "Click the link below to set a new password (valid for 1 hour):\n" +
                            link + "\n\n" +
                            "If you did not request this, you can safely ignore this email.\n\n" +
                            "Best regards,\n" +
                            "AlumniHub Team"
            );
            mailSender.send(message);
            log.info("Password reset email sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send password reset email to {}: {}", toEmail, e.getMessage());
        }
    }

    // ==================== EMAIL VERIFICATION ====================
    public void sendEmailVerification(String toEmail, String userName, String verifyToken) {
        try {
            String link = frontendUrl + "/verify-email?token=" + verifyToken;
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "Verify Your Email - AlumniHub",
                    "Hi " + userName + ",\n\n" +
                            "Welcome to AlumniHub! Please verify your email address using the link below (valid for 24 hours):\n" +
                            link + "\n\n" +
                            "Best regards,\n" +
                            "AlumniHub Team"
            );
            mailSender.send(message);
            log.info("Verification email sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send verification email to {}: {}", toEmail, e.getMessage());
        }
    }

    // ==================== EVENT: RSVP CONFIRMATION ====================
    public void sendRsvpConfirmation(String toEmail, String userName,
                                     com.example.AlumniManagementSytem.Model.Event event) {
        try {
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "✅ You're registered for: " + event.getTitle(),
                    "Hi " + userName + ",\n\n" +
                            "You're all set! Your RSVP has been confirmed.\n\n" +
                            "📅 Event: " + event.getTitle() + "\n" +
                            "🕐 Date: " + event.getEventDate() + "\n" +
                            (Boolean.TRUE.equals(event.getIsOnline())
                                    ? "🌐 Online Event\n"
                                    : "📍 Location: " + event.getLocation() + "\n") +
                            "\n" +
                            "We'll send you a reminder before the event.\n\n" +
                            "See you there!\n\n" +
                            "— AlumniHub Team"
            );

            mailSender.send(message);
            log.info("RSVP confirmation sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send RSVP confirmation: {}", e.getMessage());
        }
    }

    // ==================== EVENT: REMINDER ====================
    public boolean sendEventReminder(String toEmail, String userName,
                                     com.example.AlumniManagementSytem.Model.Event event,
                                     String timeLeft) {
        try {
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "⏰ Reminder: " + event.getTitle() + " starts in " + timeLeft,
                    "Hi " + userName + ",\n\n" +
                            "Just a friendly reminder that " + event.getTitle() + " starts in " + timeLeft + ".\n\n" +
                            "📅 Event: " + event.getTitle() + "\n" +
                            "🕐 Date: " + event.getEventDate() + "\n" +
                            (Boolean.TRUE.equals(event.getIsOnline())
                                    ? "🌐 Meeting Link: " + event.getMeetingLink() + "\n"
                                    : "📍 Location: " + event.getLocation() + "\n") +
                            "\n" +
                            "Don't miss it!\n\n" +
                            "— AlumniHub Team"
            );

            mailSender.send(message);
            log.info("Event reminder sent to: {}", toEmail);
            return true;
        } catch (Exception e) {
            log.error("Failed to send event reminder: {}", e.getMessage());
            return false;
        }
    }

    // ==================== EVENT: CANCELLED BY ORGANIZER ====================
    public void sendEventCancelled(String toEmail, String userName,
                                   com.example.AlumniManagementSytem.Model.Event event) {
        try {
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "❌ Event Cancelled: " + event.getTitle(),
                    "Hi " + userName + ",\n\n" +
                            "We're sorry to inform you that the following event has been cancelled:\n\n" +
                            "📅 Event: " + event.getTitle() + "\n" +
                            "🕐 Date: " + event.getEventDate() + "\n" +
                            "\n" +
                            "We apologize for the inconvenience.\n\n" +
                            "— AlumniHub Team"
            );

            mailSender.send(message);
            log.info("Event cancelled email sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send event cancelled email: {}", e.getMessage());
        }
    }

    // ==================== EVENT: UPDATED ====================
    public void sendEventUpdated(String toEmail, String userName,
                                 com.example.AlumniManagementSytem.Model.Event event) {
        try {
            SimpleMailMessage message = createMessage(
                    toEmail,
                    "📝 Event Updated: " + event.getTitle(),
                    "Hi " + userName + ",\n\n" +
                            "The organizer has made changes to an event you're attending:\n\n" +
                            "📅 Event: " + event.getTitle() + "\n" +
                            "🕐 New Date: " + event.getEventDate() + "\n" +
                            (Boolean.TRUE.equals(event.getIsOnline())
                                    ? "🌐 Online Event\n"
                                    : "📍 Location: " + event.getLocation() + "\n") +
                            "\n" +
                            "Please check the event page for the latest details.\n\n" +
                            "— AlumniHub Team"
            );

            mailSender.send(message);
            log.info("Event updated email sent to: {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to send event updated email: {}", e.getMessage());
        }
    }

    // ==================== SUPPORT: CHATBOT ESCALATION TO ADMIN ====================
    public boolean sendSupportEscalationEmail(
            String toAdminEmail,
            String ticketId,
            String category,
            String reporterName,
            String reporterEmail,
            String reporterRole,
            Long reporterId,
            String issueSummary,
            String userMessage,
            String conversationContext
    ) {
        try {
            String safeSummary = (issueSummary == null || issueSummary.isBlank()
                    ? "Unresolved user query"
                    : issueSummary)
                    .replaceAll("[\\r\\n]+", " ")
                    .trim();
            if (safeSummary.length() > 100) {
                safeSummary = safeSummary.substring(0, 100) + "...";
            }

            StringBuilder body = new StringBuilder();
            body.append("Hello Admin,\n\n");
            body.append("The AlumniHub Support Chatbot could not resolve a user's query and has escalated it for your review.\n\n");
            body.append("Ticket ID: ").append(ticketId).append("\n");
            body.append("Category: ").append(category != null ? category : "OTHER").append("\n");
            body.append("Status: UNRESOLVED / ESCALATED\n\n");
            body.append("Reporter Details:\n");
            body.append("  Name:  ").append(reporterName).append("\n");
            body.append("  Email: ").append(reporterEmail).append("\n");
            body.append("  Role:  ").append(reporterRole).append("\n");
            body.append("  ID:    ").append(reporterId).append("\n\n");
            body.append("Summary:\n").append(safeSummary).append("\n\n");
            body.append("User Message:\n").append(userMessage).append("\n");
            if (conversationContext != null && !conversationContext.isBlank()) {
                body.append("\nRecent Conversation:\n").append(conversationContext).append("\n");
            }
            body.append("\nManage users at: ").append(frontendUrl).append("/admin/users\n");
            body.append("\n— AlumniHub Support Assistant");

            SimpleMailMessage message = createMessage(
                    toAdminEmail,
                    "[Support " + ticketId + "] " + safeSummary,
                    body.toString()
            );
            mailSender.send(message);
            log.info("Support escalation email {} sent to admin: {}", ticketId, toAdminEmail);
            return true;
        } catch (Exception e) {
            log.error("Failed to send support escalation email {} to {}: {}", ticketId, toAdminEmail, e.getMessage());
            return false;
        }
    }
}