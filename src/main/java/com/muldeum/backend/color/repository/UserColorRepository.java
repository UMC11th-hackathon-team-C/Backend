package com.muldeum.backend.color.repository;

import com.muldeum.backend.color.entity.UserColor;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserColorRepository extends JpaRepository<UserColor, Long> {

    @Query("select uc.representativePhotoUrl from UserColor uc where uc.user.id = :userId and uc.representativePhotoUrl is not null")
    List<String> findPhotoKeysByUserId(@Param("userId") Long userId);

    @org.springframework.data.jpa.repository.Modifying
    @Query("delete from UserColor uc where uc.user.id = :userId")
    void deleteAllForWithdrawal(@Param("userId") Long userId);

    @Query("select count(uc) from UserColor uc where uc.user.id = :userId and uc.verifyCount > 0")
    long countByUserId(@Param("userId") Long userId);

    @Query("select uc from UserColor uc join fetch uc.color "
            + "where uc.user.id = :userId and uc.verifyCount > 0 order by uc.acquiredAt asc, uc.id asc")
    List<UserColor> findAllByUserIdWithColor(@Param("userId") Long userId);

    @Query("select uc from UserColor uc join fetch uc.color "
            + "left join fetch uc.parentColor1 left join fetch uc.parentColor2 "
            + "where uc.id = :id and uc.user.id = :userId and uc.verifyCount > 0")
    Optional<UserColor> findDetailByIdAndUserId(
            @Param("id") Long id,
            @Param("userId") Long userId);

    Optional<UserColor> findByUserIdAndColorId(Long userId, Long colorId);
}
