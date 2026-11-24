package com.se100.se100backend.repository;

import com.se100.se100backend.entity.CounselorAvailability;
import com.se100.se100backend.enums.AppointmentStatus;
import com.se100.se100backend.enums.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface CounselorAvailabilityRepository extends JpaRepository<CounselorAvailability, Integer> {

    @Query("""
            SELECT COUNT(a) > 0 FROM CounselorAvailability a
            WHERE a.counselor.counselorId = :counselorId AND a.deletedAt IS NULL
              AND a.startTime < :end AND a.endTime > :start
            """)
    boolean existsOverlap(@Param("counselorId") Integer counselorId,
                          @Param("start") LocalDateTime start,
                          @Param("end") LocalDateTime end);

    @Query("""
            SELECT a FROM CounselorAvailability a
            WHERE a.counselor.counselorId = :counselorId AND a.deletedAt IS NULL
              AND a.startTime >= :from AND a.startTime < :to
            ORDER BY a.startTime
            """)
    List<CounselorAvailability> findActiveInRange(@Param("counselorId") Integer counselorId,
                                                  @Param("from") LocalDateTime from,
                                                  @Param("to") LocalDateTime to);

    /**
     * Suất sinh viên còn đặt được: tương lai, chưa xóa, chuyên viên đang hoạt động, chưa có lịch hẹn hiệu lực.
     * counselorId = null nghĩa là mọi chuyên viên. Trạng thái truyền qua tham số (xem findIdsWithAppointmentStatus).
     */
    @Query("""
            SELECT a FROM CounselorAvailability a JOIN FETCH a.counselor c JOIN c.user u
            WHERE a.deletedAt IS NULL AND a.startTime > :now AND a.startTime >= :from AND a.startTime < :to
              AND (:counselorId IS NULL OR c.counselorId = :counselorId)
              AND u.status = :activeStatus AND u.deletedAt IS NULL
              AND NOT EXISTS (SELECT 1 FROM Appointment ap WHERE ap.availability = a AND ap.deletedAt IS NULL
                              AND ap.status IN :activeAppointmentStatuses)
            ORDER BY a.startTime, c.counselorId
            """)
    List<CounselorAvailability> findOpenForStudents(@Param("counselorId") Integer counselorId,
                                                    @Param("now") LocalDateTime now,
                                                    @Param("from") LocalDateTime from,
                                                    @Param("to") LocalDateTime to,
                                                    @Param("activeStatus") UserStatus activeStatus,
                                                    @Param("activeAppointmentStatuses") Collection<AppointmentStatus> activeAppointmentStatuses);

    /** Suất nào đang có lịch hẹn hiệu lực (PENDING/CONFIRMED) - cùng điều kiện với uq_appt_active_slot trong DB */
    default List<Integer> findBookedIds(Collection<Integer> ids) {
        return findIdsWithAppointmentStatus(ids, List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED));
    }

    // Truyền enum qua tham số: hằng enum viết thẳng trong JPQL bị dịch thành ::appointmentstatus (tên class Java),
    // không khớp kiểu appointment_status trong DB khi bật prefer_native_enum_types
    @Query("""
            SELECT ap.availability.availabilityId FROM Appointment ap
            WHERE ap.availability.availabilityId IN :ids AND ap.deletedAt IS NULL AND ap.status IN :statuses
            """)
    List<Integer> findIdsWithAppointmentStatus(@Param("ids") Collection<Integer> ids,
                                               @Param("statuses") Collection<AppointmentStatus> statuses);
}
