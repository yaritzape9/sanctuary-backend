package com.sanctuary.sanctuary_backend.controller;

import com.sanctuary.sanctuary_backend.dto.ContactRequest;
import com.sanctuary.sanctuary_backend.dto.ContactResponse;
import com.sanctuary.sanctuary_backend.model.Contact;
import com.sanctuary.sanctuary_backend.service.ContactService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/contacts")
@RequiredArgsConstructor
public class ContactController {

    // Fixed text, never e.getMessage(): libraries throw these exception types too,
    // and their text can hold personal info
    private static final String MAX_CONTACTS_MESSAGE = "Maximum of 5 emergency contacts allowed";
    private static final String NOT_YOURS_MESSAGE = "Contact does not belong to this user";

    private final ContactService contactService;

    // userId always comes from the validated JWT, never from the path, body or query
    @GetMapping
    public ResponseEntity<List<ContactResponse>> getContacts(Authentication authentication) {
        return ResponseEntity.ok(contactService.getContacts(authentication.getName()).stream()
            .map(ContactResponse::from)
            .toList());
    }

    @PostMapping
    public ResponseEntity<?> addContact(
            @Valid @RequestBody ContactRequest request,
            Authentication authentication) {
        try {
            Contact saved = contactService.addContact(
                authentication.getName(),
                request.name(),
                request.phone(),
                request.relationship()
            );
            return ResponseEntity.ok(ContactResponse.from(saved));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(MAX_CONTACTS_MESSAGE);
        }
    }

    @PutMapping("/{contactId}")
    public ResponseEntity<?> updateContact(
            @PathVariable String contactId,
            @Valid @RequestBody ContactRequest request,
            Authentication authentication) {
        try {
            Contact updated = contactService.updateContact(
                contactId,
                authentication.getName(),
                request.name(),
                request.phone(),
                request.relationship()
            );
            return ResponseEntity.ok(ContactResponse.from(updated));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(NOT_YOURS_MESSAGE);
        }
    }

    @DeleteMapping("/{contactId}")
    public ResponseEntity<?> deleteContact(
            @PathVariable String contactId,
            Authentication authentication) {
        try {
            contactService.deleteContact(contactId, authentication.getName());
            return ResponseEntity.ok("Contact deleted");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(NOT_YOURS_MESSAGE);
        }
    }
}
