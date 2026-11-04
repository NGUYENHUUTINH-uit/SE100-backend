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

        verifyNoInteractions(provider);
    }

    @Test
    void sendsCodeToStudent() {
        when(provider.getObject()).thenReturn(sender);

        new SmtpEmailService(provider, "smtp.example.com", "no-reply@se100.local").sendRegistrationCode("a@gm.uit.edu.vn", "123456", 10);

        ArgumentCaptor<SimpleMailMessage> msg = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(msg.capture());
        assertThat(msg.getValue().getTo()).containsExactly("a@gm.uit.edu.vn");
        assertThat(msg.getValue().getText()).contains("123456").contains("10 phút");
    }

    @Test
    void mailServerFailureBecomesEmailSendFailed() {
        when(provider.getObject()).thenReturn(sender);
        doThrow(new MailSendException("down")).when(sender).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> new SmtpEmailService(provider, "smtp.example.com", "x@y.z")
                .sendRegistrationCode("a@gm.uit.edu.vn", "123456", 10))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode()).isEqualTo(ErrorCode.EMAIL_SEND_FAILED);
    }
}
