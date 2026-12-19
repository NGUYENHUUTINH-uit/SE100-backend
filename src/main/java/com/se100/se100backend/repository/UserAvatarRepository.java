package com.se100.se100backend.repository;

import com.se100.se100backend.entity.UserAvatar;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserAvatarRepository extends JpaRepository<UserAvatar, Integer> {

    interface AvatarStamp {
        Integer getUserId();
        LocalDateTime getUpdatedAt();
    }

    @Query("SELECT a.userId AS userId, a.updatedAt AS updatedAt FROM UserAvatar a WHERE a.userId = :userId")
    Optional<AvatarStamp> findStampByUserId(@Param("userId") Integer userId);

    @Query("SELECT a.userId AS userId, a.updatedAt AS updatedAt FROM UserAvatar a WHERE a.userId IN :userIds")
    List<AvatarStamp> findStampsByUserIdIn(@Param("userIds") Collection<Integer> userIds);
}
