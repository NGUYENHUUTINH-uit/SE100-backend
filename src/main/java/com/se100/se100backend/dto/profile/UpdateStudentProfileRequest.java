package com.se100.se100backend.dto.profile;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UpdateStudentProfileRequest {

    @Pattern(regexp = "^$|^(\\+84|0)(3|5|7|8|9)[0-9]{8}$", message = "Số điện thoại di động không hợp lệ (phải gồm đúng 10 chữ số, đầu 03, 05, 07, 08, 09)")
    String phoneNumber;

    @Email(message = "Email cá nhân không đúng định dạng (ví dụ: name@gmail.com)")
    @Size(max = 255, message = "Email cá nhân tối đa 255 ký tự")
    String personalEmail;

    @Size(max = 500, message = "Địa chỉ hiện tại tối đa 500 ký tự")
    String currentAddress;

    @Past(message = "Ngày sinh phải ở quá khứ")
    LocalDate dateOfBirth;

    @Size(max = 20, message = "Giới tính tối đa 20 ký tự")
    String gender;
}
