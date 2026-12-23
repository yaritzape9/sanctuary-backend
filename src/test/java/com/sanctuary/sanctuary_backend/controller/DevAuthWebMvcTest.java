package com.sanctuary.sanctuary_backend.controller;

import com.sanctuary.sanctuary_backend.model.Role;
import com.sanctuary.sanctuary_backend.model.User;
import com.sanctuary.sanctuary_backend.service.DevAuthService;
import com.sanctuary.sanctuary_backend.support.SecuredWebMvcTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.NoSuchElementException;

import static com.sanctuary.sanctuary_backend.support.ApiRequests.invalidFields;
import static com.sanctuary.sanctuary_backend.support.ApiRequests.postJson;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The dev-only endpoints (they only exist with the dev profile). */
@SecuredWebMvcTest(DevAuthController.class)
@ActiveProfiles("dev")
class DevAuthWebMvcTest {

    private static final String BODY = "{\"email\":\"dev@example.com\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DevAuthService devAuthService;

    @ParameterizedTest
    @ValueSource(strings = {"/api/dev/token", "/api/dev/promote"})
    void blankOrInvalidEmail_returns400(String path) throws Exception {
        for (String body : new String[] {"{}", "{\"email\":\"  \"}", "{\"email\":\"not-an-email\"}"}) {
            mockMvc.perform(postJson(path, body))
                .andExpect(invalidFields("email"));
        }

        verifyNoInteractions(devAuthService);
    }

    @Test
    void token_returnsTheMintedToken() throws Exception {
        when(devAuthService.mintTokenForEmail("dev@example.com")).thenReturn("jwt");

        mockMvc.perform(postJson("/api/dev/token", BODY))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").value("jwt"));
    }

    @Test
    void promote_returnsTheNewRole() throws Exception {
        User user = new User();
        user.setEmail("dev@example.com");
        user.setRole(Role.DEV);
        when(devAuthService.promoteToDev("dev@example.com")).thenReturn(user);

        mockMvc.perform(postJson("/api/dev/promote", BODY))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("dev@example.com"))
            .andExpect(jsonPath("$.role").value("DEV"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/dev/token", "/api/dev/promote"})
    void unknownEmail_returns404WithAnEmptyBody(String path) throws Exception {
        when(devAuthService.mintTokenForEmail(any())).thenThrow(new NoSuchElementException("No such user"));
        when(devAuthService.promoteToDev(any())).thenThrow(new NoSuchElementException("No such user"));

        mockMvc.perform(postJson(path, BODY))
            .andExpect(status().isNotFound())
            .andExpect(content().string(""));
    }
}
