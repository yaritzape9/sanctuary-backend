package com.sanctuary.sanctuary_backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sanctuary.sanctuary_backend.config.ReporterHasher;
import com.sanctuary.sanctuary_backend.model.Sighting;
import com.sanctuary.sanctuary_backend.repository.SightingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.mockito.ArgumentCaptor;
import com.sanctuary.sanctuary_backend.dto.SightingResponse;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SightingServiceTest {

    @Mock
    private SightingRepository repo;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private final ReporterHasher hasher = new ReporterHasher("sighting-service-test-secret-32-chars-min");

    private SightingService service;

    private Sighting sighting;

    @BeforeEach
    void setUp() {
        service = new SightingService(repo, messagingTemplate, hasher);
        sighting = new Sighting();
        sighting.setId("sighting-1");
        sighting.setLocation("Test Location");
        sighting.setDescription("Test description");
        sighting.setLat(37.77);
        sighting.setLng(-122.42);
        sighting.setStatus("pending");
        sighting.setReportedBy(hasher.hash("user-reporter"));
        sighting.setConfirmations(new ArrayList<>());
    }

    @Test
    void getAll_returnsAllSightingsFromRepo() {
        when(repo.findByRemovedFalse()).thenReturn(List.of(sighting));

        List<Sighting> result = service.getAll();

        assertEquals(1, result.size());
        assertEquals("sighting-1", result.get(0).getId());
        verify(repo, times(1)).findByRemovedFalse();
    }

    @Test
    void create_setsStatusToPendingRegardlessOfInput() {
        sighting.setStatus("confirmed"); // simulate bad/malicious input
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        Sighting result = service.create(sighting);

        assertEquals("pending", result.getStatus());
        verify(repo, times(1)).save(sighting);
    }

    @Test
    void create_broadcastsToCreateTopic() {
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        service.create(sighting);

        verify(messagingTemplate, times(1))
            .convertAndSend(eq("/topic/sightings/create"), any(SightingResponse.class));
    }

    @Test
    void create_insideATransaction_broadcastsOnlyAfterCommit() {
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.create(sighting);
            verifyNoInteractions(messagingTemplate);

            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            verify(messagingTemplate).convertAndSend(eq("/topic/sightings/create"), any(SightingResponse.class));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void confirm_broadcastsToConfirmTopic() {
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        service.confirm("sighting-1", "user-1");

        verify(messagingTemplate, times(1))
            .convertAndSend(eq("/topic/sightings/confirm"), any(SightingResponse.class));
    }

    @Test
    void deleteSighting_broadcastsToDeleteTopic() {
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deleteSighting("sighting-1", "user-reporter");

        verify(messagingTemplate, times(1))
            .convertAndSend(eq("/topic/sightings/delete"), any(SightingResponse.class));
    }
    @Test
    void confirm_broadcastPayloadDoesNotIdentifyReporterOrConfirmers() throws Exception {
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        service.confirm("sighting-1", "user-confirmer");

        // WebSocket subscribers get whatever Jackson makes of this object
        ArgumentCaptor<SightingResponse> captor = ArgumentCaptor.forClass(SightingResponse.class);
        verify(messagingTemplate).convertAndSend(eq("/topic/sightings/confirm"), captor.capture());
        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(captor.getValue());

        assertFalse(json.contains("user-reporter"), json);
        assertFalse(json.contains("user-confirmer"), json);
    }

    @Test
    void confirm_throwsWhenSightingNotFound() {
        when(repo.findById("missing-id")).thenReturn(Optional.empty());

        RuntimeException ex = assertThrows(RuntimeException.class,
            () -> service.confirm("missing-id", "user-1"));

        assertEquals("Sighting not found", ex.getMessage());
        verify(repo, never()).save(any());
    }

    @Test
    void confirm_throwsOnDuplicateConfirmationFromSameUser() {
        sighting.getConfirmations().add(hasher.hash("user-1"));
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));

        RuntimeException ex = assertThrows(RuntimeException.class,
            () -> service.confirm("sighting-1", "user-1"));

        assertEquals("Already confirmed", ex.getMessage());
        verify(repo, never()).save(any());
    }

    @Test
    void confirm_addsUserAndStaysPendingBelowThreshold() {
        // 8 existing confirmations -> this will be the 9th, still below threshold of 10
        for (int i = 0; i < 8; i++) {
            sighting.getConfirmations().add(hasher.hash("user-" + i));
        }
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        Sighting result = service.confirm("sighting-1", "user-9th");

        assertEquals(9, result.getConfirmations().size());
        assertEquals("pending", result.getStatus());
    }

    @Test
    void confirm_flipsToConfirmedExactlyAtThreshold() {
        // 9 existing confirmations -> this will be the 10th, hitting the threshold
        for (int i = 0; i < 9; i++) {
            sighting.getConfirmations().add(hasher.hash("user-" + i));
        }
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        Sighting result = service.confirm("sighting-1", "user-10th");

        assertEquals(10, result.getConfirmations().size());
        assertEquals("confirmed", result.getStatus());
    }

    @Test
    void confirm_staysConfirmedWhenAlreadyPastThreshold() {
        // 10 existing confirmations, already flipped to confirmed
        for (int i = 0; i < 10; i++) {
            sighting.getConfirmations().add(hasher.hash("user-" + i));
        }
        sighting.setStatus("confirmed");
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        Sighting result = service.confirm("sighting-1", "user-11th");

        assertEquals(11, result.getConfirmations().size());
        assertEquals("confirmed", result.getStatus());
    }

    @Test
    void deleteSighting_ownerDeletesOwnSighting_setsRemovedTrue() {
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deleteSighting("sighting-1", "user-reporter");

        assertTrue(sighting.getRemoved());
        verify(repo, times(1)).save(sighting);
    }

    @Test
    void deleteSighting_nonOwnerAttemptsDelete_throwsUnauthorized() {
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));

        RuntimeException ex = assertThrows(RuntimeException.class,
            () -> service.deleteSighting("sighting-1", "user-not-the-reporter"));

        assertEquals("You can only delete sightings you reported", ex.getMessage());
        verify(repo, never()).save(any());
    }

    @Test
    void deleteSighting_sightingDoesNotExist_throwsSightingNotFound() {
        when(repo.findById("missing-id")).thenReturn(Optional.empty());

        RuntimeException ex = assertThrows(RuntimeException.class,
            () -> service.deleteSighting("missing-id", "user-reporter"));

        assertEquals("Sighting not found", ex.getMessage());
        verify(repo, never()).save(any());
    }

    // ── Roadmap 3.2: only HMACs of user IDs are stored ─────────────────────

    @Test
    void create_storesTheReporterHashNeverTheRawId() {
        sighting.setReportedBy("raw-reporter-id");
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        service.create(sighting);

        ArgumentCaptor<Sighting> captor = ArgumentCaptor.forClass(Sighting.class);
        verify(repo).save(captor.capture());
        assertEquals(hasher.hash("raw-reporter-id"), captor.getValue().getReportedBy());
    }

    @Test
    void create_storesRoundedCoordinatesNeverTheExactPoint() {
        sighting.setLat(37.774929);
        sighting.setLng(-122.419416);
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        service.create(sighting);

        ArgumentCaptor<Sighting> captor = ArgumentCaptor.forClass(Sighting.class);
        verify(repo).save(captor.capture());
        assertEquals(37.775, captor.getValue().getLat());
        assertEquals(-122.419, captor.getValue().getLng());
    }

    @Test
    void confirm_storesTheConfirmerHashNeverTheRawId() {
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        Sighting result = service.confirm("sighting-1", "raw-confirmer-id");

        assertEquals(List.of(hasher.hash("raw-confirmer-id")), result.getConfirmations());
        assertFalse(result.getConfirmations().contains("raw-confirmer-id"));
    }

    @Test
    void confirm_samePersonTwice_secondIsRejected() {
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));
        when(repo.save(any(Sighting.class))).thenAnswer(inv -> inv.getArgument(0));

        service.confirm("sighting-1", "user-twice");

        assertThrows(RuntimeException.class, () -> service.confirm("sighting-1", "user-twice"));
        assertEquals(1, sighting.getConfirmations().size());
    }

    @Test
    void deleteSighting_rowHoldingARawId_isNotOwnedByAnyone() {
        // Rows saved before 3.2 hold the raw ID; matching it would mean the hash wasn't applied
        sighting.setReportedBy("user-reporter");
        when(repo.findById("sighting-1")).thenReturn(Optional.of(sighting));

        assertThrows(RuntimeException.class, () -> service.deleteSighting("sighting-1", "user-reporter"));
        verify(repo, never()).save(any());
    }
}
