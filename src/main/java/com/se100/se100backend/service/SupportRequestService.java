package com.se100.se100backend.service;

import com.se100.se100backend.dto.support.CreateSupportRequest;
import com.se100.se100backend.dto.support.SupportRequestResponse;
import com.se100.se100backend.entity.User;

import java.util.List;

public interface SupportRequestService {

    SupportRequestResponse createRequest(User studentUser, CreateSupportRequest request);

    List<SupportRequestResponse> listMyRequests(User studentUser);
}

