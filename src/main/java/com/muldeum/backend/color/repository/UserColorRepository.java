package com.muldeum.backend.color.repository;

import com.muldeum.backend.color.entity.UserColor;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserColorRepository extends JpaRepository<UserColor, Long> {
    long countByUserId(Long userId);
}
