package com.muldeum.backend.color.repository;

import com.muldeum.backend.color.entity.UserColor;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserColorRepository extends JpaRepository<UserColor, Long> {

    long countByUserId(Long userId);

    @Query("select uc from UserColor uc join fetch uc.color "
            + "where uc.user.id = :userId order by uc.acquiredAt asc, uc.id asc")
    List<UserColor> findAllByUserIdWithColor(@Param("userId") Long userId);

    @Query("select uc from UserColor uc join fetch uc.color "
            + "left join fetch uc.parentColor1 left join fetch uc.parentColor2 "
            + "where uc.id = :id and uc.user.id = :userId")
    Optional<UserColor> findDetailByIdAndUserId(
            @Param("id") Long id,
            @Param("userId") Long userId);

    Optional<UserColor> findByUserIdAndColorId(Long userId, Long colorId);
}
