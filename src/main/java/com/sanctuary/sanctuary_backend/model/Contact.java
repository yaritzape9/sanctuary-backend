package com.sanctuary.sanctuary_backend.model;

import com.sanctuary.sanctuary_backend.config.EncryptedStringConverter;
import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "contacts")
public class Contact {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String userId;

    // Encrypted at rest (roadmap 3.3). 512, not 255: a 100-character name in a 3-byte
    // script encrypts to about 430 characters
    @Convert(converter = EncryptedStringConverter.class)
    @Column(nullable = false, length = 512)
    private String name;

    // Encrypted at rest (roadmap 3.3)
    @Convert(converter = EncryptedStringConverter.class)
    @Column(nullable = false)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Relationship relationship;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }
}
