package dev.raumplaner.room;

import dev.raumplaner.common.error.ApiException;
import dev.raumplaner.common.config.RaumplanerProperties;
import dev.raumplaner.common.error.ApiFieldError;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomService {

    private final RoomRepository rooms;
    private final EquipmentRepository equipment;
    private final RoomSearch search;
    private final Clock clock;
    private final ZoneId campusZone;

    public RoomService(
            RoomRepository rooms,
            EquipmentRepository equipment,
            RoomSearch search,
            Clock clock,
            RaumplanerProperties properties) {
        this.rooms = rooms;
        this.equipment = equipment;
        this.search = search;
        this.clock = clock;
        this.campusZone = properties.campusZone();
    }

    /** Active rooms matching all given filters, ordered by name. */
    @Transactional(readOnly = true)
    public List<RoomResponse> search(RoomSearchQuery query) {
        List<ApiFieldError> errors = new ArrayList<>();
        Instant freeFrom = null;
        Instant freeTo = null;
        if (query.hasTimeWindow()) {
            if (query.date() == null) {
                errors.add(new ApiFieldError("date", "is required when searching by time"));
            }
            if (query.from() == null) {
                errors.add(new ApiFieldError("from", "is required when searching by time"));
            }
            if (query.to() == null) {
                errors.add(new ApiFieldError("to", "is required when searching by time"));
            }
            if (query.from() != null && query.to() != null && !query.to().isAfter(query.from())) {
                errors.add(new ApiFieldError("to", "must be after from"));
            }
            if (errors.isEmpty()) {
                freeFrom = query.date().atTime(query.from()).atZone(campusZone).toInstant();
                freeTo = query.date().atTime(query.to()).atZone(campusZone).toInstant();
            }
        }
        List<String> known = equipment.findByCodeIn(query.equipment()).stream().map(Equipment::getCode).toList();
        for (String code : query.equipment()) {
            if (!known.contains(code)) {
                errors.add(new ApiFieldError("equipment", "unknown equipment code '" + code + "'"));
            }
        }
        if (!errors.isEmpty()) {
            throw ApiException.validation(errors);
        }

        List<Long> ids = search.findIds(query.minCapacity(), query.type(), query.equipment(), freeFrom, freeTo);
        return rooms.findAllById(ids).stream()
                .sorted(Comparator.comparing(Room::getName, String.CASE_INSENSITIVE_ORDER))
                .map(RoomResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RoomResponse> listAll() {
        return rooms.findAllByOrderByNameAsc().stream().map(RoomResponse::from).toList();
    }

    /** Inactive rooms are only visible to admins; for everyone else they do not exist. */
    @Transactional(readOnly = true)
    public RoomResponse get(long id, boolean includeInactive) {
        Room room = find(id);
        if (!room.isActive() && !includeInactive) {
            throw notFound(id);
        }
        return RoomResponse.from(room);
    }

    @Transactional(readOnly = true)
    public List<EquipmentResponse> listEquipment() {
        return equipment.findAllByOrderByNameAsc().stream().map(EquipmentResponse::from).toList();
    }

    @Transactional
    public RoomResponse create(RoomRequest request) {
        ensureNameFree(request.name(), null);
        Room room = new Room(request.name(), request.building(), request.capacity(), request.type(), resolve(request));
        return RoomResponse.from(saveAndFlush(room));
    }

    @Transactional
    public RoomResponse update(long id, RoomRequest request) {
        // Exclusive lock: e.g. a capacity change cannot slip between a booking's checks and its insert.
        Room room = findForUpdate(id);
        ensureNameFree(request.name(), id);
        room.update(request.name(), request.building(), request.capacity(), request.type(), resolve(request));
        return RoomResponse.from(saveAndFlush(room));
    }

    /**
     * Rooms are never deleted, only deactivated, so past bookings keep their room. A room with
     * upcoming bookings cannot be deactivated. The exclusive row lock makes this check race-free:
     * bookings in progress hold a shared lock on the room, so this waits for them to commit and then
     * counts them; new bookings wait until the deactivation is committed and then see an inactive room.
     */
    @Transactional
    public void deactivate(long id) {
        Room room = findForUpdate(id);
        long upcoming = rooms.countFutureActiveBookings(id, clock.instant());
        if (upcoming > 0) {
            throw ApiException.conflict(
                    "ROOM_HAS_FUTURE_BOOKINGS",
                    "Room " + room.getName() + " has " + upcoming + " upcoming booking(s); cancel them first");
        }
        room.deactivate();
    }

    @Transactional
    public RoomResponse reactivate(long id) {
        Room room = find(id);
        room.reactivate();
        return RoomResponse.from(room);
    }

    private Room find(long id) {
        return rooms.findById(id).orElseThrow(() -> notFound(id));
    }

    private Room findForUpdate(long id) {
        return rooms.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
    }

    private void ensureNameFree(String name, Long excludeId) {
        if (rooms.nameTaken(name, excludeId)) {
            throw nameTaken(name);
        }
    }

    private Room saveAndFlush(Room room) {
        try {
            return rooms.saveAndFlush(room);
        } catch (DataIntegrityViolationException e) {
            // Unique index on lower(name): another request took the name in the meantime.
            throw nameTaken(room.getName());
        }
    }

    /** Turns equipment codes into entities; unknown or repeated codes are validation errors. */
    private List<RoomEquipment> resolve(RoomRequest request) {
        List<EquipmentItemRequest> items = request.equipment();
        Set<String> codes = items.stream().map(EquipmentItemRequest::code).collect(Collectors.toSet());
        Map<String, Equipment> byCode = equipment.findByCodeIn(codes).stream()
                .collect(Collectors.toMap(Equipment::getCode, Function.identity()));

        List<ApiFieldError> errors = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<RoomEquipment> result = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            EquipmentItemRequest item = items.get(i);
            String field = "equipment[" + i + "].code";
            if (!byCode.containsKey(item.code())) {
                errors.add(new ApiFieldError(field, "unknown equipment code '" + item.code() + "'"));
            } else if (!seen.add(item.code())) {
                errors.add(new ApiFieldError(field, "'" + item.code() + "' is listed more than once"));
            } else {
                result.add(new RoomEquipment(byCode.get(item.code()), item.quantityOrDefault()));
            }
        }
        if (!errors.isEmpty()) {
            throw ApiException.validation(errors);
        }
        return result;
    }

    private static ApiException notFound(long id) {
        return ApiException.notFound("ROOM_NOT_FOUND", "Room " + id + " does not exist");
    }

    private static ApiException nameTaken(String name) {
        return ApiException.conflict("ROOM_NAME_TAKEN", "A room named '" + name + "' already exists");
    }
}
