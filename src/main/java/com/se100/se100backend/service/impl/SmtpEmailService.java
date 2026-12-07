package com.se100.se100backend.service.impl;

import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
public class SmtpEmailService implements EmailService {

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String host;
    private final String from;

    public SmtpEmailService(ObjectProvider<JavaMailSender> mailSender,
                            @Value("${spring.mail.host:}") String host,
                            @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.host = host;
        this.from = from;
    }

    @Override
    public void sendRegistrationCode(String to, String code, int ttlMinutes) {
        if (!StringUtils.hasText(host)) {
            // shortcut: chưa cấu hình SMTP (MAIL_HOST) thì in mã ra log để dev thử luồng; production phải đặt MAIL_HOST
            log.warn("[DEV - chưa cấu hình MAIL_HOST] Mã xác minh đăng ký gửi tới {}: {}", to, code);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject("Mã xác minh tài khoản Hỗ trợ Tâm lý Sinh viên");
        message.setText("""
                Mã xác minh của bạn là: %s

                Mã có hiệu lực trong %d phút. Không chia sẻ mã này cho bất kỳ ai.
                Nếu bạn không yêu cầu đăng ký tài khoản, hãy bỏ qua email này.
                """.formatted(code, ttlMinutes));
        try {
            mailSender.getObject().send(message);
        } catch (MailException ex) {
            log.error("Gửi email xác minh tới {} thất bại: {}", to, ex.getMessage());
            throw new AppException(ErrorCode.EMAIL_SEND_FAILED);
        }
    }

    @Override
    public boolean sendEmergencyNotification(String to, String subject, String body) {
        if (!StringUtils.hasText(to)) {
            return false;
        }
        if (!StringUtils.hasText(host)) {
            log.warn("[DEV - chưa cấu hình MAIL_HOST] Email thông báo SOS gửi tới {}: {} | {}", to, subject, body);
            return true;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to.trim());
        message.setSubject(subject);
        message.setText(body);
        try {
            mailSender.getObject().send(message);
            return true;
        } catch (MailException ex) {
            log.warn("Gửi email thông báo SOS tới {} thất bại: {}", to, ex.getMessage());
            return false;
        }
    }
}
