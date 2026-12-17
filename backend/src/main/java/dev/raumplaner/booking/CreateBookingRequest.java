package dev.raumplaner.booking;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/**
 * Times must carry an offset (e.g. {@code 2027-03-01T10:00:00+01:00} or {@code ...Z}), so there is
 * no guessing about time zones. Attendees include the person booking; defaults to 1.
 */
public record CreateBookingRequest(
        @NotNull Long roomId,
        @NotBlank @Size(max = 200) String title,
        @Min(1) @Max(2000) Integer attendees,
        @NotNull OffsetDateTime start,
        @NotNull OffsetDateTime end) {

    public CreateBookingRequest {
        title = title == null ? null : title.trim();
    }

    public int attendeesOrDefault() {
        return attendees == null ? 1 : attendees;
    }
}
