package com.sanctuary.sanctuary_backend.model;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Entity
@Table(name = "sightings")
public class Sighting {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String location;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false)
    private Double lat;

    @Column(nullable = false)
    private Double lng;

    @Column(nullable = false)
    private String status = "pending";

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // HMACs of the confirmers' user IDs (ReporterHasher), never raw IDs
    @ElementCollection
    @CollectionTable(name = "sighting_confirmations", joinColumns = @JoinColumn(name = "sighting_id"))
    @Column(name = "user_id")
    private List<String> confirmations = new ArrayList<>();

    // HMAC of the reporter's user ID (ReporterHasher), never the raw ID
    @Column(nullable = false)
    private String reportedBy;
    
    @Column(nullable = false)
    private Boolean removed = false;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}