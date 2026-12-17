package dev.raumplaner.room;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Body of create and update (update replaces all fields, including the equipment list). */
public record RoomRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 100) String building,
        @NotNull @Min(1) @Max(2000) Integer capacity,
        @NotNull RoomType type,
        @Size(max = 50) List<@Valid EquipmentItemRequest> equipment) {

    public RoomRequest {
        name = name == null ? null : name.trim();
        building = building == null ? null : building.trim();
        equipment = equipment == null ? List.of() : equipment;
    }
}
