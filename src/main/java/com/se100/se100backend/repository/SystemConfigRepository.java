package com.se100.se100backend.repository;

import com.se100.se100backend.entity.SystemConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SystemConfigRepository extends JpaRepository<SystemConfig, Integer> {

    /** DB chỉ có một dòng cấu hình (ck_config_single_row: ConfigID = 1) */
    int CONFIG_ID = 1;
}
