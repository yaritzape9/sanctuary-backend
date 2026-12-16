package com.sanctuary.sanctuary_backend.repository;

import com.sanctuary.sanctuary_backend.config.EncryptedStringConverter;
import com.sanctuary.sanctuary_backend.model.Contact;
import com.sanctuary.sanctuary_backend.model.Relationship;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import jakarta.persistence.EntityManager;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Data policy: emergency contacts' names and phones are encrypted at rest (roadmap 3.3).
 * Saves through JPA on the real Postgres, then reads the raw columns with plain SQL, the
 * way anyone holding a database dump would. Each test rolls back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(EncryptedStringConverter.class)
// Test-only key: base64 of "contact-db-test-key-of-32-bytes!"
@TestPropertySource(properties =
    "sanctuary.contact-encryption-key=Y29udGFjdC1kYi10ZXN0LWtleS1vZi0zMi1ieXRlcyE=")
class ContactEncryptionDbTest {

    private static final String NAME = "Maria Lopez";
    private static final String PHONE = "+12125550111";

    @Autowired private ContactRepository repo;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager em;

    private Contact save(String name) {
        Contact contact = new Contact();
        contact.setUserId("user-7f3a9c");
        contact.setName(name);
        contact.setPhone(PHONE);
        contact.setRelationship(Relationship.PARENT);
        Contact saved = repo.saveAndFlush(contact);
        em.clear(); // so the next load reads the database, not JPA's cache
        return saved;
    }

    @Test
    void rawColumns_holdNoNameOrPhone() {
        Contact saved = save(NAME);

        Map<String, Object> row = jdbc.queryForMap(
            "SELECT name, phone FROM contacts WHERE id = ?", saved.getId());
        String rawName = (String) row.get("name");
        String rawPhone = (String) row.get("phone");

        assertThat(rawName).startsWith("v1:").doesNotContain("Maria").doesNotContain("Lopez");
        assertThat(rawPhone).startsWith("v1:").doesNotContain("2125550111").doesNotContain("5550111");
    }

    @Test
    void loadingThroughJpa_returnsTheOriginals() {
        Contact saved = save(NAME);

        Contact loaded = repo.findById(saved.getId()).orElseThrow();

        assertThat(loaded.getName()).isEqualTo(NAME);
        assertThat(loaded.getPhone()).isEqualTo(PHONE);
    }

    @Test
    void longestNameInA3ByteScript_fitsTheColumn() {
        String name = "妈".repeat(100); // ContactRequest allows up to 100 characters

        Contact saved = save(name);

        assertThat(repo.findById(saved.getId()).orElseThrow().getName()).isEqualTo(name);
    }
}
