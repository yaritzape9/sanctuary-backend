package com.sanctuary.sanctuary_backend.controller;

import com.sanctuary.sanctuary_backend.exception.EmailAlreadyRegisteredException;
import com.sanctuary.sanctuary_backend.exception.InvalidGoogleTokenException;
import com.sanctuary.sanctuary_backend.service.AuthService;
import com.sanctuary.sanctuary_backend.support.SecuredWebMvcTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static com.sanctuary.sanctuary_backend.support.ApiRequests.invalidFields;
import static com.sanctuary.sanctuary_backend.support.ApiRequests.postJson;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /api/auth/login and /api/auth/oauth-sync through the real MVC stack. */
@SecuredWebMvcTest(AuthController.class)
class AuthLoginWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthService authService;

    // ── login ──────────────────────────────────────────────────────────────

    @Test
    void login_validBody_reachesService() throws Exception {
        when(authService.login("user@example.com", "short")).thenReturn(Map.of("token", "jwt"));

        // No 12-character minimum on login: a short password is just a wrong one (401 from the service)
        mockMvc.perform(postJson("/api/auth/login", "{\"email\":\"user@example.com\",\"password\":\"short\"}"))
            .andExpect(status().isOk());

        verify(authService).login("user@example.com", "short");
    }

    @Test
    void login_missingFields_returns400NamingBoth() throws Exception {
        mockMvc.perform(postJson("/api/auth/login", "{}"))
            .andExpect(invalidFields("email, password"));

        verify(authService, never()).login(any(), any());
    }

    @Test
    void login_invalidEmail_returns400WithoutEchoingIt() throws Exception {
        mockMvc.perform(postJson("/api/auth/login", "{\"email\":\"PRIVATE-not-an-email\",\"password\":\"pw\"}"))
            .andExpect(invalidFields("email"))
            .andExpect(content().string(not(containsString("PRIVATE-not-an-email"))));

        verify(authService, never()).login(any(), any());
    }

    @Test
    void login_passwordOver72Characters_returns400WithoutEchoingIt() throws Exception {
        String tooLong = "S".repeat(73);
        mockMvc.perform(postJson("/api/auth/login", "{\"email\":\"user@example.com\",\"password\":\"" + tooLong + "\"}"))
            .andExpect(invalidFields("password"))
            .andExpect(content().string(not(containsString(tooLong))));

        verify(authService, never()).login(any(), any());
    }

    // ── oauth-sync ─────────────────────────────────────────────────────────

    @Test
    void oauthSync_passesOnlyTheIdToken_ignoringClientIdentityFields() throws Exception {
        when(authService.oauthSync("google-id-token")).thenReturn(Map.of("userId", "u1", "token", "t"));

        mockMvc.perform(postJson("/api/auth/oauth-sync",
                "{\"idToken\":\"google-id-token\",\"email\":\"victim@test.com\",\"googleId\":\"victim-google\"}"))
            .andExpect(status().isOk());

        verify(authService).oauthSync("google-id-token");
    }

    @Test
    void oauthSync_invalidGoogleToken_returns401() throws Exception {
        when(authService.oauthSync(any())).thenThrow(new InvalidGoogleTokenException());

        mockMvc.perform(postJson("/api/auth/oauth-sync", "{\"idToken\":\"forged\"}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("Google sign-in could not be verified"));
    }

    @Test
    void oauthSync_emailHasPasswordAccount_returns409() throws Exception {
        when(authService.oauthSync(any())).thenThrow(new EmailAlreadyRegisteredException());

        mockMvc.perform(postJson("/api/auth/oauth-sync", "{\"idToken\":\"valid\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"idToken\":\"  \"}",
        "{\"email\":\"victim@test.com\",\"googleId\":\"victim-google\"}"
    })
    void oauthSync_blankOrMissingIdToken_returns400(String body) throws Exception {
        mockMvc.perform(postJson("/api/auth/oauth-sync", body))
            .andExpect(invalidFields("idToken"));

        verify(authService, never()).oauthSync(any());
    }

    @Test
    void oauthSync_oversizedIdToken_returns400WithoutEchoingIt() throws Exception {
        String huge = "t".repeat(4097);
        mockMvc.perform(postJson("/api/auth/oauth-sync", "{\"idToken\":\"" + huge + "\"}"))
            .andExpect(invalidFields("idToken"))
            .andExpect(content().string(not(containsString(huge))));

        verify(authService, never()).oauthSync(any());
    }

    @Test
    void oauthSync_tokenOf4096Characters_reachesService() throws Exception {
        String longest = "t".repeat(4096);
        when(authService.oauthSync(longest)).thenReturn(Map.of("token", "jwt"));

        mockMvc.perform(postJson("/api/auth/oauth-sync", "{\"idToken\":\"" + longest + "\"}"))
            .andExpect(status().isOk());
    }
}
