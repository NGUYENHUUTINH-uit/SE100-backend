package com.se100.se100backend.repository;

import com.se100.se100backend.entity.ConsentHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConsentHistoryRepository extends JpaRepository<ConsentHistory, Integer> {

    /** Lịch sử cấp / thu hồi quyền của một người liên hệ, mới nhất trước */
    List<ConsentHistory> findByContact_ContactIdOrderByCreatedAtDesc(Integer contactId);
}
