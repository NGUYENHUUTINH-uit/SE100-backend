package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Counselor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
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
}
