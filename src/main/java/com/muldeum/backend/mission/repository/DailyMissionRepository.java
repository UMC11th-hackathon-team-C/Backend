package com.muldeum.backend.mission.repository;

import com.muldeum.backend.mission.entity.DailyMission;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyMissionRepository extends JpaRepository<DailyMission, Long> {
    long countByUserIdAndVerifiedTrue(Long userId);
}
