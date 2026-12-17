package dev.raumplaner.room;

public record EquipmentResponse(String code, String name) {

    static EquipmentResponse from(Equipment equipment) {
        return new EquipmentResponse(equipment.getCode(), equipment.getName());
    }
}
