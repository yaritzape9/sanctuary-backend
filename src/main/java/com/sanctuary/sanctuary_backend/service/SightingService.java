package com.sanctuary.sanctuary_backend.service;

import com.sanctuary.sanctuary_backend.config.ReporterHasher;
import com.sanctuary.sanctuary_backend.model.Sighting;
import com.sanctuary.sanctuary_backend.repository.SightingRepository;
import com.sanctuary.sanctuary_backend.exception.SightingNotFoundException;
import com.sanctuary.sanctuary_backend.exception.DuplicateConfirmationException;
import com.sanctuary.sanctuary_backend.exception.UnauthorizedSightingActionException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.sanctuary.sanctuary_backend.dto.SightingResponse;
import com.sanctuary.sanctuary_backend.util.Coordinates;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SightingService {

    private final SightingRepository repo;
    private final SimpMessagingTemplate messagingTemplate;
    // Raw user IDs stop here: sightings store only their HMAC (roadmap 3.2)
    private final ReporterHasher hasher;

    // Threshold is intentionally not exposed to the frontend
    private static final int CONFIRM_THRESHOLD = 10;

    public List<Sighting> getAll() {
        return repo.findByRemovedFalse();
    }

    public Sighting create(Sighting sighting) {
        sighting.setStatus("pending");
        sighting.setReportedBy(hasher.hash(sighting.getReportedBy()));
        // The exact point is never stored: it could be the reporter's home
        sighting.setLat(Coordinates.round(sighting.getLat()));
        sighting.setLng(Coordinates.round(sighting.getLng()));
        // createdAt is set automatically via @PrePersist in the model
        Sighting saved = repo.save(sighting);
        broadcastAfterCommit("/topic/sightings/create", SightingResponse.from(saved));
        return saved;
    }

    public Sighting confirm(String id, String userId) {
        Sighting s = repo.findById(id)
            .orElseThrow(() -> new SightingNotFoundException("Sighting not found"));

        String confirmer = hasher.hash(userId);
        if (s.getConfirmations().contains(confirmer)) {
            throw new DuplicateConfirmationException("Already confirmed");
        }

        s.getConfirmations().add(confirmer);

        // Flip to confirmed at threshold — number stays backend-only
        if (s.getConfirmations().size() >= CONFIRM_THRESHOLD) {
            s.setStatus("confirmed");
        }

        Sighting saved = repo.save(s);
        broadcastAfterCommit("/topic/sightings/confirm", SightingResponse.from(saved)); 
        return saved;
    }

    public void deleteSighting(String id, String userId) {
        Sighting s = repo.findById(id)
            .orElseThrow(() -> new SightingNotFoundException("Sighting not found"));

        if (!s.getReportedBy().equals(hasher.hash(userId))) {
            throw new UnauthorizedSightingActionException("You can only delete sightings you reported");
        }

        s.setRemoved(true);
        Sighting saved = repo.save(s);
        broadcastAfterCommit("/topic/sightings/delete", SightingResponse.from(saved));
    }

    private void broadcastAfterCommit(String topic, SightingResponse response) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                messagingTemplate.convertAndSend(topic, response);
            }
        });
    } else {
        messagingTemplate.convertAndSend(topic, response);
    }
}
}