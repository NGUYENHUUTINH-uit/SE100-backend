package com.se100.se100backend.dto;

/**
 * Chính sách mật khẩu dùng chung cho đăng ký và đổi mật khẩu (giới hạn 72 ký tự của bcrypt).
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 72;
    public static final String LENGTH_MESSAGE = "Mật khẩu phải từ 8 đến 72 ký tự";
    public static final String REGEX = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$";
    public static final String REGEX_MESSAGE = "Mật khẩu phải có ít nhất 1 chữ hoa, 1 chữ thường và 1 chữ số";

    private PasswordPolicy() {
    }
}
