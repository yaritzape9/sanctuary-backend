package com.sanctuary.sanctuary_backend.controller;

import com.sanctuary.sanctuary_backend.config.JwtUtil;
import com.sanctuary.sanctuary_backend.model.Sighting;
import com.sanctuary.sanctuary_backend.service.SightingService;
import com.sanctuary.sanctuary_backend.support.SecuredWebMvcTest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;

import static com.sanctuary.sanctuary_backend.support.ApiRequests.bearer;
import static com.sanctuary.sanctuary_backend.support.ApiRequests.invalidFields;
import static com.sanctuary.sanctuary_backend.support.ApiRequests.postJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GET and POST /api/sightings through the real MVC stack: server-owned fields can't be set by
 * the client, input limits, and responses that never name the reporter.
 */
@SecuredWebMvcTest(SightingController.class)
class SightingWebMvcTest {

    private static final String REPORTER = "real-reporter";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @MockBean
    private SightingService service;

    private MockHttpServletRequestBuilder create(String body) {
        return postJson("/api/sightings", body).header("Authorization", bearer(jwtUtil, REPORTER));
    }

    private static String body(String location, String description, Object lat, Object lng) {
        return """
            {"location": %s, "description": %s, "lat": %s, "lng": %s}
            """.formatted(quoted(location), quoted(description), lat, lng);
    }

    private static String quoted(String s) {
        return s == null ? "null" : "\"" + s + "\"";
    }

    private void serviceSavesWhatItIsGiven() {
        when(service.create(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void create_serverOwnedFieldsInBodyNeverReachTheService() throws Exception {
        serviceSavesWhatItIsGiven();

        // Mass-assignment attempt: every server-owned field set by the client
        mockMvc.perform(create("""
                {"location": "Main St", "description": "two vans", "lat": 40.7, "lng": -74.0,
                 "id": "attacker-id", "status": "confirmed", "confirmations": ["a", "b", "c"],
                 "removed": true, "reportedBy": "victim-user", "createdAt": "2000-01-01T00:00:00"}
                """))
            .andExpect(status().isOk());

        ArgumentCaptor<Sighting> captor = ArgumentCaptor.forClass(Sighting.class);
        verify(service).create(captor.capture());
        Sighting saved = captor.getValue();
        assertThat(saved.getId()).isNull();
        assertThat(saved.getStatus()).isEqualTo("pending");
        assertThat(saved.getConfirmations()).isEmpty();
        assertThat(saved.getRemoved()).isFalse();
        assertThat(saved.getReportedBy()).isEqualTo(REPORTER);
        assertThat(saved.getCreatedAt()).isNull();
        assertThat(saved.getLocation()).isEqualTo("Main St");
        assertThat(saved.getDescription()).isEqualTo("two vans");
        assertThat(saved.getLat()).isEqualTo(40.7);
        assertThat(saved.getLng()).isEqualTo(-74.0);
    }

    @Test
    void getAll_publicListDoesNotExposeReporter() throws Exception {
        Sighting s = new Sighting();
        s.setId("sighting-1");
        s.setLocation("Main St");
        s.setReportedBy("reporter-user-id");
        s.setConfirmations(new ArrayList<>(List.of("confirmer-user-id")));
        when(service.getAll()).thenReturn(List.of(s));

        // No token: GET /api/sightings is public
        mockMvc.perform(get("/api/sightings"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value("sighting-1"))
            .andExpect(jsonPath("$[0].reportedBy").doesNotExist())
            .andExpect(jsonPath("$[0].confirmations").doesNotExist());
    }

    @Test
    void create_responseDoesNotEchoReporter() throws Exception {
        serviceSavesWhatItIsGiven();

        mockMvc.perform(create(body("Main St", "two vans", 40.7, -74.0)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.location").value("Main St"))
            .andExpect(jsonPath("$.reportedBy").doesNotExist());
    }

    @Test
    void create_descriptionOver1000Chars_returns400() throws Exception {
        mockMvc.perform(create(body("Main St", "x".repeat(1001), 40.7, -74.0)))
            .andExpect(invalidFields("description"));

        verify(service, never()).create(any());
    }

    @Test
    void create_descriptionOfExactly1000Chars_isAccepted() throws Exception {
        serviceSavesWhatItIsGiven();

        mockMvc.perform(create(body("Main St", "x".repeat(1000), 40.7, -74.0)))
            .andExpect(status().isOk());
    }

    @Test
    void create_missingAndBlankFields_returns400ListingThem() throws Exception {
        mockMvc.perform(create(body("  ", null, null, null)))
            .andExpect(invalidFields("description, lat, lng, location"));

        verify(service, never()).create(any());
    }

    @Test
    void create_coordinatesOutOfRange_returns400() throws Exception {
        mockMvc.perform(create(body("Main St", "two vans", 90.1, -180.1)))
            .andExpect(invalidFields("lat, lng"));

        verify(service, never()).create(any());
    }

    @Test
    void create_tooLongLocation_returns400WithoutEchoingIt() throws Exception {
        mockMvc.perform(create(body("PRIVATE-ADDRESS".repeat(100), "ok", 40.7, -74.0)))
            .andExpect(invalidFields("location"))
            .andExpect(content().string(not(containsString("PRIVATE-ADDRESS"))));

        verify(service, never()).create(any());
    }

    @Test
    void create_malformedJson_returns400WithoutEchoingInput() throws Exception {
        mockMvc.perform(create("{\"location\": \"PRIVATE-ADDRESS\", \"lat\": oops"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Malformed request body"))
            .andExpect(content().string(not(containsString("oops"))))
            .andExpect(content().string(not(containsString("PRIVATE-ADDRESS"))));

        verify(service, never()).create(any());
    }
}
