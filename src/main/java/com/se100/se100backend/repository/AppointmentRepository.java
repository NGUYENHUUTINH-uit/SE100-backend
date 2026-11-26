package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, Integer> {

    @Query("""
            SELECT a FROM Appointment a
            WHERE a.profile.profileId = :profileId
            ORDER BY a.startTime DESC
            """)
    List<Appointment> findAllByProfileIdOrderByStartTimeDesc(@Param("profileId") Integer profileId);
}
