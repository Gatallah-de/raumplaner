package dev.raumplaner.booking;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    @Query("""
            select count(b) from Booking b
            where b.user.id = :userId and b.status = dev.raumplaner.booking.BookingStatus.ACTIVE
              and b.startAt >= :from and b.startAt < :to
            """)
    long countActiveStartingBetween(Long userId, Instant from, Instant to);

    /** Active bookings that have not ended yet, soonest first. */
    @Query("""
            select b from Booking b join fetch b.room
            where b.user.id = :userId and b.status = dev.raumplaner.booking.BookingStatus.ACTIVE
              and b.endAt > :now
            order by b.startAt
            """)
    List<Booking> findUpcoming(Long userId, Instant now);

    /** Ended or cancelled bookings, newest first. */
    @Query("""
            select b from Booking b join fetch b.room
            where b.user.id = :userId
              and (b.endAt <= :now or b.status = dev.raumplaner.booking.BookingStatus.CANCELLED)
            order by b.startAt desc
            """)
    List<Booking> findPast(Long userId, Instant now, Limit limit);

    /** Active bookings of a room that overlap [from, to), in time order. */
    @Query("""
            select b from Booking b join fetch b.user
            where b.room.id = :roomId and b.status = dev.raumplaner.booking.BookingStatus.ACTIVE
              and b.startAt < :to and b.endAt > :from
            order by b.startAt
            """)
    List<Booking> findActiveInRoomBetween(Long roomId, Instant from, Instant to);

    /**
     * Serializes booking creation per user for the rest of the transaction, so parallel requests
     * cannot all pass the weekly-limit check before any of them is saved.
     */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(:userId)) AS locked", nativeQuery = true)
    int lockUserForBooking(long userId);
}
