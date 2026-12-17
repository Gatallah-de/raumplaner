package dev.raumplaner.room;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface RoomRepository extends JpaRepository<Room, Long> {

    List<Room> findByActiveTrueOrderByNameAsc();

    List<Room> findAllByOrderByNameAsc();

    /** True if another room (not {@code excludeId}) already uses this name, ignoring case. */
    @Query("select count(r) > 0 from Room r where lower(r.name) = lower(:name) and (:excludeId is null or r.id <> :excludeId)")
    boolean nameTaken(String name, Long excludeId);

    /**
     * Loads the room with a shared row lock ({@code FOR SHARE}) until the transaction ends. Used when
     * booking: many bookings of one room can hold it at once, but a deactivation has to wait.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select r from Room r where r.id = :id")
    Optional<Room> findByIdForShare(long id);

    /** Loads the room with an exclusive row lock; waits for, and blocks, bookings of this room. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Room r where r.id = :id")
    Optional<Room> findByIdForUpdate(long id);

    /** Active bookings of the room that have not ended yet (bookings table, see migration V4). */
    @Query(
            value = "SELECT count(*) FROM bookings WHERE room_id = :roomId AND status = 'ACTIVE' AND end_at > :now",
            nativeQuery = true)
    long countFutureActiveBookings(long roomId, Instant now);
}
