package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.enums.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CounselorRepository extends JpaRepository<Counselor, Integer> {

    @Query("""
            SELECT c FROM Counselor c
            JOIN c.user u
            WHERE u.deletedAt IS NULL
            ORDER BY c.fullName ASC
            """)
    List<Counselor> findAllActiveOrderByFullName();

    @Query("""
            SELECT c FROM Counselor c
            JOIN FETCH c.user u
            WHERE u.status = :status
              AND u.deletedAt IS NULL
            ORDER BY c.fullName ASC
            """)
    List<Counselor> findAllByUserStatusOrderByFullName(@Param("status") UserStatus status);
}
