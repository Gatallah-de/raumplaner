package dev.raumplaner.booking;

public enum BookingScope {
    /** Active bookings that have not ended yet. */
    UPCOMING,
    /** Ended or cancelled bookings (newest first, at most 100). */
    PAST
}
