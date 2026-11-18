package com.werkhaus.velvet.identity.service;

import java.util.Locale;

final class Emails {

    private Emails() {
    }

    /** Emails are case-insensitive identifiers: stored and compared trimmed and lower-case. */
    static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
