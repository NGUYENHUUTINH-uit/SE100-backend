package com.se100.se100backend.repository;

import com.se100.se100backend.entity.RequestUpdate;
import com.se100.se100backend.entity.SupportRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface RequestUpdateRepository extends JpaRepository<RequestUpdate, Integer> {
    List<RequestUpdate> findByRequestOrderByCreatedAtAsc(SupportRequest request);

    @Query("""
            SELECT DISTINCT u.request.requestId
            FROM RequestUpdate u
            WHERE u.request.requestId IN :requestIds
              AND u.content LIKE :pattern
            """)
    List<Integer> findRequestIdsWithContentLike(@Param("requestIds") Collection<Integer> requestIds,
                                                @Param("pattern") String pattern);

    @Query("""
            SELECT u.request.requestId, COUNT(u)
            FROM RequestUpdate u
            WHERE u.request.requestId IN :requestIds
            GROUP BY u.request.requestId
            """)
    List<Object[]> countByRequestIds(@Param("requestIds") Collection<Integer> requestIds);

    boolean existsByRequestRequestIdAndContentContaining(Integer requestId, String content);
}

