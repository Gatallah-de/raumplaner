package dev.raumplaner.booking;

import dev.raumplaner.auth.AuthUser;
import dev.raumplaner.common.error.ApiException;
import dev.raumplaner.common.error.ApiFieldError;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bookings")
class BookingController {

    private final BookingService bookingService;

    BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    ResponseEntity<BookingResponse> create(
            @Valid @RequestBody CreateBookingRequest request, @AuthenticationPrincipal AuthUser user) {
        BookingResponse booking = bookingService.create(request, user);
        return ResponseEntity.created(URI.create("/api/bookings/" + booking.id())).body(booking);
    }

    @GetMapping("/mine")
    List<BookingResponse> mine(
            @RequestParam(defaultValue = "upcoming") String scope, @AuthenticationPrincipal AuthUser user) {
        return bookingService.mine(user, parseScope(scope));
    }

    /** Cancels the booking (it is kept as history with status CANCELLED). */
    @DeleteMapping("/{id}")
    ResponseEntity<Void> cancel(@PathVariable long id, @AuthenticationPrincipal AuthUser user) {
        bookingService.cancel(id, user);
        return ResponseEntity.noContent().build();
    }

    private static BookingScope parseScope(String scope) {
        try {
            return BookingScope.valueOf(scope.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.validation(List.of(new ApiFieldError("scope", "must be 'upcoming' or 'past'")));
        }
    }
}
