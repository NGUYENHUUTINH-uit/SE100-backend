package com.se100.se100backend.service;

import com.se100.se100backend.dto.contact.ContactAlertDetailResponse;
import com.se100.se100backend.dto.contact.ContactAlertsListResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.ContactAlertResponseAction;

public interface ContactAlertService {

    ContactAlertsListResponse getAlerts(User contactUser, int page, int size);

    ContactAlertDetailResponse getAlertDetail(User contactUser, Integer alertId);

    ContactAlertDetailResponse respond(User contactUser, Integer alertId, ContactAlertResponseAction action);
}
