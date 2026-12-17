package dev.raumplaner.room;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Room management. Admin-only by URL rule (/api/admin/**) and, as a second guard, by annotation. */
@RestController
@RequestMapping("/api/admin/rooms")
@PreAuthorize("hasRole('ADMIN')")
class AdminRoomController {

    private final RoomService roomService;

    AdminRoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    /** All rooms, including deactivated ones. */
    @GetMapping
    List<RoomResponse> list() {
        return roomService.listAll();
    }

    @PostMapping
    ResponseEntity<RoomResponse> create(@Valid @RequestBody RoomRequest request) {
        RoomResponse room = roomService.create(request);
        return ResponseEntity.created(URI.create("/api/rooms/" + room.id())).body(room);
    }

    @PutMapping("/{id}")
    RoomResponse update(@PathVariable long id, @Valid @RequestBody RoomRequest request) {
        return roomService.update(id, request);
    }

    /** Deactivates the room (soft delete). */
    @DeleteMapping("/{id}")
    ResponseEntity<Void> deactivate(@PathVariable long id) {
        roomService.deactivate(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/reactivate")
    RoomResponse reactivate(@PathVariable long id) {
        return roomService.reactivate(id);
    }
}
