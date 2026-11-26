package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Appointment;
import com.se100.se100backend.enums.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, Integer> {

    @Query("""
            SELECT a FROM Appointment a
            WHERE a.profile.profileId = :profileId
            ORDER BY a.startTime DESC
            """)
    List<Appointment> findAllByProfileIdOrderByStartTimeDesc(@Param("profileId") Integer profileId);

    /** Lịch hẹn hiệu lực đang chiếm giờ: cùng điều kiện với ex_appt_student_overlap (BR-02) */
    List<AppointmentStatus> ACTIVE_STATUSES = List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED);

    /** Còn hiệu lực với sinh viên: thêm lịch đang chờ đổi (RESCHEDULE_REQUESTED) */
    List<AppointmentStatus> ACTIVE_STATUSES_WITH_RESCHEDULE =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULE_REQUESTED);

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
}
