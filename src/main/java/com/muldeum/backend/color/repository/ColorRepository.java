package com.muldeum.backend.color.repository;

import com.muldeum.backend.color.entity.Color;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ColorRepository extends JpaRepository<Color, Long> {
}