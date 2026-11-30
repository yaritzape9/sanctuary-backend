package com.sanctuary.sanctuary_backend.service;

import com.sanctuary.sanctuary_backend.model.Contact;
import com.sanctuary.sanctuary_backend.model.Relationship;
import com.sanctuary.sanctuary_backend.repository.ContactRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ContactService {

    private final ContactRepository repo;
    private static final int MAX_CONTACTS = 5;

    public List<Contact> getContacts(String userId) {
        return repo.findByUserId(userId);
    }

    public Contact addContact(String userId, String name, String phone, Relationship relationship) {
        if (repo.countByUserId(userId) >= MAX_CONTACTS) {
            throw new IllegalStateException("Maximum of 5 emergency contacts allowed");
        }
        Contact contact = new Contact();
        contact.setUserId(userId);
        contact.setName(name);
        contact.setPhone(phone);
        contact.setRelationship(relationship);
        Contact saved = repo.save(contact);
        // Contact ID only: no user ID, name or phone in logs (roadmap 3.7)
        log.info("Contact added: {}", saved.getId());
        return saved;
    }

    public Contact updateContact(String contactId, String userId, String name, String phone, Relationship relationship) {
        Contact contact = repo.findById(contactId)
            .orElseThrow(() -> new IllegalArgumentException("Contact not found"));
        if (!contact.getUserId().equals(userId)) {
            throw new SecurityException("Contact does not belong to this user");
        }
        contact.setName(name);
        contact.setPhone(phone);
        contact.setRelationship(relationship);
        Contact updated = repo.save(contact);
        log.info("Contact {} updated", contactId);
        return updated;
    }


    public void deleteContact(String contactId, String userId) {
        Contact contact = repo.findById(contactId)
            .orElseThrow(() -> new IllegalArgumentException("Contact not found"));
        if (!contact.getUserId().equals(userId)) {
            throw new SecurityException("Contact does not belong to this user");
        }
        repo.delete(contact);
        log.info("Contact {} deleted", contactId);
    }
}
