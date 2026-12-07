package com.sanctuary.sanctuary_backend.dto;

import com.sanctuary.sanctuary_backend.model.Contact;
import com.sanctuary.sanctuary_backend.model.Relationship;

// The only contact fields that leave the backend. userId is excluded on purpose:
// the browser never needs the account's internal ID.
public record ContactResponse(String id, String name, String phone, Relationship relationship) {

    public static ContactResponse from(Contact c) {
        return new ContactResponse(c.getId(), c.getName(), c.getPhone(), c.getRelationship());
    }
}
