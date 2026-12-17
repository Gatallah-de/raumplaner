package dev.raumplaner.room;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** One piece of equipment in a room request; quantity defaults to 1. */
public record EquipmentItemRequest(@NotBlank String code, @Min(1) @Max(1000) Integer quantity) {

    public int quantityOrDefault() {
        return quantity == null ? 1 : quantity;
    }
}
