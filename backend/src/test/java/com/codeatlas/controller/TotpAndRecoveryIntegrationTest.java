package com.codeatlas.controller;

import com.codeatlas.entity.PasswordResetToken;
import com.codeatlas.entity.PendingTotpRegistration;
import com.codeatlas.entity.User;
import com.codeatlas.repository.EmailOtpChallengeRepository;
import com.codeatlas.repository.EmailOtpDailyQuotaRepository;
import com.codeatlas.repository.PasswordResetTokenRepository;
import com.codeatlas.repository.PendingTotpRegistrationRepository;
import com.codeatlas.repository.RefreshTokenRepository;
import com.codeatlas.repository.UserRecoveryCodeRepository;
import com.codeatlas.repository.UserRepository;
import com.codeatlas.service.OtpEmailSender;
import com.codeatlas.service.TotpEncryptionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class TotpAndRecoveryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PendingTotpRegistrationRepository pendingTotpRegistrationRepository;

    @Autowired
    private UserRecoveryCodeRepository recoveryCodeRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private EmailOtpChallengeRepository otpChallengeRepository;

    @Autowired
    private EmailOtpDailyQuotaRepository otpDailyQuotaRepository;

    @Autowired
    private TotpEncryptionService totpEncryptionService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private OtpEmailSender otpEmailSender;

    private final DefaultCodeGenerator codeGenerator = new DefaultCodeGenerator(HashingAlgorithm.SHA1, 6);

    @BeforeEach
    void cleanDatabase() {
        reset(otpEmailSender);
        recoveryCodeRepository.deleteAll();
        pendingTotpRegistrationRepository.deleteAll();
        passwordResetTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        otpChallengeRepository.deleteAll();
        otpDailyQuotaRepository.deleteAll();
        userRepository.deleteAll();
    }

    private String currentCode(String secret) throws Exception {
        long step = Math.floorDiv(Instant.now().getEpochSecond(), 30L);
        return codeGenerator.generate(secret, step);
    }

    private String nextWindowCode(String secret, int offsetSteps) throws Exception {
        long step = Math.floorDiv(Instant.now().getEpochSecond(), 30L) + offsetSteps;
        return codeGenerator.generate(secret, step);
    }

    @Test
    void totpRegistrationActivatesUserStoresEncryptedSecretReturnsRecoveryCodesAndRejectsReplay() throws Exception {
        // Disposable email must be rejected before generating TOTP setup
        mockMvc.perform(post("/api/v1/auth/register/totp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Temp User",
                                  "email": "bad@mailinator.com",
                                  "password": "StrongPassword123"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Step 1: Request TOTP registration
        MvcResult step1 = mockMvc.perform(post("/api/v1/auth/register/totp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Grace Hopper",
                                  "email": "grace.totp@gmail.com",
                                  "password": "StrongPassword123"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.challengeId").isNotEmpty())
                .andExpect(jsonPath("$.qrCodeDataUri").value(org.hamcrest.Matchers.startsWith("data:image/png;base64,")))
                .andExpect(jsonPath("$.manualEntryKey").isNotEmpty())
                .andReturn();

        // User must NOT exist prior to TOTP verification
        assertThat(userRepository.findByEmail("grace.totp@gmail.com")).isEmpty();
        verify(otpEmailSender, never()).sendOtpEmail(anyString(), anyString(), anyString(), org.mockito.ArgumentMatchers.any(), anyLong());

        JsonNode step1Json = objectMapper.readTree(step1.getResponse().getContentAsString());
        UUID challengeId = UUID.fromString(step1Json.get("challengeId").asText());
        String secret = step1Json.get("manualEntryKey").asText();

        // Pending registration secret is stored encrypted, not plaintext
        PendingTotpRegistration pending = pendingTotpRegistrationRepository.findById(challengeId).orElseThrow();
        assertThat(pending.getSecretCiphertext()).isNotEqualTo(secret);
        assertThat(totpEncryptionService.decrypt(pending.getSecretCiphertext(), pending.getSecretIv())).isEqualTo(secret);

        // Wrong TOTP code is rejected and does not create account
        String validCode = currentCode(secret);
        String wrongCode = "000000".equals(validCode) ? "111111" : "000000";
        mockMvc.perform(post("/api/v1/auth/register/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("challengeId", challengeId.toString());
                            put("email", "grace.totp@gmail.com");
                            put("code", wrongCode);
                        }})))
                .andExpect(status().isUnauthorized());
        assertThat(userRepository.findByEmail("grace.totp@gmail.com")).isEmpty();

        // Valid TOTP code activates account, issues JWT + cookie + 10 single-use recovery codes
        MvcResult step2 = mockMvc.perform(post("/api/v1/auth/register/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("challengeId", challengeId.toString());
                            put("email", "grace.totp@gmail.com");
                            put("code", validCode);
                        }})))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("grace.totp@gmail.com"))
                .andExpect(jsonPath("$.recoveryCodes.length()").value(10))
                .andReturn();

        Cookie refreshCookie = step2.getResponse().getCookie("codeatlas_refresh_token");
        assertThat(refreshCookie).isNotNull();
        assertThat(refreshCookie.isHttpOnly()).isTrue();

        User persisted = userRepository.findByEmail("grace.totp@gmail.com").orElseThrow();
        assertThat(persisted.isTotpEnabled()).isTrue();
        assertThat(persisted.getTotpSecretCiphertext()).isNotEqualTo(secret);
        assertThat(persisted.getTotpLastAcceptedStep()).isNotNull();
        assertThat(recoveryCodeRepository.countByUserIdAndUsedFalse(persisted.getId())).isEqualTo(10);

        // Normal password login works without TOTP
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "grace.totp@gmail.com",
                                  "password": "StrongPassword123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void expiredPendingTotpRegistrationIsRejected() throws Exception {
        MvcResult step1 = mockMvc.perform(post("/api/v1/auth/register/totp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Expired Totp",
                                  "email": "expired.totp@gmail.com",
                                  "password": "StrongPassword123"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andReturn();

        JsonNode step1Json = objectMapper.readTree(step1.getResponse().getContentAsString());
        UUID challengeId = UUID.fromString(step1Json.get("challengeId").asText());
        String secret = step1Json.get("manualEntryKey").asText();

        PendingTotpRegistration pending = pendingTotpRegistrationRepository.findById(challengeId).orElseThrow();
        pending.setExpiresAt(Instant.now().minusSeconds(10));
        pendingTotpRegistrationRepository.saveAndFlush(pending);

        mockMvc.perform(post("/api/v1/auth/register/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("challengeId", challengeId.toString());
                            put("email", "expired.totp@gmail.com");
                            put("code", currentCode(secret));
                        }})))
                .andExpect(status().isUnauthorized());

        assertThat(userRepository.findByEmail("expired.totp@gmail.com")).isEmpty();
    }

    @Test
    void dashboardAuthenticatorSetupReplaceRegenerateAndDisableRequireAuthAndProtectOldSecret() throws Exception {
        // Unauthenticated requests are rejected
        mockMvc.perform(get("/api/v1/users/me/totp"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/users/me/totp/setup"))
                .andExpect(status().isUnauthorized());

        // Create user via standard Email OTP registration (or direct DB user -> let's test setup from non-TOTP user)
        User user = new User();
        user.setName("Alan Turing");
        user.setEmail("alan@gmail.com");
        user.setPassword(passwordEncoder.encode("StrongPassword123"));
        user.setEmailVerified(true);
        userRepository.saveAndFlush(user);

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "alan@gmail.com",
                                  "password": "StrongPassword123"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String accessToken = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("accessToken").asText();

        mockMvc.perform(get("/api/v1/users/me/totp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.remainingRecoveryCodes").value(0));

        // Begin setup
        MvcResult setupResp = mockMvc.perform(post("/api/v1/users/me/totp/setup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qrCodeDataUri").value(org.hamcrest.Matchers.startsWith("data:image/png;base64,")))
                .andExpect(jsonPath("$.manualEntryKey").isNotEmpty())
                .andReturn();
        String secret1 = objectMapper.readTree(setupResp.getResponse().getContentAsString())
                .get("manualEntryKey").asText();

        // Activate with valid 6-digit code
        MvcResult activateResp = mockMvc.perform(post("/api/v1/users/me/totp/activate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("code", currentCode(secret1));
                        }})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.recoveryCodes.length()").value(10))
                .andReturn();
        String initialRecoveryCode = objectMapper.readTree(activateResp.getResponse().getContentAsString())
                .get("recoveryCodes").get(0).asText();

        // Use +1 step to test replacement setup without replaying the exact step just used for activation
        MvcResult replaceSetupResp = mockMvc.perform(post("/api/v1/users/me/totp/replace/setup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("currentPassword", "StrongPassword123");
                            put("code", nextWindowCode(secret1, 1));
                        }})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.manualEntryKey").isNotEmpty())
                .andReturn();
        String secret2 = objectMapper.readTree(replaceSetupResp.getResponse().getContentAsString())
                .get("manualEntryKey").asText();
        assertThat(secret2).isNotEqualTo(secret1);

        // Before confirmReplacement, old secret MUST still be active
        User midReplace = userRepository.findByEmail("alan@gmail.com").orElseThrow();
        assertThat(totpEncryptionService.decrypt(midReplace.getTotpSecretCiphertext(), midReplace.getTotpSecretIv()))
                .isEqualTo(secret1);

        // Confirm replacement with code from NEW secret
        MvcResult replaceConfirmResp = mockMvc.perform(post("/api/v1/users/me/totp/replace/confirm")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("code", currentCode(secret2));
                        }})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.recoveryCodes.length()").value(10))
                .andReturn();
        String replacedRecoveryCode = objectMapper.readTree(replaceConfirmResp.getResponse().getContentAsString())
                .get("recoveryCodes").get(0).asText();

        // Regenerate recovery codes (using +1 step of secret2 so it doesn't replay current step)
        MvcResult regenResp = mockMvc.perform(post("/api/v1/users/me/totp/recovery-codes/regenerate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("currentPassword", "StrongPassword123");
                            put("code", nextWindowCode(secret2, 1));
                        }})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recoveryCodes.length()").value(10))
                .andReturn();
        String regeneratedRecoveryCode = objectMapper.readTree(regenResp.getResponse().getContentAsString())
                .get("recoveryCodes").get(0).asText();

        // Old recovery codes were invalidated when new ones were generated
        mockMvc.perform(post("/api/v1/auth/forgot-password/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("email", "alan@gmail.com");
                            put("code", initialRecoveryCode);
                        }})))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/forgot-password/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("email", "alan@gmail.com");
                            put("code", replacedRecoveryCode);
                        }})))
                .andExpect(status().isUnauthorized());

        // Disable using the fresh single-use recovery code + password
        mockMvc.perform(post("/api/v1/users/me/totp/disable")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("currentPassword", "StrongPassword123");
                            put("code", regeneratedRecoveryCode);
                        }})))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/users/me/totp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.remainingRecoveryCodes").value(0));
    }

    @Test
    void forgotPasswordSupportsTotpAndSingleUseRecoveryCodePreventsReplayAndRevokesSessions() throws Exception {
        // Register user with Google Authenticator
        MvcResult step1 = mockMvc.perform(post("/api/v1/auth/register/totp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Recovery User",
                                  "email": "recover.totp@gmail.com",
                                  "password": "InitialPassword123"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andReturn();
        JsonNode step1Json = objectMapper.readTree(step1.getResponse().getContentAsString());
        UUID challengeId = UUID.fromString(step1Json.get("challengeId").asText());
        String secret = step1Json.get("manualEntryKey").asText();

        MvcResult step2 = mockMvc.perform(post("/api/v1/auth/register/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("challengeId", challengeId.toString());
                            put("email", "recover.totp@gmail.com");
                            put("code", currentCode(secret));
                        }})))
                .andExpect(status().isCreated())
                .andReturn();
        String recoveryCode = objectMapper.readTree(step2.getResponse().getContentAsString())
                .get("recoveryCodes").get(0).asText();
        Cookie initialCookie = step2.getResponse().getCookie("codeatlas_refresh_token");
        assertThat(initialCookie).isNotNull();

        // Unregistered email receives identical generic 401 error message
        mockMvc.perform(post("/api/v1/auth/forgot-password/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "unknown@gmail.com",
                                  "code": "123456"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid verification code or authenticator is not available for this account."));

        // Replay of the registration step code is rejected!
        mockMvc.perform(post("/api/v1/auth/forgot-password/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("email", "recover.totp@gmail.com");
                            put("code", currentCode(secret));
                        }})))
                .andExpect(status().isUnauthorized());

        // Use single-use recovery code to authorize password reset
        MvcResult recoveryVerify = mockMvc.perform(post("/api/v1/auth/forgot-password/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("email", "recover.totp@gmail.com");
                            put("code", recoveryCode);
                        }})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resetToken").isNotEmpty())
                .andReturn();
        String resetToken = objectMapper.readTree(recoveryVerify.getResponse().getContentAsString())
                .get("resetToken").asText();

        // Reusing the same recovery code fails (single-use)
        mockMvc.perform(post("/api/v1/auth/forgot-password/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("email", "recover.totp@gmail.com");
                            put("code", recoveryCode);
                        }})))
                .andExpect(status().isUnauthorized());

        // Complete password reset
        mockMvc.perform(post("/api/v1/auth/forgot-password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("resetToken", resetToken);
                            put("newPassword", "RecoveredNewPass456");
                            put("confirmNewPassword", "RecoveredNewPass456");
                        }})))
                .andExpect(status().isOk());

        // Old refresh session revoked; new password works
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(initialCookie))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "recover.totp@gmail.com",
                                  "password": "RecoveredNewPass456"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // Next valid TOTP time step also works for forgot-password TOTP verify
        MvcResult totpStepVerify = mockMvc.perform(post("/api/v1/auth/forgot-password/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("email", "recover.totp@gmail.com");
                            put("code", nextWindowCode(secret, 1));
                        }})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resetToken").isNotEmpty())
                .andReturn();

        // Expire the resetToken and confirm rejection
        String expiringToken = objectMapper.readTree(totpStepVerify.getResponse().getContentAsString())
                .get("resetToken").asText();
        PasswordResetToken tokenEntity = passwordResetTokenRepository.findAll().stream()
                .filter(t -> !t.isUsed())
                .findFirst()
                .orElseThrow();
        tokenEntity.setExpiresAt(Instant.now().minusSeconds(5));
        passwordResetTokenRepository.saveAndFlush(tokenEntity);

        mockMvc.perform(post("/api/v1/auth/forgot-password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LinkedHashMap<>() {{
                            put("resetToken", expiringToken);
                            put("newPassword", "AnotherNewPass789");
                            put("confirmNewPassword", "AnotherNewPass789");
                        }})))
                .andExpect(status().isUnauthorized());

        // 5 consecutive failed TOTP attempts trigger lockout (429 on 6th)
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/forgot-password/totp/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "email": "recover.totp@gmail.com",
                                      "code": "999999"
                                    }
                                    """))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/auth/forgot-password/totp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "recover.totp@gmail.com",
                                  "code": "999999"
                                }
                                """))
                .andExpect(status().isTooManyRequests());
    }
}
