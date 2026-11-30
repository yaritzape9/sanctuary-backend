package com.sanctuary.sanctuary_backend.logging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.sanctuary.sanctuary_backend.config.GoogleTokenVerifier;
import com.sanctuary.sanctuary_backend.config.JwtUtil;
import com.sanctuary.sanctuary_backend.exception.InvalidCredentialsException;
import com.sanctuary.sanctuary_backend.model.Contact;
import com.sanctuary.sanctuary_backend.model.Relationship;
import com.sanctuary.sanctuary_backend.model.User;
import com.sanctuary.sanctuary_backend.repository.ContactRepository;
import com.sanctuary.sanctuary_backend.repository.UserRepository;
import com.sanctuary.sanctuary_backend.service.AuthService;
import com.sanctuary.sanctuary_backend.service.ContactService;
import com.sanctuary.sanctuary_backend.service.PanicService;
import com.sanctuary.sanctuary_backend.service.SmsSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Data policy: logs hold no personal info (roadmap 3.7). Captures every raw log event
 * (before logback.xml masks anything) while the panic, contact and auth flows run, and
 * fails if an email, a phone number or a user ID was handed to the logger. The masking
 * in logback.xml is only a backup; this test keeps the code itself clean.
 */
class NoPiiInLogsTest {

    private static final String USER_ID = "user-7f3a9c";
    private static final String EMAIL = "maria.lopez@example.com";
    private static final String PHONE = "+12125550111";
    private static final String CONTACT_ID = "contact-1";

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

    @Test
    void panicAndAllClear_whenTwilioErrorQuotesThePhone_logNoPhoneOrUserId() {
        ContactService contactService = mock(ContactService.class);
        SmsSender smsSender = mock(SmsSender.class);
        when(contactService.getContacts(USER_ID)).thenReturn(List.of(contact()));
        // Twilio's real error text includes the number it tried
        doThrow(new RuntimeException("The 'To' number " + PHONE + " is not a valid phone number"))
            .when(smsSender).send(anyString(), anyString());
        PanicService panicService = new PanicService(contactService, smsSender);

        panicService.triggerAlert(USER_ID, 40.7128, -74.0060);
        panicService.sendAllClear(USER_ID);

        assertSomethingWasLogged();
        assertNoPersonalInfoLogged();
    }

    @Test
    void contactAddUpdateDelete_logOnlyTheContactId() {
        ContactRepository repo = mock(ContactRepository.class);
        when(repo.countByUserId(USER_ID)).thenReturn(0L);
        when(repo.save(any(Contact.class))).thenAnswer(inv -> {
            Contact c = inv.getArgument(0);
            c.setId(CONTACT_ID);
            return c;
        });
        when(repo.findById(CONTACT_ID)).thenReturn(Optional.of(contact()));
        ContactService contactService = new ContactService(repo);

        contactService.addContact(USER_ID, "Maria Lopez", PHONE, Relationship.SIBLING);
        contactService.updateContact(CONTACT_ID, USER_ID, "Maria Lopez", PHONE, Relationship.SIBLING);
        contactService.deleteContact(CONTACT_ID, USER_ID);

        assertThat(messages()).containsExactly(
            "Contact added: " + CONTACT_ID,
            "Contact " + CONTACT_ID + " updated",
            "Contact " + CONTACT_ID + " deleted");
        assertNoPersonalInfoLogged();
    }

    @Test
    void registerAndFailedLogins_logNoEmail() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtUtil jwtUtil = mock(JwtUtil.class);
        AuthService authService = new AuthService(users, encoder, jwtUtil, mock(GoogleTokenVerifier.class));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(USER_ID);
            return u;
        });
        when(encoder.encode(anyString())).thenReturn("hash");
        when(jwtUtil.generateToken(any(), any())).thenReturn("jwt");

        authService.register(EMAIL, "correct horse battery");
        assertThrows(InvalidCredentialsException.class, () -> authService.login(EMAIL, "wrong password!"));

        assertNoPersonalInfoLogged();
    }

    private Contact contact() {
        Contact c = new Contact();
        c.setId(CONTACT_ID);
        c.setUserId(USER_ID);
        c.setName("Maria Lopez");
        c.setPhone(PHONE);
        c.setRelationship(Relationship.SIBLING);
        return c;
    }

    private List<String> messages() {
        return appender.list.stream()
            .filter(e -> e.getLoggerName().startsWith("com.sanctuary"))
            .map(ILoggingEvent::getFormattedMessage)
            .toList();
    }

    private void assertSomethingWasLogged() {
        assertThat(messages()).isNotEmpty();
    }

    private void assertNoPersonalInfoLogged() {
        for (ILoggingEvent event : appender.list) {
            StringBuilder text = new StringBuilder(event.getFormattedMessage());
            for (IThrowableProxy t = event.getThrowableProxy(); t != null; t = t.getCause()) {
                text.append('\n').append(t.getMessage());
            }
            assertThat(text.toString())
                .as("log event from %s", event.getLoggerName())
                .doesNotContain(EMAIL)
                .doesNotContain(PHONE)
                .doesNotContain(PHONE.substring(2))
                .doesNotContain(USER_ID)
                .doesNotContain("Maria Lopez");
        }
    }
}
