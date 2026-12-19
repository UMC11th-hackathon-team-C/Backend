package com.muldeum.backend.mission.repository;

import com.muldeum.backend.mission.entity.DailyMission;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DailyMissionRepository extends JpaRepository<DailyMission, Long> {

    @Query("select m.photoUrl from DailyMission m where m.user.id = :userId and m.photoUrl is not null")
    List<String> findPhotoKeysByUserId(@Param("userId") Long userId);

    @org.springframework.data.jpa.repository.Modifying
    @Query("delete from DailyMission m where m.user.id = :userId")
    void deleteAllForWithdrawal(@Param("userId") Long userId);

    long countByUserIdAndVerifiedTrue(Long userId);

    @Query("select m from DailyMission m join fetch m.color where m.user.id = :userId and m.missionDate = :missionDate")
    Optional<DailyMission> findByUserIdAndMissionDateWithColor(
            @Param("userId") Long userId,
            @Param("missionDate") LocalDate missionDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from DailyMission m join fetch m.color where m.id = :id and m.user.id = :userId")
    Optional<DailyMission> findByIdAndUserIdForUpdate(
            @Param("id") Long id,
            @Param("userId") Long userId);

    @Query("select m from DailyMission m join fetch m.color where m.id = :id and m.user.id = :userId")
    Optional<DailyMission> findByIdAndUserIdWithColor(
            @Param("id") Long id,
            @Param("userId") Long userId);

    @Query("select m from DailyMission m join fetch m.color "
            + "where m.user.id = :userId and m.verified = true "
            + "and m.missionDate between :startDate and :endDate "
            + "order by m.missionDate asc")
    List<DailyMission> findVerifiedMonthlyMissions(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    // 사진 삭제 시 같은 색상의 다른 최신 인증 사진을 도감 대표 사진으로 대체하기 위한 조회
    Optional<DailyMission> findFirstByUserIdAndColorIdAndVerifiedTrueAndPhotoUrlIsNotNullOrderByMissionDateDesc(
            Long userId,
            Long colorId);
}
