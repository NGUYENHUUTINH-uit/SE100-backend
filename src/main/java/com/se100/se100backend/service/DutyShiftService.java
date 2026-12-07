package com.se100.se100backend.service;

import com.se100.se100backend.dto.shift.CurrentShiftResponse;
import com.se100.se100backend.dto.shift.DutyShiftViewResponse;
import com.se100.se100backend.dto.shift.MyDutyShiftResponse;
import com.se100.se100backend.dto.shift.UpsertDutyShiftRequest;
import com.se100.se100backend.entity.User;

import java.time.LocalDate;
import java.util.List;

public interface DutyShiftService {

    List<DutyShiftViewResponse> listShifts(LocalDate from, LocalDate to);

    DutyShiftViewResponse upsertShift(User admin, UpsertDutyShiftRequest request);

    void deleteShift(User admin, Integer shiftId);

    List<DutyShiftViewResponse.CounselorRef> listActiveCounselors();

    List<MyDutyShiftResponse> listMyShifts(User counselorUser, LocalDate from, LocalDate to);

    CurrentShiftResponse getCurrentShift(User counselorUser);
}
