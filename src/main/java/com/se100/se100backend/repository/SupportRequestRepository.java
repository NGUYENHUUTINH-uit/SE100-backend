package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportRequest;
import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.repository.projection.IssueGroupStats;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface SupportRequestRepository extends JpaRepository<SupportRequest, Integer> {

    List<SupportRequest> findAllByStudentAndDeletedAtIsNullOrderByCreatedAtDesc(Student student);

    boolean existsByRequestCode(String requestCode);

    Optional<SupportRequest> findByRequestCode(String requestCode);

    Optional<SupportRequest> findByStudentAndIdempotencyKey(Student student, String idempotencyKey);

    Optional<SupportRequest> findTopByStudentAndSourceAndStatusInOrderByCreatedAtDesc(
            Student student,
            RequestSource source,
            Collection<RequestStatus> statuses
    );

    Optional<SupportRequest> findTopByStudentAndSourceAndCreatedAtAfterOrderByCreatedAtDesc(
            Student student,
            RequestSource source,
            LocalDateTime createdAt
    );

    @Query("""
            SELECT r FROM SupportRequest r
            JOIN FETCH r.student s
            LEFT JOIN FETCH r.assignedTo c
            LEFT JOIN FETCH r.profile p
            WHERE r.source = :source AND r.deletedAt IS NULL
            ORDER BY r.createdAt DESC
            """)
    List<SupportRequest> findAllActiveBySourceWithDetails(@Param("source") RequestSource source);

    @Query("""
            SELECT r FROM SupportRequest r
            JOIN FETCH r.student s
            LEFT JOIN FETCH r.assignedTo c
            LEFT JOIN FETCH r.profile p
            WHERE r.requestId = :requestId AND r.source = :source AND r.deletedAt IS NULL
            """)
    Optional<SupportRequest> findActiveByIdAndSourceWithDetails(
            @Param("requestId") Integer requestId,
            @Param("source") RequestSource source
    );

    @Query("""
            SELECT r FROM SupportRequest r
            JOIN FETCH r.student s
            LEFT JOIN FETCH r.assignedTo c
            LEFT JOIN FETCH r.profile p
            WHERE r.source IN :sources AND r.deletedAt IS NULL
            ORDER BY r.createdAt DESC
            """)
    List<SupportRequest> findAllActiveBySourcesWithDetails(@Param("sources") Collection<RequestSource> sources);

    @Query("""
            SELECT r FROM SupportRequest r
            JOIN FETCH r.student s
            LEFT JOIN FETCH r.assignedTo c
            LEFT JOIN FETCH r.profile p
            WHERE r.requestId = :requestId AND r.source IN :sources AND r.deletedAt IS NULL
            """)
    Optional<SupportRequest> findActiveByIdAndSourcesWithDetails(
            @Param("requestId") Integer requestId,
            @Param("sources") Collection<RequestSource> sources
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM SupportRequest r WHERE r.requestId = :requestId AND r.deletedAt IS NULL")
    Optional<SupportRequest> findByIdForUpdate(@Param("requestId") Integer requestId);

    @Query("""
            SELECT r FROM SupportRequest r
            JOIN FETCH r.student s
            LEFT JOIN FETCH r.assignedTo c
            WHERE (r.profile.profileId = :profileId OR (r.profile IS NULL AND s.studentId = :studentId))
              AND r.deletedAt IS NULL
            ORDER BY r.createdAt DESC
            """)
    List<SupportRequest> findAllByProfileIdOrStudentIdWithDetails(
            @Param("profileId") Integer profileId,
            @Param("studentId") Integer studentId
    );

    /** SOS quá hạn chưa ai tiếp nhận và chưa báo dự phòng (FR-29, BR-15: bỏ qua ngoài giờ khi chưa có ca trực). */
    @Query("""
            SELECT r.requestId FROM SupportRequest r
            WHERE r.source = :source AND r.status IN :statuses AND r.assignedTo IS NULL AND r.deletedAt IS NULL
              AND (r.isOutOfHours = false OR r.shift IS NOT NULL)
              AND r.backupNotifiedAt IS NULL AND r.isFalseSos = false AND r.createdAt <= :cutoff
            ORDER BY r.createdAt
            """)
    List<Integer> findIdsDueForBackupEscalation(@Param("source") RequestSource source,
                                                @Param("statuses") Collection<RequestStatus> statuses,
                                                @Param("cutoff") java.time.LocalDateTime cutoff);

    /** SOS đã báo dự phòng mà vẫn chưa ai nhận sau OverdueMinutes: cần leo thang giám sát (FR-29, BR-15). */
    @Query("""
            SELECT r.requestId FROM SupportRequest r
            WHERE r.source = :source AND r.status IN :statuses AND r.assignedTo IS NULL AND r.deletedAt IS NULL
              AND (r.isOutOfHours = false OR r.shift IS NOT NULL)
              AND r.backupNotifiedAt IS NOT NULL AND r.escalatedToSupervisorAt IS NULL
              AND r.isFalseSos = false AND r.createdAt <= :cutoff
            ORDER BY r.createdAt
            """)
    List<Integer> findIdsDueForOverdueEscalation(@Param("source") RequestSource source,
                                                 @Param("statuses") Collection<RequestStatus> statuses,
                                                 @Param("cutoff") java.time.LocalDateTime cutoff);

    @Query("""
            SELECT COUNT(r) FROM SupportRequest r
            WHERE r.assignedTo.counselorId = :counselorId
              AND r.source IN :sources
              AND r.status IN :statuses
              AND r.deletedAt IS NULL
            """)
    long countActiveAssignedBySourcesAndStatuses(@Param("counselorId") Integer counselorId,
                                                 @Param("sources") Collection<RequestSource> sources,
                                                 @Param("statuses") Collection<RequestStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r FROM SupportRequest r
            JOIN FETCH r.student
            LEFT JOIN FETCH r.assignedTo
            WHERE r.assignedTo.counselorId = :counselorId
              AND r.source IN :sources
              AND r.status IN :statuses
              AND r.deletedAt IS NULL
            """)
    List<SupportRequest> findActiveAssignedForUpdate(@Param("counselorId") Integer counselorId,
                                                     @Param("sources") Collection<RequestSource> sources,
                                                     @Param("statuses") Collection<RequestStatus> statuses);

    // ---------- Thống kê báo cáo nhu cầu hỗ trợ (SE1-45, FR-47, FR-52) ----------

    @Query("""
            SELECT COUNT(r) FROM SupportRequest r
            WHERE r.deletedAt IS NULL
              AND r.isFalseSos = false
              AND r.createdAt >= :start
              AND r.createdAt < :end
            """)
    long countActiveNonFalseInPeriod(@Param("start") LocalDateTime start,
                                     @Param("end") LocalDateTime end);

    @Query("""
            SELECT COUNT(DISTINCT r.student.studentId) FROM SupportRequest r
            WHERE r.deletedAt IS NULL
              AND r.isFalseSos = false
              AND r.createdAt >= :start
              AND r.createdAt < :end
            """)
    long countDistinctStudentsInPeriod(@Param("start") LocalDateTime start,
                                       @Param("end") LocalDateTime end);

    @Query("""
            SELECT new com.se100.se100backend.repository.projection.IssueGroupStats(
                r.issueGroup, COUNT(r), COUNT(DISTINCT r.student.studentId)
            )
            FROM SupportRequest r
            WHERE r.deletedAt IS NULL
              AND r.isFalseSos = false
              AND r.createdAt >= :start
              AND r.createdAt < :end
            GROUP BY r.issueGroup
            """)
    List<IssueGroupStats> aggregateByIssueGroupInPeriod(@Param("start") LocalDateTime start,
                                                        @Param("end") LocalDateTime end);

    @Query("""
            SELECT COUNT(DISTINCT r.student.studentId)
            FROM SupportRequest r
            WHERE r.deletedAt IS NULL
              AND r.isFalseSos = false
              AND r.createdAt >= :start
              AND r.createdAt < :end
              AND r.issueGroup IN :groups
            """)
    long countDistinctStudentsInSpecificIssueGroups(@Param("start") LocalDateTime start,
                                                    @Param("end") LocalDateTime end,
                                                    @Param("groups") Collection<IssueGroup> groups);

    @Query("""
            SELECT COUNT(DISTINCT r.student.studentId)
            FROM SupportRequest r
            WHERE r.deletedAt IS NULL
              AND r.isFalseSos = false
              AND r.createdAt >= :start
              AND r.createdAt < :end
              AND (r.issueGroup IN :groups OR r.issueGroup IS NULL)
            """)
    long countDistinctStudentsInIssueGroupsAndNull(@Param("start") LocalDateTime start,
                                                   @Param("end") LocalDateTime end,
                                                   @Param("groups") Collection<IssueGroup> groups);

    // ---------- Báo cáo cảnh báo khẩn cấp (SE1-47, FR-49) ----------

    @Query("""
            SELECT r.source, r.status, COUNT(r) FROM SupportRequest r
            WHERE r.deletedAt IS NULL
              AND r.source IN :sources
              AND r.createdAt >= :start
              AND r.createdAt < :end
            GROUP BY r.source, r.status
            """)
    java.util.List<Object[]> countEmergencyBySourceAndStatus(@Param("sources") java.util.Collection<com.se100.se100backend.enums.RequestSource> sources,
                                                             @Param("start") LocalDateTime start,
                                                             @Param("end") LocalDateTime end);

    @Query("""
            SELECT COUNT(r) FROM SupportRequest r
            WHERE r.deletedAt IS NULL
              AND r.source IN :sources
              AND r.isFalseSos = true
              AND r.createdAt >= :start
              AND r.createdAt < :end
            """)
    long countFalseSosInPeriod(@Param("sources") java.util.Collection<com.se100.se100backend.enums.RequestSource> sources,
                               @Param("start") LocalDateTime start,
                               @Param("end") LocalDateTime end);

    @Query("""
            SELECT r FROM SupportRequest r LEFT JOIN FETCH r.assignedTo
            WHERE r.deletedAt IS NULL
              AND r.source IN :sources
              AND r.isFalseSos = false
              AND r.status IN :openStatuses
              AND r.createdAt < :end
            ORDER BY r.createdAt ASC
            """)
    java.util.List<com.se100.se100backend.entity.SupportRequest> findOpenEmergencyEvents(
            @Param("sources") java.util.Collection<com.se100.se100backend.enums.RequestSource> sources,
            @Param("openStatuses") java.util.Collection<com.se100.se100backend.enums.RequestStatus> openStatuses,
            @Param("end") LocalDateTime end);
}
