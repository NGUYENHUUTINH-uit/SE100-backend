package com.se100.se100backend.repository;

import com.se100.se100backend.entity.RequestHandover;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RequestHandoverRepository extends JpaRepository<RequestHandover, Integer> {
}
