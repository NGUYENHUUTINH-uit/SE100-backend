package com.se100.se100backend.service.impl;

import com.se100.se100backend.dto.avatar.AvatarUploadResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.entity.UserAvatar;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.UserAvatarRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserAvatarServiceImplTest {

    @Mock private UserAvatarRepository userAvatarRepository;
    @Mock private UserRepository userRepository;
    @Mock private SystemLogService systemLogService;

    private UserAvatarServiceImpl service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new UserAvatarServiceImpl(userAvatarRepository, userRepository, systemLogService);
        user = User.builder().userId(7).username("admin").role(UserRole.ADMIN).status(UserStatus.ACTIVE).build();
    }

    private byte[] makePngBytes(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(40, 120, 200));
        g.fillRect(0, 0, w, h);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void uploadAvatar_normalizesRectangularPngTo256x256Jpeg() throws Exception {
        byte[] png = makePngBytes(400, 200);
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", png);
        when(userAvatarRepository.saveAndFlush(any(UserAvatar.class))).thenAnswer(inv -> inv.getArgument(0));

        AvatarUploadResponse res = service.uploadAvatar(user, file);

        assertThat(res.getAvatarUrl()).startsWith("/api/v1/users/7/avatar?v=");
        ArgumentCaptor<UserAvatar> cap = ArgumentCaptor.forClass(UserAvatar.class);
        verify(userAvatarRepository).saveAndFlush(cap.capture());
        assertThat(cap.getValue().getContentType()).isEqualTo("image/jpeg");
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(cap.getValue().getImageData()));
        assertThat(decoded.getWidth()).isEqualTo(256);
        assertThat(decoded.getHeight()).isEqualTo(256);
        verify(systemLogService).log(eq(user), eq("USER_AVATAR_UPDATE"), eq("User_Avatars"), eq(7), eq(LogResult.SUCCESS), anyString());
    }

    @Test
    void uploadAvatar_rejectsEmptyOrCorruptFile() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.png", "image/png", new byte[0]);
        assertThatThrownBy(() -> service.uploadAvatar(user, empty))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AVATAR_INVALID);

        MockMultipartFile garbage = new MockMultipartFile("file", "bad.txt", "text/plain", "not-an-image".getBytes());
        assertThatThrownBy(() -> service.uploadAvatar(user, garbage))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AVATAR_INVALID);
    }

    @Test
    void deleteAvatar_andGetActiveUserAvatar_workCleanly() {
        when(userAvatarRepository.existsById(7)).thenReturn(true);
        service.deleteAvatar(user);
        verify(userAvatarRepository).deleteById(7);
        verify(systemLogService).log(eq(user), eq("USER_AVATAR_DELETE"), eq("User_Avatars"), eq(7), eq(LogResult.SUCCESS), anyString());

        User deletedUser = User.builder().userId(7).build();
        deletedUser.setDeletedAt(java.time.LocalDateTime.now());
        when(userRepository.findById(7)).thenReturn(Optional.of(deletedUser));
        assertThat(service.getActiveUserAvatar(7)).isEmpty();
    }
}
