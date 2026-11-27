package com.se100.se100backend.repository;

import com.se100.se100backend.entity.EmergencyAlert;
import com.se100.se100backend.enums.DeliveryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface EmergencyAlertRepository extends JpaRepository<EmergencyAlert, Integer> {

    Optional<EmergencyAlert> findByRequestRequestIdAndContactContactIdAndDeletedAtIsNull(
            Integer requestId,
            Integer contactId
    );

    @Query(value = """
            SELECT a FROM EmergencyAlert a
            JOIN FETCH a.request r
            JOIN FETCH r.student s
            JOIN FETCH a.contact c
            WHERE c.user.userId = :userId AND a.deletedAt IS NULL AND c.deletedAt IS NULL
            ORDER BY a.createdAt DESC
            """,
            countQuery = """
            SELECT COUNT(a) FROM EmergencyAlert a
            JOIN a.contact c
            WHERE c.user.userId = :userId AND a.deletedAt IS NULL AND c.deletedAt IS NULL
            """)
    Page<EmergencyAlert> findAllByContactUserIdWithDetails(@Param("userId") Integer userId, Pageable pageable);

    @Query("""
            SELECT a FROM EmergencyAlert a
            JOIN FETCH a.request r
            JOIN FETCH r.student s
            LEFT JOIN FETCH r.assignedTo ac
            JOIN FETCH a.contact c
            LEFT JOIN FETCH c.user cu
            WHERE a.alertId = :alertId AND a.deletedAt IS NULL
            """)
    Optional<EmergencyAlert> findByIdWithDetails(@Param("alertId") Integer alertId);

    boolean existsByRequestRequestIdAndCanHelpIsNotNullAndDeletedAtIsNull(Integer requestId);

    /**
     * FR-09 / US07: sinh viên thu hồi quyền thì hủy mọi cảnh báo CHƯA gửi tới người liên hệ đó.
     * Cảnh báo đã giao / đã lỗi giữ nguyên để làm lịch sử (BR-10).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE EmergencyAlert a SET a.deliveryStatus = :cancelled, a.updatedAt = :now
            WHERE a.contact.contactId = :contactId AND a.deliveryStatus = :pending AND a.deletedAt IS NULL
            """)
    int cancelPendingForContact(@Param("contactId") Integer contactId,
                                @Param("pending") DeliveryStatus pending,
                                @Param("cancelled") DeliveryStatus cancelled,
                                @Param("now") LocalDateTime now);
}
