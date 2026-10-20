package com.se100.se100backend.repository;

import com.se100.se100backend.entity.StudentConsent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StudentConsentRepository extends JpaRepository<StudentConsent, Integer> {

    /** Mới nhất trước: bản ghi đầu tiên của mỗi phạm vi là trạng thái hiện tại */
    List<StudentConsent> findByStudentStudentIdOrderByConsentedAtDescConsentIdDesc(Integer studentId);
}
