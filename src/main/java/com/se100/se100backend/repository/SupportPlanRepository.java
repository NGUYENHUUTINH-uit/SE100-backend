package com.se100.se100backend.repository;

import com.se100.se100backend.entity.SupportPlan;
import com.se100.se100backend.entity.SupportProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SupportPlanRepository extends JpaRepository<SupportPlan, Integer> {

    @Query("""
            SELECT sp FROM SupportPlan sp
            JOIN FETCH sp.profile p
            JOIN FETCH sp.updatedBy u
            WHERE p.profileId = :profileId
            ORDER BY sp.version DESC
            """)
    List<SupportPlan> findAllByProfileIdWithDetails(@Param("profileId") Integer profileId);

    default Optional<SupportPlan> findLatestByProfileId(Integer profileId) {
        List<SupportPlan> plans = findAllByProfileIdWithDetails(profileId);
        return plans.isEmpty() ? Optional.empty() : Optional.of(plans.get(0));
    }

    /** Ngày theo dõi tiếp theo trong phiên bản kế hoạch mới nhất của từng hồ sơ (SE1-48): [profileId, nextFollowUpDate] */
    @Query("""
            SELECT p.profile.profileId, p.nextFollowUpDate FROM SupportPlan p
            WHERE p.profile.profileId IN :profileIds
              AND p.version = (SELECT MAX(p2.version) FROM SupportPlan p2 WHERE p2.profile = p.profile)
            """)
    List<Object[]> findLatestFollowUpByProfileIds(@Param("profileIds") java.util.Collection<Integer> profileIds);
}
