package dev.raumplaner.room;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EquipmentRepository extends JpaRepository<Equipment, Long> {

    List<Equipment> findByCodeIn(Collection<String> codes);

    List<Equipment> findAllByOrderByNameAsc();
}
