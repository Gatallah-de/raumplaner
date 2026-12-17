package dev.raumplaner.room;

import java.util.Comparator;
import java.util.List;

public record RoomResponse(
        Long id, String name, String building, int capacity, RoomType type, boolean active, List<Item> equipment) {

    public record Item(String code, String name, int quantity) {}

    public static RoomResponse from(Room room) {
        List<Item> items = room.getEquipment().stream()
                .map(e -> new Item(e.getEquipment().getCode(), e.getEquipment().getName(), e.getQuantity()))
                .sorted(Comparator.comparing(Item::name))
                .toList();
        return new RoomResponse(
                room.getId(), room.getName(), room.getBuilding(), room.getCapacity(), room.getType(), room.isActive(), items);
    }
}
