package com.se100.se100backend.service.impl;

import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
public class SmtpEmailService implements EmailService {

    private static final String DEFAULT_LOCAL_FROM = "no-reply@se100.local";

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String host;
    private final String from;
    private final String username;

    @Autowired
    public SmtpEmailService(ObjectProvider<JavaMailSender> mailSender,
                            @Value("${spring.mail.host:}") String host,
                            @Value("${app.mail.from:no-reply@se100.local}") String from,
                            @Value("${spring.mail.username:}") String username) {
        this.mailSender = mailSender;
        this.host = host;
        this.from = from;
        this.username = username;
    }

    public SmtpEmailService(ObjectProvider<JavaMailSender> mailSender,
                            String host,
                            String from) {
        this(mailSender, host, from, "");
    }

    @Override
    public void sendRegistrationCode(String to, String code, int ttlMinutes) {
        String subject = "Mã xác minh tài khoản Hỗ trợ Tâm lý Sinh viên";
        String body = """
                Mã xác minh của bạn là: %s

                Mã có hiệu lực trong %d phút. Không chia sẻ mã này cho bất kỳ ai.
                Nếu bạn không yêu cầu đăng ký tài khoản, hãy bỏ qua email này.
                """.formatted(code, ttlMinutes);
        sendOtpEmail(to, subject, body, "Mã xác minh đăng ký", code);
    }

    @Override
    public void sendPasswordResetCode(String to, String code, int ttlMinutes) {
        String subject = "Mã OTP khôi phục mật khẩu - Hỗ trợ Tâm lý Sinh viên";
        String body = """
                Mã OTP đặt lại mật khẩu của bạn là: %s

                Mã có hiệu lực trong %d phút. Tuyệt đối không chia sẻ mã này cho bất kỳ ai, kể cả cán bộ hỗ trợ hay nhân viên nhà trường.
                Nếu bạn không yêu cầu khôi phục mật khẩu, hãy bỏ qua email này và kiểm tra lại bảo mật tài khoản.
                """.formatted(code, ttlMinutes);
        sendOtpEmail(to, subject, body, "Mã OTP khôi phục mật khẩu", code);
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
        message.setFrom(resolveFrom());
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

    private void sendOtpEmail(String to, String subject, String body, String devLabel, String code) {
        if (!StringUtils.hasText(host)) {
            // shortcut: chưa cấu hình SMTP (MAIL_HOST) thì in mã ra log để dev thử luồng; production phải đặt MAIL_HOST
            log.warn("[DEV - chưa cấu hình MAIL_HOST] {} gửi tới {}: {}", devLabel, to, code);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(resolveFrom());
        message.setTo(to.trim());
        message.setSubject(subject);
        message.setText(body);
        try {
            mailSender.getObject().send(message);
        } catch (MailException ex) {
            log.error("Gửi {} tới {} thất bại: {}", devLabel.toLowerCase(), to, ex.getMessage());
            throw new AppException(ErrorCode.EMAIL_SEND_FAILED);
        }
    }

    /** Gmail SMTP thường từ chối/đánh spam địa chỉ giả mặc định no-reply@se100.local: ưu tiên MAIL_USERNAME nếu MAIL_FROM giữ mặc định */
    private String resolveFrom() {
        if (StringUtils.hasText(from)) {
            String trimmedFrom = from.trim();
            if (DEFAULT_LOCAL_FROM.equalsIgnoreCase(trimmedFrom) && StringUtils.hasText(username)) {
                return username.trim();
            }
            return trimmedFrom;
        }
        if (StringUtils.hasText(username)) {
            return username.trim();
        }
        return DEFAULT_LOCAL_FROM;
    }
}
