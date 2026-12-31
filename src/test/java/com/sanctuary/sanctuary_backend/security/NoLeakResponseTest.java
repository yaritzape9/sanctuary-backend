package com.sanctuary.sanctuary_backend.security;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sanctuary.sanctuary_backend.config.JwtUtil;
import com.sanctuary.sanctuary_backend.config.ReporterHasher;
import com.sanctuary.sanctuary_backend.dto.PanicResult;
import com.sanctuary.sanctuary_backend.exception.DuplicateConfirmationException;
import com.sanctuary.sanctuary_backend.exception.SightingNotFoundException;
import com.sanctuary.sanctuary_backend.exception.UnauthorizedSightingActionException;
import com.sanctuary.sanctuary_backend.model.Contact;
import com.sanctuary.sanctuary_backend.model.Relationship;
import com.sanctuary.sanctuary_backend.model.Sighting;
import com.sanctuary.sanctuary_backend.repository.SightingRepository;
import com.sanctuary.sanctuary_backend.security.EndpointAuthMatrixTest.Route;
import com.sanctuary.sanctuary_backend.service.AuthService;
import com.sanctuary.sanctuary_backend.service.ContactService;
import com.sanctuary.sanctuary_backend.service.PanicService;
import com.sanctuary.sanctuary_backend.service.SightingService;
import com.sanctuary.sanctuary_backend.support.SecuredWebMvcTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.sanctuary.sanctuary_backend.support.ApiRequests.bearer;
import static com.sanctuary.sanctuary_backend.support.ApiRequests.json;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Data policy (roadmap 3.1): no response gives away who someone is. Runs every route in
 * EndpointAuthMatrixTest.MATRIX, so a new route is covered as soon as it's listed there.
 *
 * Allowed on purpose: a user's own contacts (name, phone) on the contacts routes, and userId
 * on the auth routes, which only the Next.js server calls.
 * Coordinates never have more than 3 decimals (about 100 m, roadmap 3.5).
 */
@SecuredWebMvcTest
class NoLeakResponseTest {

    private static final String USER_ID = "caller-id-7f3a9c";
    private static final String REPORTER_ID = "reporter-id-51be02";
    private static final String CONFIRMER_ID = "confirmer-id-c40d18";
    private static final String EMAIL = "maria.lopez@example.com";
    private static final String PHONE = "+12125550111";
    private static final String NAME = "Maria Lopez";
    private static final String PERSONAL_TEXT =
        String.join(" ", "SQL failed for", USER_ID, REPORTER_ID, CONFIRMER_ID, EMAIL, PHONE, NAME);

    private static final List<String> PRIVATE_FIELDS = List.of(
        "\"userId\"", "\"reportedBy\"", "\"confirmations\"", "\"email\"", "\"password\"", "\"googleId\"");

    // A lat or lng with 4 or more decimals, which could point at someone's home
    private static final Pattern EXACT_COORDINATE = Pattern.compile("\"(lat|lng)\":-?\\d+\\.\\d{4,}");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AuthService authService;

    @MockBean
    private ContactService contactService;

    @MockBean
    private PanicService panicService;

    @MockBean
    private SightingService sightingService;

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);

    @BeforeEach
    void startCapture() {
        appender.start();
        root.addAppender(appender);
    }

    @AfterEach
    void stopCapture() {
        root.detachAppender(appender);
        appender.stop();
    }

    static Stream<Route> routes() {
        return EndpointAuthMatrixTest.MATRIX.stream();
    }

    // The contacts controller catches the last three itself, so they need their own runs
    static Stream<Arguments> routesAndErrors() {
        return routes().flatMap(route -> Stream.of(
            Arguments.of(route, new RuntimeException(PERSONAL_TEXT)),
            Arguments.of(route, new IllegalStateException(PERSONAL_TEXT)),
            Arguments.of(route, new SecurityException(PERSONAL_TEXT)),
            Arguments.of(route, new IllegalArgumentException(PERSONAL_TEXT))));
    }

    // ── Successful responses ───────────────────────────────────────────────

    @ParameterizedTest
    @MethodSource("routes")
    void success_hasNoPersonalInfo(Route route) throws Exception {
        when(sightingService.getAll()).thenReturn(List.of(sighting()));
        when(sightingService.create(any())).thenReturn(sighting());
        when(sightingService.confirm(anyString(), anyString())).thenReturn(sighting());
        when(contactService.getContacts(anyString())).thenReturn(List.of(contact()));
        when(contactService.addContact(anyString(), any(), any(), any())).thenReturn(contact());
        when(contactService.updateContact(anyString(), anyString(), any(), any(), any())).thenReturn(contact());
        when(panicService.triggerAlert(anyString(), any(), any())).thenReturn(new PanicResult(1, 0));
        when(panicService.sendAllClear(anyString())).thenReturn(new PanicResult(1, 0));
        Map<String, String> login = Map.of("userId", USER_ID, "token", "jwt");
        when(authService.register(any(), any())).thenReturn(login);
        when(authService.login(any(), any())).thenReturn(login);
        when(authService.oauthSync(any())).thenReturn(login);

        MockHttpServletResponse response = call(route);

        assertThat(response.getStatus()).as("%s status", route).isBetween(200, 299);
        List<String> forbidden = new ArrayList<>(PRIVATE_FIELDS);
        forbidden.addAll(List.of(USER_ID, REPORTER_ID, CONFIRMER_ID, EMAIL, PHONE, NAME));
        if (route.pattern().startsWith("/api/contacts")) {
            forbidden.removeAll(List.of(PHONE, NAME));
        }
        if (route.pattern().startsWith("/api/auth/")) {
            forbidden.removeAll(List.of("\"userId\"", USER_ID));
        }
        assertThat(response.getContentAsString()).as("%s body", route)
            .doesNotContain(forbidden)
            .doesNotContainPattern(EXACT_COORDINATE);
    }

    // ── Errors ─────────────────────────────────────────────────────────────

    @ParameterizedTest
    @MethodSource("routesAndErrors")
    void unexpectedError_leaksNothingToResponseOrLogs(Route route, RuntimeException error) throws Exception {
        when(sightingService.getAll()).thenThrow(error);
        when(sightingService.create(any())).thenThrow(error);
        when(sightingService.confirm(anyString(), anyString())).thenThrow(error);
        doThrow(error).when(sightingService).deleteSighting(anyString(), anyString());
        when(contactService.getContacts(anyString())).thenThrow(error);
        when(contactService.addContact(anyString(), any(), any(), any())).thenThrow(error);
        when(contactService.updateContact(anyString(), anyString(), any(), any(), any())).thenThrow(error);
        doThrow(error).when(contactService).deleteContact(anyString(), anyString());
        when(panicService.triggerAlert(anyString(), any(), any())).thenThrow(error);
        when(panicService.sendAllClear(anyString())).thenThrow(error);
        when(authService.register(any(), any())).thenThrow(error);
        when(authService.login(any(), any())).thenThrow(error);
        when(authService.oauthSync(any())).thenThrow(error);

        MockHttpServletResponse response = call(route);

        // A new route whose service isn't stubbed above fails here
        assertThat(response.getStatus()).as("%s status", route).isGreaterThanOrEqualTo(400);
        assertNoPersonalText(response.getContentAsString());
        for (ILoggingEvent event : appender.list) {
            assertNoPersonalText(event.getFormattedMessage());
            for (IThrowableProxy t = event.getThrowableProxy(); t != null; t = t.getCause()) {
                assertNoPersonalText(String.valueOf(t.getMessage()));
            }
        }
    }

    @Test
    void sightingErrors_keepTheirOwnStatusCodes() throws Exception {
        Route confirm = route(HttpMethod.POST, "/api/sightings/{id}/confirm");
        Route delete = route(HttpMethod.DELETE, "/api/sightings/{id}");

        when(sightingService.confirm(anyString(), anyString()))
            .thenThrow(new DuplicateConfirmationException("Already confirmed"))
            .thenThrow(new SightingNotFoundException("Sighting not found"));
        doThrow(new UnauthorizedSightingActionException("You can only delete sightings you reported"))
            .when(sightingService).deleteSighting(anyString(), anyString());

        assertThat(call(confirm).getStatus()).isEqualTo(409);
        assertThat(call(confirm).getStatus()).isEqualTo(404);
        assertThat(call(delete).getStatus()).isEqualTo(403);
    }

    // ── WebSocket ──────────────────────────────────────────────────────────

    @Test
    void webSocketBroadcasts_haveNoPersonalInfo() throws Exception {
        SightingRepository repo = mock(SightingRepository.class);
        SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));
        ReporterHasher hasher = new ReporterHasher("no-leak-test-reporter-hash-secret-32+");
        Sighting reported = sighting();
        reported.setReportedBy(hasher.hash(REPORTER_ID));
        when(repo.findById("sighting-1")).thenAnswer(inv -> Optional.of(reported));
        SightingService service = new SightingService(repo, messaging, hasher);

        service.create(sighting());
        service.confirm("sighting-1", USER_ID);
        service.deleteSighting("sighting-1", REPORTER_ID);

        ArgumentCaptor<Object> payloads = ArgumentCaptor.forClass(Object.class);
        verify(messaging, times(3)).convertAndSend(anyString(), payloads.capture());
        for (Object payload : payloads.getAllValues()) {
            String json = objectMapper.writeValueAsString(payload);
            assertThat(json).doesNotContain(PRIVATE_FIELDS).doesNotContainPattern(EXACT_COORDINATE);
            assertNoPersonalText(json);
        }
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    private static void assertNoPersonalText(String text) {
        assertThat(text).doesNotContain(USER_ID, REPORTER_ID, CONFIRMER_ID, EMAIL, PHONE, NAME);
    }

    private static Route route(HttpMethod method, String pattern) {
        return routes().filter(r -> r.method().equals(method) && r.pattern().equals(pattern)).findFirst().orElseThrow();
    }

    private MockHttpServletResponse call(Route route) throws Exception {
        MockHttpServletRequestBuilder builder = request(route.method(), route.path())
            .header("Authorization", bearer(jwtUtil, USER_ID));
        if (route.body() != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(route.body());
        }
        return mockMvc.perform(builder).andReturn().getResponse();
    }

    private static Sighting sighting() {
        Sighting s = new Sighting();
        s.setId("sighting-1");
        s.setLocation("Main St");
        s.setDescription("Two vans");
        s.setLat(40.712776);
        s.setLng(-74.005974);
        s.setReportedBy(REPORTER_ID);
        s.setConfirmations(new ArrayList<>(List.of(CONFIRMER_ID)));
        return s;
    }

    private static Contact contact() {
        Contact c = new Contact();
        c.setId("contact-1");
        c.setUserId(USER_ID);
        c.setName(NAME);
        c.setPhone(PHONE);
        c.setRelationship(Relationship.SIBLING);
        return c;
    }
}
