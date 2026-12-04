package com.se100.se100backend.controller;

import com.se100.se100backend.dto.contact.ContactInvitationResponse;
import com.se100.se100backend.dto.contact.InvitationCodeResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.GlobalExceptionHandler;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.security.*;
import com.se100.se100backend.service.ContactInvitationService;
import com.se100.se100backend.service.SharingPermissionService;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Chỉ STUDENT tạo được lời mời, chỉ CONTACT chấp nhận được lời mời (chạy SecurityConfig thật).
 */
@WebMvcTest({StudentContactController.class, ContactPortalController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
        JwtAccessDeniedHandler.class, GlobalExceptionHandler.class})
class ContactInvitationSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ContactInvitationService contactInvitationService;
    @MockitoBean
    private SharingPermissionService sharingPermissionService;
    @MockitoBean
    private SystemLogService systemLogService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;
    @MockitoBean
    private JpaMetamodelMappingContext jpaMetamodelMappingContext;

    private static final String INVITE_BODY = "{\"fullName\":\"Trần Văn C\",\"phoneNumber\":\"0912345678\",\"priority\":1}";

    private static RequestPostProcessor as(UserRole role) {
        User user = User.builder().userId(7).username("u7").role(role).status(UserStatus.ACTIVE).build();
        return authentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void studentCanInviteAndCodeIsNotCached() throws Exception {
        when(contactInvitationService.invite(any(), any())).thenReturn(InvitationCodeResponse.builder()
                .invitation(ContactInvitationResponse.builder().contactId(5).build()).code("123456").build());

        mockMvc.perform(post("/api/v1/students/me/contacts/invitations").with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON).content(INVITE_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.code").value("123456"));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CONTACT", "COUNSELOR", "ADMIN"})
    void onlyStudentsCanInvite(UserRole role) throws Exception {
        mockMvc.perform(post("/api/v1/students/me/contacts/invitations").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content(INVITE_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void inviteValidatesPriority() throws Exception {
        mockMvc.perform(post("/api/v1/students/me/contacts/invitations").with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"C\",\"phoneNumber\":\"0912345678\",\"priority\":3}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.priority").exists());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "COUNSELOR", "ADMIN"})
    void onlyContactsCanAcceptInvitations(UserRole role) throws Exception {
        mockMvc.perform(post("/api/v1/contacts/me/invitations/accept").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"invitationCode\":\"123456\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void contactAcceptRequiresSixDigitCode() throws Exception {
        mockMvc.perform(post("/api/v1/contacts/me/invitations/accept").with(as(UserRole.CONTACT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"invitationCode\":\"12ab\"}"))
                .andExpect(status().isBadRequest());

        when(contactInvitationService.acceptInvitation(any(), any())).thenReturn(List.of());
        mockMvc.perform(post("/api/v1/contacts/me/invitations/accept").with(as(UserRole.CONTACT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"invitationCode\":\"123456\"}"))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ Quyền nhận cảnh báo (SE1-22)

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CONTACT", "COUNSELOR", "ADMIN"})
    void onlyStudentsCanChangeAlertPermission(UserRole role) throws Exception {
        mockMvc.perform(put("/api/v1/students/me/contacts/5/alert-permission").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CONTACT", "COUNSELOR", "ADMIN"})
    void onlyStudentsCanRemoveContacts(UserRole role) throws Exception {
        mockMvc.perform(delete("/api/v1/students/me/contacts/5").with(as(role)))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCanRemoveContact() throws Exception {
        mockMvc.perform(delete("/api/v1/students/me/contacts/5").with(as(UserRole.STUDENT)))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(sharingPermissionService).removeContact(any(), eq(5));
    }

    @Test
    void alertPermissionRequiresEnabledFlag() throws Exception {
        mockMvc.perform(put("/api/v1/students/me/contacts/5/alert-permission").with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        when(sharingPermissionService.setAlertPermission(any(), eq(5), anyBoolean()))
                .thenReturn(ContactInvitationResponse.builder().contactId(5).alertPermission(true).build());
        mockMvc.perform(put("/api/v1/students/me/contacts/5/alert-permission").with(as(UserRole.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alertPermission").value(true));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CONTACT", "COUNSELOR", "ADMIN"})
    void onlyStudentsCanReadConsentHistory(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/students/me/contacts/5/consent-history").with(as(role)))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "COUNSELOR", "ADMIN"})
    void onlyContactsCanListLinkedStudents(UserRole role) throws Exception {
        mockMvc.perform(get("/api/v1/contacts/me/students").with(as(role)))
                .andExpect(status().isForbidden());
    }
}
