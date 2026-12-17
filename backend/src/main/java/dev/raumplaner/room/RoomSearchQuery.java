package dev.raumplaner.room;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * Query parameters of {@code GET /api/rooms}. All are optional; {@code date}, {@code from} and
 * {@code to} (campus time, e.g. {@code date=2027-03-02&from=10:00&to=11:30}) go together and limit
 * the result to rooms without a booking in that window. {@code equipment=PROJECTOR,WHITEBOARD}
 * means the room must have all of them.
 */
public record RoomSearchQuery(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @DateTimeFormat(pattern = "HH:mm") LocalTime from,
        @DateTimeFormat(pattern = "HH:mm") LocalTime to,
        @Min(1) @Max(2000) Integer minCapacity,
        @Size(max = 20) List<String> equipment,
        RoomType type) {

    public RoomSearchQuery {
        equipment = equipment == null
                ? List.of()
                : equipment.stream().map(String::trim).filter(c -> !c.isEmpty()).distinct().toList();
    }

    public boolean hasTimeWindow() {
        return date != null || from != null || to != null;
    }
}
