package com.se100.se100backend.service;

import com.se100.se100backend.dto.LoginRequest;
import com.se100.se100backend.dto.LoginResponse;
import com.se100.se100backend.dto.RegisterRequest;

public interface AuthService {

    LoginResponse login(LoginRequest request);

    void register(RegisterRequest request);
}
