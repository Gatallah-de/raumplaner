package dev.raumplaner.user;

import java.util.Locale;

public final class Emails {

    private Emails() {}

    /** Trims and lower-cases an e-mail address so lookups and uniqueness are case-insensitive. */
    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
