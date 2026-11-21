package com.se100.se100backend.repository;

import com.se100.se100backend.entity.RequestAction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RequestActionRepository extends JpaRepository<RequestAction, Integer> {
}
