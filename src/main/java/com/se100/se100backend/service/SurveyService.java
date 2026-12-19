package com.se100.se100backend.service;

import com.se100.se100backend.dto.survey.CreateSurveyRequest;
import com.se100.se100backend.dto.survey.SurveyResponse;
import com.se100.se100backend.entity.User;

import java.util.List;

public interface SurveyService {

    /**
     * Tạo bộ khảo sát mới ở trạng thái bản nháp (isApproved = false, isActiveVersion = false).
     * Dành cho Admin hoặc Chuyên viên (FR-12, UC-KS01).
     */
    SurveyResponse createSurvey(User user, CreateSurveyRequest request);

    /**
     * Phê duyệt bộ khảo sát. CHỈ DUY NHẤT Chuyên viên tâm lý mới có thẩm quyền duyệt (Quyết định số 4).
     */
    SurveyResponse approveSurvey(User user, Integer surveyId);

    /**
     * Kích hoạt phiên bản bộ khảo sát làm bộ khảo sát hoạt động duy nhất toàn hệ thống.
     * Phương án A: CHỈ Quản trị viên (ADMIN) mới có quyền kích hoạt.
     * Chỉ kích hoạt được khi bộ khảo sát đã được phê duyệt.
     */
    SurveyResponse activateSurvey(User user, Integer surveyId);

    /**
     * Tắt kích hoạt bộ khảo sát đang hoạt động. CHỈ Quản trị viên (ADMIN) mới có quyền thực hiện.
     */
    SurveyResponse deactivateSurvey(User user, Integer surveyId);

    /**
     * Chỉnh sửa bộ khảo sát bản nháp (chưa phê duyệt). Dành cho Admin hoặc Chuyên viên.
     */
    SurveyResponse updateSurvey(User user, Integer surveyId, CreateSurveyRequest request);

    /**
     * Xóa mềm bộ khảo sát không đang kích hoạt. Dành cho Admin hoặc Chuyên viên.
     */
    void deleteSurvey(User user, Integer surveyId);

    /**
     * Lấy danh sách toàn bộ các bộ khảo sát (cả nháp và đã duyệt) dành cho nhân sự (Admin/Chuyên viên).
     */
    List<SurveyResponse> listAllSurveys(User user);

    /**
     * Lấy danh sách các bộ khảo sát đã được phê duyệt và đang kích hoạt cho sinh viên.
     */
    List<SurveyResponse> listActiveSurveysForStudent();

    /**
     * Lấy bộ khảo sát hoạt động chính thức mặc định cho sinh viên thực hiện khảo sát.
     */
    SurveyResponse getActiveSurveyForStudent();

    /**
     * Lấy chi tiết bộ khảo sát theo ID.
     */
    SurveyResponse getSurveyDetail(User user, Integer surveyId);

    /**
     * Sinh viên thực hiện nộp phiếu khảo sát và hệ thống tự động chấm điểm (SE1-25, UC-KS02).
     */
    com.se100.se100backend.dto.survey.SurveyResultResponse submitSurvey(
            User studentUser, com.se100.se100backend.dto.survey.SubmitSurveyRequest request);

    /**
     * Sinh viên xem kết quả khảo sát mới nhất của mình (SE1-26, UC-KS03).
     */
    com.se100.se100backend.dto.survey.SurveyResultResponse getMyLatestResult(User studentUser);

    /**
     * Sinh viên xem lịch sử các lần làm khảo sát của mình (SE1-26).
     */
    List<com.se100.se100backend.dto.survey.SurveyResultResponse> getMyResultsHistory(User studentUser);

    /**
     * Chuyên viên / Quản trị viên xem toàn bộ kết quả khảo sát của sinh viên với bộ lọc (SE1-26).
     */
    List<com.se100.se100backend.dto.survey.SurveyResultResponse> listAllResultsForStaff(
            User staffUser,
            Integer surveyId,
            com.se100.se100backend.enums.SurveyResultStatus status,
            String keyword);

    /**
     * Chuyên viên / Quản trị viên xem kết quả khảo sát của một sinh viên cụ thể (SE1-26).
     */
    List<com.se100.se100backend.dto.survey.SurveyResultResponse> getStudentResultsForCounselor(User staffUser, Integer studentId);

    /**
     * Xem chi tiết một phiếu kết quả khảo sát theo ID (SE1-26).
     */
    com.se100.se100backend.dto.survey.SurveyResultResponse getResultDetail(User user, Integer resultId);
}
