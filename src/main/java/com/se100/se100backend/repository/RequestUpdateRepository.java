package com.se100.se100backend.repository;

import com.se100.se100backend.entity.RequestUpdate;
import com.se100.se100backend.entity.SupportRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RequestUpdateRepository extends JpaRepository<RequestUpdate, Integer> {
    List<RequestUpdate> findByRequestOrderByCreatedAtAsc(SupportRequest request);
}

