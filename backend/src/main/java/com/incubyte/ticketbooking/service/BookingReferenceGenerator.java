package com.incubyte.ticketbooking.service;

import org.springframework.stereotype.Component;

import java.util.UUID;

// Makes references like "BK-7F3A9C21D4". Kept in its own class so tests can replace it.
@Component
public class BookingReferenceGenerator {

    public String generate() {
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        return "BK-" + random;
    }
}
