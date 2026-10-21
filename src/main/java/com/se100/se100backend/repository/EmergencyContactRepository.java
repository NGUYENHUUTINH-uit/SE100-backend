package com.se100.se100backend.repository;

import com.se100.se100backend.entity.EmergencyContact;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface EmergencyContactRepository extends JpaRepository<EmergencyContact, Integer> {

    /** Các sinh viên mà tài khoản CONTACT này đang đứng tên người liên hệ */
    @Query("""
            SELECT c FROM EmergencyContact c JOIN FETCH c.student s
            WHERE c.user.userId = :userId AND c.deletedAt IS NULL AND s.deletedAt IS NULL
            ORDER BY c.priority
            """)
    List<EmergencyContact> findActiveByUserId(@Param("userId") Integer userId);

    @Query("""
            SELECT c FROM EmergencyContact c JOIN FETCH c.student s
            WHERE c.user.userId IN :userIds AND c.deletedAt IS NULL AND s.deletedAt IS NULL
            ORDER BY c.priority
            """)
    List<EmergencyContact> findActiveByUserIdIn(@Param("userIds") Collection<Integer> userIds);
}
