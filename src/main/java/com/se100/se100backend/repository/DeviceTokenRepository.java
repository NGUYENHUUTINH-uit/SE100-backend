package com.se100.se100backend.repository;

import com.se100.se100backend.entity.DeviceToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Integer> {

    Optional<DeviceToken> findByFcmToken(String fcmToken);

    List<DeviceToken> findByUserUserId(Integer userId);

    @Modifying
    @Query("DELETE FROM DeviceToken d WHERE d.fcmToken = :fcmToken AND d.user.userId = :userId")
    int deleteByFcmTokenAndUserId(@Param("fcmToken") String fcmToken, @Param("userId") Integer userId);

    @Modifying
    @Query("DELETE FROM DeviceToken d WHERE d.fcmToken = :fcmToken")
    int deleteByFcmToken(@Param("fcmToken") String fcmToken);

    @Modifying
    @Query("DELETE FROM DeviceToken d WHERE d.user.userId = :userId")
    int deleteAllByUserId(@Param("userId") Integer userId);
}
