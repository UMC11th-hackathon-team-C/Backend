package com.muldeum.backend.color.repository;

import com.muldeum.backend.color.entity.Color;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ColorRepository extends JpaRepository<Color, Long> {
    Optional<Color> findByHexCodeIgnoreCase(String hexCode);
    List<Color> findAllByDefaultPaletteTrueOrderByIdAsc();
}