package com.se100.se100backend.repository;

import com.se100.se100backend.entity.ProfileAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProfileAssignmentRepository extends JpaRepository<ProfileAssignment, Integer> {

    @Query("""
            SELECT pa FROM ProfileAssignment pa
            JOIN FETCH pa.toCounselor tc
            LEFT JOIN FETCH pa.fromCounselor fc
            WHERE pa.profile.profileId = :profileId
            ORDER BY pa.assignedAt DESC
            """)
    List<ProfileAssignment> findAllByProfileIdWithCounselors(@Param("profileId") Integer profileId);
}
