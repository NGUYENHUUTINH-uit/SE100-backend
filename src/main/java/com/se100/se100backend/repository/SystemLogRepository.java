package com.se100.se100backend.repository;

import com.se100.se100backend.entity.SystemLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SystemLogRepository extends JpaRepository<SystemLog, Integer>, JpaSpecificationExecutor<SystemLog> {

    /** Các mã thao tác đã từng ghi, dùng cho bộ lọc trên trang quản trị */
    @Query("SELECT DISTINCT l.action FROM SystemLog l ORDER BY l.action")
    List<String> findDistinctActions();
}
