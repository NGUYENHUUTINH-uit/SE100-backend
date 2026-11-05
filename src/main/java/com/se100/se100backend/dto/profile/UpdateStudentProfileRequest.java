package com.se100.se100backend.dto.profile;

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

    @Pattern(regexp = "^$|^\\+?[0-9]{9,15}$", message = "Số điện thoại không hợp lệ")
    String phoneNumber;

    @Size(max = 500, message = "Địa chỉ hiện tại tối đa 500 ký tự")
    String currentAddress;

    @Past(message = "Ngày sinh phải ở quá khứ")
    LocalDate dateOfBirth;

    @Size(max = 20, message = "Giới tính tối đa 20 ký tự")
    String gender;
}
