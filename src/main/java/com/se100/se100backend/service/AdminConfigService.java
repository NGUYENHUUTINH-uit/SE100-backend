package com.se100.se100backend.service;

import com.se100.se100backend.dto.config.AdminConfigResponse;
import com.se100.se100backend.dto.config.UpdateAdminConfigRequest;
import com.se100.se100backend.entity.User;

public interface AdminConfigService {

    AdminConfigResponse getConfig();

    AdminConfigResponse updateConfig(User admin, UpdateAdminConfigRequest request);
}
