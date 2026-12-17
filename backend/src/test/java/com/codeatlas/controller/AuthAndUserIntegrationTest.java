package com.codeatlas.controller;

import com.codeatlas.entity.EmailOtpChallenge;
import com.codeatlas.entity.EmailOtpDailyQuota;
import com.codeatlas.entity.OtpPurpose;
import com.codeatlas.entity.PasswordResetToken;
import com.codeatlas.entity.User;
import com.codeatlas.exception.ExternalServiceException;
import com.codeatlas.repository.EmailOtpChallengeRepository;
import com.codeatlas.repository.EmailOtpDailyQuotaRepository;
import com.codeatlas.repository.PasswordResetTokenRepository;
import com.codeatlas.repository.RefreshTokenRepository;
import com.codeatlas.repository.UserRepository;
import com.codeatlas.service.OtpEmailSender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class AuthAndUserIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private EmailOtpChallengeRepository otpChallengeRepository;

    @Autowired
    private EmailOtpDailyQuotaRepository otpDailyQuotaRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private OtpEmailSender otpEmailSender;

    @BeforeEach
    void cleanDatabase() {
        reset(otpEmailSender);
        passwordResetTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        otpChallengeRepository.deleteAll();
        otpDailyQuotaRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void registrationRejectsDisposableEmailsBeforeSendingOtpOrCreatingAccount() throws Exception {
        String payload = """
                {
                  "name": "Temp User",
                  "email": "attacker@mailinator.com",
                  "password": "StrongPassword123"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Disposable or temporary")));

        verify(otpEmailSender, never()).sendOtpEmail(anyString(), anyString(), anyString(), org.mockito.ArgumentMatchers.any(), anyLong());
        assertThat(userRepository.count()).isZero();
        assertThat(otpDailyQuotaRepository.count()).isZero();
    }

    @Test
    void registrationCreatesUserOnlyAfterOtpVerificationAndHashesPasswordAndOtp() throws Exception {
        String payload = """
                {
                  "name": "Ada Lovelace",
                  "email": "  ADA@Gmail.com ",
                  "password": "StrongPassword123"
                }
                """;

        MvcResult step1Result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.email").value("ada@gmail.com"))
                .andExpect(jsonPath("$.purpose").value("REGISTER"))
                .andExpect(jsonPath("$.remainingDailyQuota").value(4))
                .andReturn();

        // Active user must NOT exist prior to OTP verification
        assertThat(userRepository.findByEmail("ada@gmail.com")).isEmpty();

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(otpEmailSender).sendOtpEmail(eq("ada@gmail.com"), eq("Ada Lovelace"), otpCaptor.capture(), eq(OtpPurpose.REGISTER), anyLong());
        String sentOtp = otpCaptor.getValue();
        assertThat(sentOtp).matches("^\\d{6}$");

        JsonNode step1Body = objectMapper.readTree(step1Result.getResponse().getContentAsString());
        UUID challengeId = UUID.fromString(step1Body.get("challengeId").asText());

        // Raw OTP must NEVER be persisted in database
        EmailOtpChallenge storedChallenge = otpChallengeRepository.findById(challengeId).orElseThrow();
        assertThat(storedChallenge.getOtpHash()).isNotEqualTo(sentOtp);
        assertThat(storedChallenge.getOtpHash()).hasSize(64);

        // Wrong OTP must not create the user
        String wrongVerifyBody = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("challengeId", challengeId.toString());
            put("email", "ada@gmail.com");
            put("otp", "000000".equals(sentOtp) ? "111111" : "000000");
        }});
        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongVerifyBody))
                .andExpect(status().isUnauthorized());
        assertThat(userRepository.findByEmail("ada@gmail.com")).isEmpty();

        String verifyBody = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("challengeId", challengeId.toString());
            put("email", "ada@gmail.com");
            put("otp", sentOtp);
        }});

        MvcResult verifyResult = mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("ada@gmail.com"))
                .andExpect(jsonPath("$.user.name").value("Ada Lovelace"))
                .andReturn();

        assertThat(verifyResult.getResponse().getContentAsString()).doesNotContain("StrongPassword123");

        User persisted = userRepository.findByEmail("ada@gmail.com").orElseThrow();
        assertThat(persisted.isEmailVerified()).isTrue();
        assertThat(passwordEncoder.matches("StrongPassword123", persisted.getPassword())).isTrue();

        // Single-use OTP cannot be replayed
        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyBody))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateEmailIsRejected() throws Exception {
        registerUser("Grace Hopper", "grace@gmail.com", "StrongPassword123");

        String duplicatePayload = """
                {
                  "name": "Grace Two",
                  "email": "GRACE@gmail.com",
                  "password": "AnotherPassword123"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicatePayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void failedEmailDeliveryCompensatesChallengeAndDailyQuotaAndAllowsImmediateRetry() throws Exception {
        doThrow(new ExternalServiceException(
                HttpStatus.BAD_GATEWAY,
                "Unable to deliver verification email right now. Please try again shortly."
        )).when(otpEmailSender).sendOtpEmail(
                eq("retry-user@gmail.com"),
                anyString(),
                anyString(),
                eq(OtpPurpose.REGISTER),
                anyLong()
        );

        String payload = """
                {
                  "name": "Retry User",
                  "email": "retry-user@gmail.com",
                  "password": "StrongPassword123"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andExpect(jsonPath("$.message").value("Unable to deliver verification email right now. Please try again shortly."));

        assertThat(otpChallengeRepository
                .findTopByEmailAndPurposeAndConsumedFalseAndInvalidatedFalseOrderByCreatedAtDesc(
                        "retry-user@gmail.com",
                        OtpPurpose.REGISTER
                )).isEmpty();
        EmailOtpDailyQuota quotaAfterFailure = otpDailyQuotaRepository
                .findByEmailAndUtcDate("retry-user@gmail.com", LocalDate.now(ZoneOffset.UTC))
                .orElseThrow();
        assertThat(quotaAfterFailure.getSentCount()).isZero();

        doNothing().when(otpEmailSender).sendOtpEmail(
                eq("retry-user@gmail.com"),
                anyString(),
                anyString(),
                eq(OtpPurpose.REGISTER),
                anyLong()
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.dailySentCount").value(1))
                .andExpect(jsonPath("$.remainingDailyQuota").value(4));
    }

    @Test
    void registrationRejectsInvalidEmailAndAllowsResendAfterCooldownWithNewChallengeOnly() throws Exception {
        String invalidPayload = """
                {
                  "name": "Invalid Email",
                  "email": "not-an-email",
                  "password": "StrongPassword123"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest());

        String validPayload = """
                {
                  "name": "Resend Flow User",
                  "email": "resendflow@outlook.com",
                  "password": "StrongPassword123"
                }
                """;

        MvcResult step1 = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isAccepted())
                .andReturn();

        ArgumentCaptor<String> firstOtpCaptor = ArgumentCaptor.forClass(String.class);
        verify(otpEmailSender).sendOtpEmail(eq("resendflow@outlook.com"), eq("Resend Flow User"), firstOtpCaptor.capture(), eq(OtpPurpose.REGISTER), anyLong());
        String firstOtp = firstOtpCaptor.getValue();
        UUID firstChallengeId = UUID.fromString(objectMapper.readTree(step1.getResponse().getContentAsString()).get("challengeId").asText());

        EmailOtpChallenge firstChallenge = otpChallengeRepository.findById(firstChallengeId).orElseThrow();
        firstChallenge.setLastSentAt(Instant.now().minusSeconds(65));
        otpChallengeRepository.saveAndFlush(firstChallenge);
        reset(otpEmailSender);

        String resendPayload = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("challengeId", firstChallengeId.toString());
            put("email", "resendflow@outlook.com");
            put("purpose", "REGISTER");
        }});

        MvcResult resendResult = mockMvc.perform(post("/api/v1/auth/otp/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resendPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailySentCount").value(2))
                .andExpect(jsonPath("$.remainingDailyQuota").value(3))
                .andReturn();

        ArgumentCaptor<String> secondOtpCaptor = ArgumentCaptor.forClass(String.class);
        verify(otpEmailSender).sendOtpEmail(eq("resendflow@outlook.com"), eq("Resend Flow User"), secondOtpCaptor.capture(), eq(OtpPurpose.REGISTER), anyLong());
        String secondOtp = secondOtpCaptor.getValue();
        UUID secondChallengeId = UUID.fromString(objectMapper.readTree(resendResult.getResponse().getContentAsString()).get("challengeId").asText());
        assertThat(secondChallengeId).isNotEqualTo(firstChallengeId);

        String oldVerifyPayload = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("challengeId", firstChallengeId.toString());
            put("email", "resendflow@outlook.com");
            put("otp", firstOtp);
        }});
        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oldVerifyPayload))
                .andExpect(status().isUnauthorized());

        String mismatchedVerifyPayload = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("challengeId", firstChallengeId.toString());
            put("email", "resendflow@outlook.com");
            put("otp", secondOtp);
        }});
        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mismatchedVerifyPayload))
                .andExpect(status().isUnauthorized());

        String newVerifyPayload = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("challengeId", secondChallengeId.toString());
            put("email", "resendflow@outlook.com");
            put("otp", secondOtp);
        }});
        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newVerifyPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void loginIssuesJwtAndRefreshCookieDirectlyWithoutSendingOtp() throws Exception {
        registerUser("Linus Torvalds", "linus@gmail.com", "StrongPassword123");

        String loginPayload = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("email", "linus@gmail.com");
            put("password", "StrongPassword123");
        }});

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("linus@gmail.com"))
                .andReturn();

        verify(otpEmailSender, never()).sendOtpEmail(anyString(), anyString(), anyString(), org.mockito.ArgumentMatchers.any(), anyLong());

        Cookie refreshCookie = loginResult.getResponse().getCookie("codeatlas_refresh_token");
        assertThat(refreshCookie).isNotNull();
        assertThat(refreshCookie.isHttpOnly()).isTrue();
    }

    @Test
    void invalidLoginIsRejectedWithoutSendingOtp() throws Exception {
        registerUser("Ken Thompson", "ken@gmail.com", "StrongPassword123");

        String wrongPassword = """
                {
                  "email": "ken@gmail.com",
                  "password": "WrongPassword999"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongPassword))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        verify(otpEmailSender, never()).sendOtpEmail(anyString(), anyString(), anyString(), org.mockito.ArgumentMatchers.any(), anyLong());
    }

    @Test
    void changePasswordRequiresAuthValidatesCurrentPasswordHashesWithBcryptAndRevokesRefreshSessions() throws Exception {
        mockMvc.perform(post("/api/v1/users/me/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "OldPassword123",
                                  "newPassword": "NewStrongPassword456",
                                  "confirmNewPassword": "NewStrongPassword456"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        registerUser("Dennis Ritchie", "dennis@gmail.com", "StrongPassword123");
        MvcResult loginResult = loginUser("dennis@gmail.com", "StrongPassword123");
        String accessToken = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("accessToken").asText();
        Cookie oldRefreshCookie = loginResult.getResponse().getCookie("codeatlas_refresh_token");
        assertThat(oldRefreshCookie).isNotNull();

        // Wrong current password must be rejected
        mockMvc.perform(post("/api/v1/users/me/change-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "WrongCurrentPassword",
                                  "newPassword": "NewStrongPassword456",
                                  "confirmNewPassword": "NewStrongPassword456"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Current password is incorrect"));

        // Mismatched confirmation must be rejected
        mockMvc.perform(post("/api/v1/users/me/change-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "StrongPassword123",
                                  "newPassword": "NewStrongPassword456",
                                  "confirmNewPassword": "DifferentPassword789"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Valid password change succeeds, stores BCrypt hash, and revokes old refresh session
        mockMvc.perform(post("/api/v1/users/me/change-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "StrongPassword123",
                                  "newPassword": "NewStrongPassword456",
                                  "confirmNewPassword": "NewStrongPassword456"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Password changed successfully")));

        User updated = userRepository.findByEmail("dennis@gmail.com").orElseThrow();
        assertThat(passwordEncoder.matches("NewStrongPassword456", updated.getPassword())).isTrue();
        assertThat(passwordEncoder.matches("StrongPassword123", updated.getPassword())).isFalse();

        // Old refresh token is revoked
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(oldRefreshCookie))
                .andExpect(status().isUnauthorized());

        // Old password fails login, new password succeeds
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "dennis@gmail.com",
                                  "password": "StrongPassword123"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        loginUser("dennis@gmail.com", "NewStrongPassword456");
    }

    @Test
    void forgotPasswordOtpFlowEnforcesSecuritySingleUseExpiryLockoutAndAntiEnumeration() throws Exception {
        // Unregistered email receives generic non-enumerating 202 response and sends NO email
        MvcResult unregisteredResp = mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "nobody@gmail.com"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.challengeId").isNotEmpty())
                .andExpect(jsonPath("$.purpose").value("PASSWORD_RESET"))
                .andExpect(jsonPath("$.message").value("If an account exists for this email address, a verification code has been sent."))
                .andReturn();

        verify(otpEmailSender, never()).sendOtpEmail(anyString(), anyString(), anyString(), org.mockito.ArgumentMatchers.any(), anyLong());

        // Resend on unregistered email also returns generic non-enumerating response without sending email
        UUID syntheticId = UUID.fromString(objectMapper.readTree(unregisteredResp.getResponse().getContentAsString()).get("challengeId").asText());
        mockMvc.perform(post("/api/v1/auth/otp/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("challengeId", syntheticId.toString());
                            put("email", "nobody@gmail.com");
                            put("purpose", "PASSWORD_RESET");
                        }})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("If an account exists for this email address, a verification code has been sent."));
        verify(otpEmailSender, never()).sendOtpEmail(anyString(), anyString(), anyString(), org.mockito.ArgumentMatchers.any(), anyLong());

        // Register real user and create an active login refresh session
        registerUser("Margaret Hamilton", "margaret@gmail.com", "StrongPassword123");
        MvcResult initialLogin = loginUser("margaret@gmail.com", "StrongPassword123");
        Cookie activeSessionCookie = initialLogin.getResponse().getCookie("codeatlas_refresh_token");
        assertThat(activeSessionCookie).isNotNull();

        // Cannot reset password without verified OTP token
        mockMvc.perform(post("/api/v1/auth/forgot-password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resetToken": "forged-token-without-otp",
                                  "newPassword": "RecoveredPassword789",
                                  "confirmNewPassword": "RecoveredPassword789"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        // Step 1: Request PASSWORD_RESET OTP
        MvcResult step1 = mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "margaret@gmail.com"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.purpose").value("PASSWORD_RESET"))
                .andExpect(jsonPath("$.message").value("If an account exists for this email address, a verification code has been sent."))
                .andReturn();

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(otpEmailSender).sendOtpEmail(eq("margaret@gmail.com"), eq("Margaret Hamilton"), otpCaptor.capture(), eq(OtpPurpose.PASSWORD_RESET), anyLong());
        String firstOtp = otpCaptor.getValue();
        UUID challengeId = UUID.fromString(objectMapper.readTree(step1.getResponse().getContentAsString()).get("challengeId").asText());

        // 5 wrong attempts lock out challenge and 60s cooldown blocks immediate resend
        String wrongOtpPayload = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("challengeId", challengeId.toString());
            put("email", "margaret@gmail.com");
            put("otp", "000000".equals(firstOtp) ? "999999" : "000000");
        }});
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/forgot-password/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(wrongOtpPayload))
                    .andExpect(status().isUnauthorized());
        }

        String resendPayload = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("challengeId", challengeId.toString());
            put("email", "margaret@gmail.com");
            put("purpose", "PASSWORD_RESET");
        }});
        mockMvc.perform(post("/api/v1/auth/otp/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resendPayload))
                .andExpect(status().isTooManyRequests());

        // Advance past cooldown and resend fresh PASSWORD_RESET OTP
        EmailOtpChallenge lockedOut = otpChallengeRepository.findById(challengeId).orElseThrow();
        lockedOut.setLastSentAt(Instant.now().minusSeconds(65));
        otpChallengeRepository.saveAndFlush(lockedOut);
        reset(otpEmailSender);

        MvcResult resendStep = mockMvc.perform(post("/api/v1/auth/otp/resend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resendPayload))
                .andExpect(status().isOk())
                .andReturn();
        ArgumentCaptor<String> secondOtpCaptor = ArgumentCaptor.forClass(String.class);
        verify(otpEmailSender).sendOtpEmail(eq("margaret@gmail.com"), eq("Margaret Hamilton"), secondOtpCaptor.capture(), eq(OtpPurpose.PASSWORD_RESET), anyLong());
        UUID secondChallengeId = UUID.fromString(objectMapper.readTree(resendStep.getResponse().getContentAsString()).get("challengeId").asText());

        // Step 2: Verify OTP -> issues single-use resetToken (NOT a login JWT!)
        MvcResult verifyResp = mockMvc.perform(post("/api/v1/auth/forgot-password/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("challengeId", secondChallengeId.toString());
                            put("email", "margaret@gmail.com");
                            put("otp", secondOtpCaptor.getValue());
                        }})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resetToken").isNotEmpty())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andReturn();

        assertThat(verifyResp.getResponse().getCookie("codeatlas_refresh_token")).isNull();
        String resetToken = objectMapper.readTree(verifyResp.getResponse().getContentAsString()).get("resetToken").asText();

        // Reset token cannot be used as a Bearer access token
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + resetToken))
                .andExpect(status().isUnauthorized());

        // Step 3: Complete password reset
        String resetBody = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("resetToken", resetToken);
            put("newPassword", "RecoveredPassword789");
            put("confirmNewPassword", "RecoveredPassword789");
        }});
        mockMvc.perform(post("/api/v1/auth/forgot-password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetBody))
                .andExpect(status().isOk());

        // Single-use reset token cannot be replayed
        mockMvc.perform(post("/api/v1/auth/forgot-password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetBody))
                .andExpect(status().isUnauthorized());

        // Password stored as BCrypt hash and previous refresh session revoked
        User recovered = userRepository.findByEmail("margaret@gmail.com").orElseThrow();
        assertThat(passwordEncoder.matches("RecoveredPassword789", recovered.getPassword())).isTrue();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(activeSessionCookie))
                .andExpect(status().isUnauthorized());

        // Login succeeds with recovered password
        loginUser("margaret@gmail.com", "RecoveredPassword789");

        // Expired resetToken is rejected
        reset(otpEmailSender);
        EmailOtpChallenge third = otpChallengeRepository.findById(secondChallengeId).orElseThrow();
        third.setLastSentAt(Instant.now().minusSeconds(65));
        otpChallengeRepository.saveAndFlush(third);

        MvcResult newRecovery = mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"margaret@gmail.com\"}"))
                .andExpect(status().isAccepted())
                .andReturn();
        ArgumentCaptor<String> thirdOtp = ArgumentCaptor.forClass(String.class);
        verify(otpEmailSender).sendOtpEmail(eq("margaret@gmail.com"), eq("Margaret Hamilton"), thirdOtp.capture(), eq(OtpPurpose.PASSWORD_RESET), anyLong());
        UUID thirdChallengeId = UUID.fromString(objectMapper.readTree(newRecovery.getResponse().getContentAsString()).get("challengeId").asText());

        MvcResult thirdVerify = mockMvc.perform(post("/api/v1/auth/forgot-password/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("challengeId", thirdChallengeId.toString());
                            put("email", "margaret@gmail.com");
                            put("otp", thirdOtp.getValue());
                        }})))
                .andExpect(status().isOk())
                .andReturn();
        String expiringToken = objectMapper.readTree(thirdVerify.getResponse().getContentAsString()).get("resetToken").asText();

        PasswordResetToken storedToken = passwordResetTokenRepository.findAll().stream()
                .filter(t -> !t.isUsed())
                .findFirst()
                .orElseThrow();
        storedToken.setExpiresAt(Instant.now().minusSeconds(5));
        passwordResetTokenRepository.saveAndFlush(storedToken);

        mockMvc.perform(post("/api/v1/auth/forgot-password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("resetToken", expiringToken);
                            put("newPassword", "AnotherPassword999");
                            put("confirmNewPassword", "AnotherPassword999");
                        }})))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void profileEndpointsEnforceAuthAndAllowNameUpdateOnly() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());

        registerUser("James Gosling", "james@gmail.com", "StrongPassword123");
        MvcResult loginResult = loginUser("james@gmail.com", "StrongPassword123");
        String accessToken = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("accessToken").asText();

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("james@gmail.com"))
                .andExpect(jsonPath("$.name").value("James Gosling"))
                .andExpect(jsonPath("$.role").value("USER"));

        String updatePayload = """
                {
                  "name": "James A. Gosling",
                  "role": "ADMIN"
                }
                """;

        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("James A. Gosling"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void refreshRotatesTokenAndRejectsReusedOrRevokedTokens() throws Exception {
        registerUser("Martin Fowler", "martin@gmail.com", "StrongPassword123");
        MvcResult loginResult = loginUser("martin@gmail.com", "StrongPassword123");
        Cookie initialCookie = loginResult.getResponse().getCookie("codeatlas_refresh_token");
        assertThat(initialCookie).isNotNull();

        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(initialCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        Cookie rotatedCookie = refreshResult.getResponse().getCookie("codeatlas_refresh_token");
        assertThat(rotatedCookie).isNotNull();
        assertThat(rotatedCookie.getValue()).isNotEqualTo(initialCookie.getValue());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(initialCookie))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(rotatedCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesTokenAndClearsCookie() throws Exception {
        registerUser("Barbara Liskov", "barbara@gmail.com", "StrongPassword123");
        MvcResult loginResult = loginUser("barbara@gmail.com", "StrongPassword123");
        Cookie refreshCookie = loginResult.getResponse().getCookie("codeatlas_refresh_token");
        assertThat(refreshCookie).isNotNull();

        MvcResult logoutResult = mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(refreshCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out successfully"))
                .andReturn();

        Cookie clearedCookie = logoutResult.getResponse().getCookie("codeatlas_refresh_token");
        assertThat(clearedCookie).isNotNull();
        assertThat(clearedCookie.getMaxAge()).isZero();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
    }

    private void registerUser(String name, String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("name", name);
            put("email", email);
            put("password", password);
        }});

        MvcResult step1 = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isAccepted())
                .andReturn();

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(otpEmailSender, atLeastOnce()).sendOtpEmail(eq(email.trim().toLowerCase()), anyString(), otpCaptor.capture(), eq(OtpPurpose.REGISTER), anyLong());

        UUID challengeId = UUID.fromString(objectMapper.readTree(step1.getResponse().getContentAsString()).get("challengeId").asText());
        String verifyBody = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("challengeId", challengeId.toString());
            put("email", email);
            put("otp", otpCaptor.getValue());
        }});

        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyBody))
                .andExpect(status().isCreated());
        reset(otpEmailSender);
    }

    private MvcResult loginUser(String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(new LinkedHashMap<>() {{
            put("email", email);
            put("password", password);
        }});

        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
    }
}
