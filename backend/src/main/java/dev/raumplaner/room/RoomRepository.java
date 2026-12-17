package dev.raumplaner.room;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RoomRepository extends JpaRepository<Room, Long> {

    List<Room> findByActiveTrueOrderByNameAsc();

    List<Room> findAllByOrderByNameAsc();

    /** True if another room (not {@code excludeId}) already uses this name, ignoring case. */
    @Query("select count(r) > 0 from Room r where lower(r.name) = lower(:name) and (:excludeId is null or r.id <> :excludeId)")
    boolean nameTaken(String name, Long excludeId);
}
