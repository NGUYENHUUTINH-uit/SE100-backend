package com.se100.se100backend.service;

import com.se100.se100backend.dto.LoginRequest;
import com.se100.se100backend.dto.LoginResponse;

public interface AuthService {

    LoginResponse login(LoginRequest request);
}
