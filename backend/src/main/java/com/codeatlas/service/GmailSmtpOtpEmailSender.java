package com.codeatlas.service;

import com.codeatlas.entity.OtpPurpose;
import com.codeatlas.exception.CredentialConfigurationException;
import com.codeatlas.exception.ExternalServiceException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

/**
 * Sends CODEATLAS AI-branded OTP verification emails through Gmail SMTP (STARTTLS).
 * Credentials are supplied exclusively via environment-backed configuration and never logged.
 */
@Service
public class GmailSmtpOtpEmailSender implements OtpEmailSender {

    private static final Logger log = LoggerFactory.getLogger(GmailSmtpOtpEmailSender.class);

    private final JavaMailSender mailSender;
    private final String smtpUsername;
    private final String smtpPassword;
    private final String fromName;
    private final boolean enabled;

    @Autowired
    public GmailSmtpOtpEmailSender(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.username:}") String smtpUsername,
            @Value("${spring.mail.password:}") String smtpPassword,
            @Value("${app.email.smtp.from-name:CODEATLAS AI}") String fromName,
            @Value("${app.email.smtp.enabled:true}") boolean enabled
    ) {
        this(mailSenderProvider.getIfAvailable(), smtpUsername, smtpPassword, fromName, enabled);
    }

    GmailSmtpOtpEmailSender(
            JavaMailSender mailSender,
            String smtpUsername,
            String smtpPassword,
            String fromName,
            boolean enabled
    ) {
        this.mailSender = mailSender;
        this.smtpUsername = smtpUsername == null ? "" : smtpUsername.trim();
        this.smtpPassword = smtpPassword == null ? "" : smtpPassword.trim();
        this.fromName = (fromName == null || fromName.isBlank()) ? "CODEATLAS AI" : fromName.trim();
        this.enabled = enabled;
    }

    @Override
    public void validateConfiguration() {
        if (enabled && (mailSender == null || smtpUsername.isBlank() || smtpPassword.isBlank())) {
            throw new CredentialConfigurationException(
                    "Email verification delivery is not configured (missing MAIL_HOST, MAIL_USERNAME, or MAIL_APP_PASSWORD)."
            );
        }
    }

    @Override
    public void sendOtpEmail(
            String recipientEmail,
            String recipientName,
            String otpCode,
            OtpPurpose purpose,
            long expiryMinutes
    ) {
        if (!enabled) {
            log.debug("SMTP email delivery disabled for environment; skipping outbound send for purpose={}", purpose);
            return;
        }

        validateConfiguration();

        String subject = switch (purpose) {
            case REGISTER -> "Verify your email for CODEATLAS AI";
            case PASSWORD_RESET -> "Reset your CODEATLAS AI password";
        };

        String htmlBody = buildHtmlTemplate(recipientName, otpCode, purpose, expiryMinutes);
        String textBody = buildPlainTextTemplate(recipientName, otpCode, purpose, expiryMinutes);

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
            helper.setFrom(new InternetAddress(smtpUsername, fromName, StandardCharsets.UTF_8.name()));
            helper.setTo(recipientEmail);
            helper.setSubject(subject);
            helper.setText(textBody, htmlBody);

            mailSender.send(mimeMessage);
        } catch (MailAuthenticationException ex) {
            log.warn("Gmail SMTP failure category=authentication purpose={} rootCauseClass={}",
                    purpose, findRootCause(ex).getClass().getSimpleName());
            throw new ExternalServiceException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to deliver verification email right now. Please try again shortly."
            );
        } catch (MailException | MessagingException | UnsupportedEncodingException ex) {
            Throwable rootCause = findRootCause(ex);
            String category = classifyFailure(ex, rootCause);
            log.warn("Gmail SMTP failure category={} purpose={} exceptionClass={} rootCauseClass={}",
                    category, purpose, ex.getClass().getSimpleName(), rootCause.getClass().getSimpleName());
            throw new ExternalServiceException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to deliver verification email right now. Please try again shortly."
            );
        }
    }

    private static Throwable findRootCause(Throwable throwable) {
        Throwable current = throwable;
        for (int depth = 0; depth < 16 && current != null; depth++) {
            Throwable next = (current instanceof MessagingException me && me.getNextException() != null)
                    ? me.getNextException()
                    : current.getCause();
            if (next == null || next == current) {
                break;
            }
            current = next;
        }
        return current != null ? current : throwable;
    }

    private static String classifyFailure(Throwable outer, Throwable rootCause) {
        String outerName = outer.getClass().getSimpleName();
        String rootName = rootCause.getClass().getSimpleName();
        if (outerName.contains("Authentication") || rootName.contains("Authentication")) {
            return "authentication";
        }
        if (rootName.contains("AddressFailed") || rootName.contains("SendFailed")) {
            return "recipient_or_smtp_rejection";
        }
        if (rootName.contains("Connect") || rootName.contains("Socket") || rootName.contains("Timeout")
                || rootName.contains("UnknownHost") || rootName.contains("SSL") || rootName.contains("MailConnect")) {
            return "connection";
        }
        return "delivery_error";
    }

    private static String buildHtmlTemplate(
            String recipientName,
            String otpCode,
            OtpPurpose purpose,
            long expiryMinutes
    ) {
        String safeName = (recipientName == null || recipientName.isBlank())
                ? "Developer"
                : HtmlUtils.htmlEscape(recipientName.trim());

        String heading = switch (purpose) {
            case REGISTER -> "Verify your email address";
            case PASSWORD_RESET -> "Reset your password";
        };
        String intro = switch (purpose) {
            case REGISTER -> "Enter this verification code to activate your CODEATLAS AI account and verify ownership of your email address.";
            case PASSWORD_RESET -> "Enter this verification code to authorize resetting your CODEATLAS AI account password.";
        };

        return """
                <!DOCTYPE html>
                <html lang="en">
                <body style="margin:0;padding:0;background-color:#04070D;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#E2E8F0;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background-color:#04070D;padding:32px 16px;">
                    <tr>
                      <td align="center">
                        <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:520px;background-color:#090E1A;border:1px solid #1E293B;border-radius:16px;overflow:hidden;">
                          <tr>
                            <td style="padding:24px 28px;border-bottom:1px solid #1E293B;background:linear-gradient(135deg,#0B1325,#111A33);">
                              <div style="font-size:12px;letter-spacing:0.16em;text-transform:uppercase;color:#22D3EE;font-weight:700;">CODEATLAS AI</div>
                              <div style="margin-top:4px;font-size:12px;color:#94A3B8;">Navigate the Code. Understand the System.</div>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:28px;">
                              <h1 style="margin:0 0 12px;font-size:20px;line-height:1.3;color:#F8FAFC;">%s</h1>
                              <p style="margin:0 0 12px;font-size:14px;line-height:1.6;color:#CBD5E1;">Hi %s,</p>
                              <p style="margin:0 0 24px;font-size:14px;line-height:1.6;color:#94A3B8;">%s</p>
                              <div style="margin:0 0 24px;padding:18px 20px;background-color:#04070D;border:1px solid #334155;border-radius:12px;text-align:center;">
                                <div style="font-size:11px;text-transform:uppercase;letter-spacing:0.14em;color:#94A3B8;margin-bottom:8px;">One-Time Verification Code</div>
                                <div style="font-family:'JetBrains Mono',ui-monospace,SFMono-Regular,Menlo,monospace;font-size:32px;font-weight:700;letter-spacing:0.28em;color:#22D3EE;">%s</div>
                              </div>
                              <p style="margin:0 0 10px;font-size:13px;line-height:1.6;color:#94A3B8;">
                                This code expires in <strong style="color:#F8FAFC;">%d minutes</strong> and can only be used once.
                              </p>
                              <p style="margin:0;font-size:12px;line-height:1.6;color:#64748B;">
                                If you did not request this verification code, you can safely ignore this email. Never share this code with anyone.
                              </p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(heading, safeName, intro, HtmlUtils.htmlEscape(otpCode), expiryMinutes);
    }

    private static String buildPlainTextTemplate(
            String recipientName,
            String otpCode,
            OtpPurpose purpose,
            long expiryMinutes
    ) {
        String greetingName = (recipientName == null || recipientName.isBlank())
                ? "Developer"
                : recipientName.trim();
        String action = switch (purpose) {
            case REGISTER -> "complete your CODEATLAS AI account registration";
            case PASSWORD_RESET -> "reset your CODEATLAS AI password";
        };

        return """
                CODEATLAS AI — Email Verification

                Hi %s,

                Use this one-time 6-digit verification code to %s:

                %s

                This code expires in %d minutes and can only be used once.
                If you did not initiate this request, you can ignore this message.
                """.formatted(greetingName, action, otpCode, expiryMinutes);
    }
}
