package com.codeatlas.service;

import com.codeatlas.entity.OtpPurpose;
import com.codeatlas.exception.CredentialConfigurationException;
import com.codeatlas.exception.ExternalServiceException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GmailSmtpOtpEmailSenderTest {

    @Test
    void sendsBrandedMimeMessageToAnyRecipientFromConfiguredGmailAccount() throws Exception {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        MimeMessage mimeMessage = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        GmailSmtpOtpEmailSender sender = new GmailSmtpOtpEmailSender(
                mailSender,
                "sender.bot@gmail.com",
                "abcd-efgh-ijkl-mnop",
                "CODEATLAS AI",
                true
        );

        sender.validateConfiguration();
        sender.sendOtpEmail("alice@outlook.com", "Alice", "482913", OtpPurpose.REGISTER, 5);

        verify(mailSender).send(mimeMessage);
        assertThat(mimeMessage.getFrom()[0].toString()).contains("sender.bot@gmail.com");
        assertThat(mimeMessage.getFrom()[0].toString()).contains("CODEATLAS AI");
        assertThat(mimeMessage.getAllRecipients()[0].toString()).isEqualTo("alice@outlook.com");
        assertThat(mimeMessage.getSubject()).isEqualTo("Verify your email for CODEATLAS AI");
    }

    @Test
    void rejectsMissingCredentialsBeforePersistingChallenges() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        GmailSmtpOtpEmailSender sender = new GmailSmtpOtpEmailSender(
                mailSender,
                "",
                "",
                "CODEATLAS AI",
                true
        );

        assertThatThrownBy(sender::validateConfiguration)
                .isInstanceOf(CredentialConfigurationException.class)
                .hasMessageContaining("MAIL_USERNAME");

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void convertsAuthenticationAndTransportFailuresIntoBadGatewayWithoutLeakingCredentials() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailAuthenticationException("Invalid password secret-app-pw"))
                .when(mailSender).send(any(MimeMessage.class));

        GmailSmtpOtpEmailSender sender = new GmailSmtpOtpEmailSender(
                mailSender,
                "sender.bot@gmail.com",
                "secret-app-pw",
                "CODEATLAS AI",
                true
        );

        assertThatThrownBy(() -> sender.sendOtpEmail("bob@yahoo.com", "Bob", "123456", OtpPurpose.PASSWORD_RESET, 5))
                .isInstanceOf(ExternalServiceException.class)
                .satisfies(ex -> assertThat(((ExternalServiceException) ex).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY))
                .hasMessage("Unable to deliver verification email right now. Please try again shortly.")
                .hasMessageNotContaining("secret-app-pw")
                .hasMessageNotContaining("123456");

        doThrow(new MailSendException("Connection timed out"))
                .when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> sender.sendOtpEmail("bob@yahoo.com", "Bob", "123456", OtpPurpose.REGISTER, 5))
                .isInstanceOf(ExternalServiceException.class)
                .satisfies(ex -> assertThat(((ExternalServiceException) ex).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }
}
