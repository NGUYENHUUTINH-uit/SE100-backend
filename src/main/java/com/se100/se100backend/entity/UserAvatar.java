package com.se100.se100backend.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"User_Avatars\"")
public class UserAvatar {

    @Id
    @Column(name = "\"UserID\"")
    Integer userId;

    @Column(name = "\"ImageData\"", nullable = false)
    byte[] imageData;

    @Column(name = "\"ContentType\"", nullable = false, length = 50)
    String contentType;

    @Column(name = "\"UpdatedAt\"", nullable = false)
    LocalDateTime updatedAt;
}
