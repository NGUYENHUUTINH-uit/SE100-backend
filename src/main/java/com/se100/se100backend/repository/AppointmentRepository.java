package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.repository.projection.AppointmentCounselorStatusCount;
import com.se100.se100backend.repository.projection.AppointmentStatusCount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, Integer> {

    @Query("""
            SELECT a FROM Appointment a
            WHERE a.profile.profileId = :profileId
            ORDER BY a.startTime DESC
            """)
    List<Appointment> findAllByProfileIdOrderByStartTimeDesc(@Param("profileId") Integer profileId);

    /** Lịch hẹn hiệu lực đang chiếm giờ: gồm PENDING, CONFIRMED và RESCHEDULE_REQUESTED (BR-02) */
    List<AppointmentStatus> ACTIVE_STATUSES =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULE_REQUESTED);

    /** Giữ tên hằng tương thích ngược cho các truy vấn danh sách sinh viên */
    List<AppointmentStatus> ACTIVE_STATUSES_WITH_RESCHEDULE = ACTIVE_STATUSES;

    /** Lịch hẹn chưa được xác nhận có thể tự động chuyển sang EXPIRED khi quá giờ */
    List<AppointmentStatus> EXPIRABLE_STATUSES =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.RESCHEDULE_REQUESTED);

    @Query("""
            SELECT COUNT(ap) > 0 FROM Appointment ap
            WHERE ap.student.studentId = :studentId AND ap.deletedAt IS NULL AND ap.status IN :statuses
              AND ap.startTime < :end AND ap.endTime > :start
            """)
    boolean existsStudentOverlap(@Param("studentId") Integer studentId,
                                 @Param("start") LocalDateTime start,
                                 @Param("end") LocalDateTime end,
                                 @Param("statuses") Collection<AppointmentStatus> statuses);

    /** Sắp tới: chưa đến giờ và còn hiệu lực (kể cả đang chờ đổi lịch) */
    @Query("""
            SELECT ap FROM Appointment ap JOIN FETCH ap.counselor
            WHERE ap.student.studentId = :studentId AND ap.deletedAt IS NULL
              AND ap.startTime >= :now AND ap.status IN :statuses
            ORDER BY ap.startTime
            """)
    List<Appointment> findUpcoming(@Param("studentId") Integer studentId,
                                   @Param("now") LocalDateTime now,
                                   @Param("statuses") Collection<AppointmentStatus> statuses);

    /** Đã qua: đã đến giờ hoặc đã kết thúc (hủy, hoàn thành, vắng mặt) */
    @Query("""
            SELECT ap FROM Appointment ap JOIN FETCH ap.counselor
            WHERE ap.student.studentId = :studentId AND ap.deletedAt IS NULL
              AND (ap.startTime < :now OR ap.status NOT IN :statuses)
            ORDER BY ap.startTime DESC
            """)
    List<Appointment> findPast(@Param("studentId") Integer studentId,
                               @Param("now") LocalDateTime now,
                               @Param("statuses") Collection<AppointmentStatus> statuses);

    /** Danh sách lịch hẹn của chuyên viên (phụ trách chính hoặc dạy thay US17) */
    @Query("""
            SELECT DISTINCT a FROM Appointment a
            JOIN FETCH a.student s
            JOIN FETCH a.counselor c
            JOIN FETCH a.availability av
            LEFT JOIN FETCH a.substituteCounselor sc
            LEFT JOIN FETCH a.cancelledBy cb
            LEFT JOIN FETCH a.profile p
            LEFT JOIN FETCH a.session cs
            WHERE a.deletedAt IS NULL
              AND (c.counselorId = :counselorId OR sc.counselorId = :counselorId)
            ORDER BY a.startTime ASC
            """)
    List<Appointment> findAllForCounselor(@Param("counselorId") Integer counselorId);

    /** Danh sách lịch hẹn của chuyên viên lọc theo trạng thái (tách method để tránh null enum JPQL) */
    @Query("""
            SELECT DISTINCT a FROM Appointment a
            JOIN FETCH a.student s
            JOIN FETCH a.counselor c
            JOIN FETCH a.availability av
            LEFT JOIN FETCH a.substituteCounselor sc
            LEFT JOIN FETCH a.cancelledBy cb
            LEFT JOIN FETCH a.profile p
            LEFT JOIN FETCH a.session cs
            WHERE a.deletedAt IS NULL
              AND (c.counselorId = :counselorId OR sc.counselorId = :counselorId)
              AND a.status = :status
            ORDER BY a.startTime ASC
            """)
    List<Appointment> findAllForCounselorByStatus(@Param("counselorId") Integer counselorId,
                                                  @Param("status") AppointmentStatus status);

    @Query("""
            SELECT a FROM Appointment a
            JOIN FETCH a.student s
            JOIN FETCH a.counselor c
            JOIN FETCH a.availability av
            LEFT JOIN FETCH a.substituteCounselor sc
            LEFT JOIN FETCH a.cancelledBy cb
            LEFT JOIN FETCH a.profile p
            LEFT JOIN FETCH a.session cs
            WHERE a.appointmentId = :appointmentId AND a.deletedAt IS NULL
            """)
    Optional<Appointment> findByIdWithCounselorDetails(@Param("appointmentId") Integer appointmentId);

    /** Lịch hẹn chưa được xác nhận đã quá giờ cần chuyển sang EXPIRED */
    @Query("""
            SELECT a FROM Appointment a
            WHERE a.deletedAt IS NULL
              AND a.status IN :statuses
              AND a.startTime <= :now
            ORDER BY a.startTime ASC
            """)
    List<Appointment> findOverdueByStatuses(@Param("now") LocalDateTime now,
                                            @Param("statuses") Collection<AppointmentStatus> statuses);

    @Query("""
            SELECT a FROM Appointment a
            LEFT JOIN a.substituteCounselor sc
            WHERE a.deletedAt IS NULL
              AND (a.counselor.counselorId = :counselorId OR sc.counselorId = :counselorId)
              AND a.status IN :statuses
              AND a.startTime <= :now
            ORDER BY a.startTime ASC
            """)
    List<Appointment> findOverdueForCounselorByStatuses(@Param("counselorId") Integer counselorId,
                                                        @Param("now") LocalDateTime now,
                                                        @Param("statuses") Collection<AppointmentStatus> statuses);

    @Query("""
            SELECT a FROM Appointment a
            WHERE a.deletedAt IS NULL
              AND a.student.studentId = :studentId
              AND a.status IN :statuses
              AND a.startTime <= :now
            ORDER BY a.startTime ASC
            """)
    List<Appointment> findOverdueForStudentByStatuses(@Param("studentId") Integer studentId,
                                                      @Param("now") LocalDateTime now,
                                                      @Param("statuses") Collection<AppointmentStatus> statuses);

    // ---------- Thống kê báo cáo lịch hẹn (SE1-46, SE1-75, FR-48) ----------

    @Query("""
            SELECT new com.se100.se100backend.repository.projection.AppointmentStatusCount(a.status, COUNT(a))
            FROM Appointment a
            WHERE a.deletedAt IS NULL
              AND a.startTime >= :start
              AND a.startTime < :end
            GROUP BY a.status
            """)
    List<AppointmentStatusCount> countByStatusInPeriod(@Param("start") LocalDateTime start,
                                                       @Param("end") LocalDateTime end);

    @Query("""
            SELECT new com.se100.se100backend.repository.projection.AppointmentStatusCount(a.status, COUNT(a))
            FROM Appointment a
            JOIN a.counselor c
            LEFT JOIN a.substituteCounselor sc
            WHERE a.deletedAt IS NULL
              AND a.startTime >= :start
              AND a.startTime < :end
              AND COALESCE(sc.counselorId, c.counselorId) = :counselorId
            GROUP BY a.status
            """)
    List<AppointmentStatusCount> countByStatusInPeriodForCounselor(@Param("start") LocalDateTime start,
                                                                   @Param("end") LocalDateTime end,
                                                                   @Param("counselorId") Integer counselorId);

    @Query("""
            SELECT EXTRACT(YEAR FROM a.startTime), EXTRACT(MONTH FROM a.startTime), a.status, COUNT(a)
            FROM Appointment a
            WHERE a.deletedAt IS NULL
              AND a.startTime >= :start
              AND a.startTime < :end
            GROUP BY EXTRACT(YEAR FROM a.startTime), EXTRACT(MONTH FROM a.startTime), a.status
            ORDER BY EXTRACT(YEAR FROM a.startTime) ASC, EXTRACT(MONTH FROM a.startTime) ASC
            """)
    List<Object[]> countByMonthAndStatusInPeriod(@Param("start") LocalDateTime start,
                                                 @Param("end") LocalDateTime end);

    @Query("""
            SELECT EXTRACT(YEAR FROM a.startTime), EXTRACT(MONTH FROM a.startTime), a.status, COUNT(a)
            FROM Appointment a
            JOIN a.counselor c
            LEFT JOIN a.substituteCounselor sc
            WHERE a.deletedAt IS NULL
              AND a.startTime >= :start
              AND a.startTime < :end
              AND COALESCE(sc.counselorId, c.counselorId) = :counselorId
            GROUP BY EXTRACT(YEAR FROM a.startTime), EXTRACT(MONTH FROM a.startTime), a.status
            ORDER BY EXTRACT(YEAR FROM a.startTime) ASC, EXTRACT(MONTH FROM a.startTime) ASC
            """)
    List<Object[]> countByMonthAndStatusInPeriodForCounselor(@Param("start") LocalDateTime start,
                                                             @Param("end") LocalDateTime end,
                                                             @Param("counselorId") Integer counselorId);

    @Query("""
            SELECT new com.se100.se100backend.repository.projection.AppointmentCounselorStatusCount(
                COALESCE(sc.counselorId, c.counselorId),
                COALESCE(sc.fullName, c.fullName),
                a.status,
                COUNT(a)
            )
            FROM Appointment a
            JOIN a.counselor c
            LEFT JOIN a.substituteCounselor sc
            WHERE a.deletedAt IS NULL
              AND a.startTime >= :start
              AND a.startTime < :end
            GROUP BY COALESCE(sc.counselorId, c.counselorId), COALESCE(sc.fullName, c.fullName), a.status
            ORDER BY COALESCE(sc.fullName, c.fullName) ASC
            """)
    List<AppointmentCounselorStatusCount> countByCounselorAndStatusInPeriod(@Param("start") LocalDateTime start,
                                                                            @Param("end") LocalDateTime end);

    @Query("""
            SELECT new com.se100.se100backend.repository.projection.AppointmentCounselorStatusCount(
                COALESCE(sc.counselorId, c.counselorId),
                COALESCE(sc.fullName, c.fullName),
                a.status,
                COUNT(a)
            )
            FROM Appointment a
            JOIN a.counselor c
            LEFT JOIN a.substituteCounselor sc
            WHERE a.deletedAt IS NULL
              AND a.startTime >= :start
              AND a.startTime < :end
              AND COALESCE(sc.counselorId, c.counselorId) = :counselorId
            GROUP BY COALESCE(sc.counselorId, c.counselorId), COALESCE(sc.fullName, c.fullName), a.status
            ORDER BY COALESCE(sc.fullName, c.fullName) ASC
            """)
    List<AppointmentCounselorStatusCount> countByCounselorAndStatusInPeriodForCounselor(@Param("start") LocalDateTime start,
                                                                                        @Param("end") LocalDateTime end,
                                                                                        @Param("counselorId") Integer counselorId);
}
