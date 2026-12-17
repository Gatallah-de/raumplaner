package dev.raumplaner.room;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Finds the ids of matching rooms in one SQL query. Only the filters that are set become part of
 * the query. The "free" filter reads the bookings table directly and uses the same overlap
 * operator as the EXCLUDE constraint, so search and booking agree on what counts as a conflict.
 */
@Repository
class RoomSearch {

    private final NamedParameterJdbcTemplate jdbc;

    RoomSearch(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** {@code freeFrom}/{@code freeTo} are both null or both set. */
    List<Long> findIds(Integer minCapacity, RoomType type, List<String> equipmentCodes, Instant freeFrom, Instant freeTo) {
        StringBuilder sql = new StringBuilder("SELECT r.id FROM rooms r WHERE r.active");
        MapSqlParameterSource params = new MapSqlParameterSource();
        List<String> conditions = new ArrayList<>();

        if (minCapacity != null) {
            conditions.add("r.capacity >= :minCapacity");
            params.addValue("minCapacity", minCapacity);
        }
        if (type != null) {
            conditions.add("r.type = :type");
            params.addValue("type", type.name());
        }
        if (!equipmentCodes.isEmpty()) {
            conditions.add("""
                    r.id IN (SELECT re.room_id FROM room_equipment re
                             JOIN equipment e ON e.id = re.equipment_id
                             WHERE e.code IN (:codes)
                             GROUP BY re.room_id
                             HAVING count(*) = :codeCount)""");
            params.addValue("codes", equipmentCodes).addValue("codeCount", equipmentCodes.size());
        }
        if (freeFrom != null) {
            conditions.add("""
                    NOT EXISTS (SELECT 1 FROM bookings b
                                WHERE b.room_id = r.id AND b.status = 'ACTIVE'
                                  AND b.period && tstzrange(:freeFrom, :freeTo, '[)'))""");
            params.addValue("freeFrom", Timestamp.from(freeFrom)).addValue("freeTo", Timestamp.from(freeTo));
        }
        for (String condition : conditions) {
            sql.append(" AND ").append(condition);
        }
        return jdbc.queryForList(sql.toString(), params, Long.class);
    }
}
