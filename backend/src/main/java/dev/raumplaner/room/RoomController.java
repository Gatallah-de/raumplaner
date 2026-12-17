package dev.raumplaner.room;

import dev.raumplaner.auth.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Read access to rooms and equipment for every logged-in user. */
@RestController
class RoomController {

    private final RoomService roomService;

    RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    /** Active rooms, optionally filtered; see {@link RoomSearchQuery}. */
    @GetMapping("/api/rooms")
    List<RoomResponse> search(@Valid RoomSearchQuery query) {
        return roomService.search(query);
    }

    @GetMapping("/api/rooms/{id}")
    RoomResponse get(@PathVariable long id, @AuthenticationPrincipal AuthUser user) {
        return roomService.get(id, user.isAdmin());
    }

    @GetMapping("/api/equipment")
    List<EquipmentResponse> equipment() {
        return roomService.listEquipment();
    }
}
