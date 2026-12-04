package com.sanctuary.sanctuary_backend.service;

import com.twilio.rest.api.v2010.account.Message;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class TwilioSmsHistory implements SmsHistory {

    /**
     * Twilio SDK 10.1 can't filter by "created before", so this pages through the
     * account (the SDK fetches each next page) and checks the date here. After the
     * first run Twilio only ever holds about a week of messages, so the list stays small.
     * Covers incoming texts too, e.g. a contact replying to the Sanctuary number.
     * Uses dateCreated, not dateSent: dateSent is empty when a message failed before
     * sending, and that message still holds the number and location.
     */
    @Override
    public List<String> idsCreatedBefore(Instant cutoff) {
        List<String> ids = new ArrayList<>();
        for (Message message : Message.reader().setPageSize(1000).read()) {
            if (message.getDateCreated() != null && message.getDateCreated().toInstant().isBefore(cutoff)) {
                ids.add(message.getSid());
            }
        }
        return ids;
    }

    @Override
    public void delete(String messageId) {
        Message.deleter(messageId).delete();
    }
}
