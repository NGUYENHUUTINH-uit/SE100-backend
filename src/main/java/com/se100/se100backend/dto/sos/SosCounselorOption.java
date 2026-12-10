package com.se100.se100backend.dto.sos;

/** Chuyên viên có thể nhận bàn giao; specialization giúp phân biệt người trùng tên. */
public record SosCounselorOption(Integer counselorId, String fullName, String specialization) {}
