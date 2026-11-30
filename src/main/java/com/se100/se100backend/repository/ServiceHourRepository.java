package com.se100.se100backend.repository;

import com.se100.se100backend.entity.ServiceHour;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ServiceHourRepository extends JpaRepository<ServiceHour, Integer> {

    List<ServiceHour> findAllByOrderByDayOfWeekAsc();
}
