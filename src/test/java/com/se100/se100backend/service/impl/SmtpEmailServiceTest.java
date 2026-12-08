package com.se100.se100backend.service.impl;

import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SmtpEmailServiceTest {

    @SuppressWarnings("unchecked")
    private final ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
    private final JavaMailSender sender = mock(JavaMailSender.class);

    @Test
    void withoutMailHostDoesNotSend() {
        new SmtpEmailService(provider, "", "no-reply@se100.local").sendRegistrationCode("a@gm.uit.edu.vn", "123456", 10);
        new SmtpEmailService(provider, "", "no-reply@se100.local", "bot@gmail.com")
                .sendPasswordResetCode("a@gm.uit.edu.vn", "654321", 5);

        verifyNoInteractions(provider);
    }

    @Test
    void sendsCodeToStudent() {
        when(provider.getObject()).thenReturn(sender);

        new SmtpEmailService(provider, "smtp.example.com", "no-reply@se100.local").sendRegistrationCode("a@gm.uit.edu.vn", "123456", 10);

        ArgumentCaptor<SimpleMailMessage> msg = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(msg.capture());
        assertThat(msg.getValue().getFrom()).isEqualTo("no-reply@se100.local");
        assertThat(msg.getValue().getTo()).containsExactly("a@gm.uit.edu.vn");
        assertThat(msg.getValue().getText()).contains("123456").contains("10 phút");
    }

    @Test
    void sendsPasswordResetCodeAndResolvesFromToGmailUsernameWhenUsingLocalDefault() {
        when(provider.getObject()).thenReturn(sender);

        new SmtpEmailService(provider, "smtp.gmail.com", "no-reply@se100.local", "support.team@gmail.com")
                .sendPasswordResetCode(" 21520001@gm.uit.edu.vn ", "654321", 5);

        ArgumentCaptor<SimpleMailMessage> msg = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(msg.capture());
        assertThat(msg.getValue().getFrom()).isEqualTo("support.team@gmail.com");
        assertThat(msg.getValue().getTo()).containsExactly("21520001@gm.uit.edu.vn");
        assertThat(msg.getValue().getSubject()).contains("khôi phục mật khẩu");
        assertThat(msg.getValue().getText()).contains("654321").contains("5 phút");
    }

    @Test
    void customFromOverridesUsername() {
        when(provider.getObject()).thenReturn(sender);

        new SmtpEmailService(provider, "smtp.gmail.com", "noreply@uit.edu.vn", "support.team@gmail.com")
                .sendPasswordResetCode("a@gm.uit.edu.vn", "999888", 5);

        ArgumentCaptor<SimpleMailMessage> msg = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(msg.capture());
        assertThat(msg.getValue().getFrom()).isEqualTo("noreply@uit.edu.vn");
    }

    @Test
    void mailServerFailureBecomesEmailSendFailed() {
        when(provider.getObject()).thenReturn(sender);
        doThrow(new MailSendException("down")).when(sender).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> new SmtpEmailService(provider, "smtp.example.com", "x@y.z")
                .sendRegistrationCode("a@gm.uit.edu.vn", "123456", 10))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.EMAIL_SEND_FAILED);

        assertThatThrownBy(() -> new SmtpEmailService(provider, "smtp.example.com", "x@y.z")
                .sendPasswordResetCode("a@gm.uit.edu.vn", "654321", 5))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.EMAIL_SEND_FAILED);
    }
}
