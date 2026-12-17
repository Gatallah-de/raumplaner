package dev.raumplaner.booking;

import dev.raumplaner.auth.AuthUser;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class WeekViewController {

    private final WeekViewService weekViewService;

    WeekViewController(WeekViewService weekViewService) {
        this.weekViewService = weekViewService;
    }

    /** {@code start} may be any day; the result is the Monday-to-Sunday week containing it. */
    @GetMapping("/api/rooms/{id}/week")
    WeekViewResponse week(
            @PathVariable long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @AuthenticationPrincipal AuthUser user) {
        return weekViewService.week(id, start, user);
    }
}
