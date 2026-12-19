package com.se100.se100backend.service.impl;

import com.se100.se100backend.config.TimeConfig;
import com.se100.se100backend.dto.avatar.AvatarUploadResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.entity.UserAvatar;
import com.se100.se100backend.enums.LogResult;
import com.se100.se100backend.exception.AppException;
import com.se100.se100backend.exception.ErrorCode;
import com.se100.se100backend.repository.UserAvatarRepository;
import com.se100.se100backend.repository.UserRepository;
import com.se100.se100backend.service.SystemLogService;
import com.se100.se100backend.service.UserAvatarService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserAvatarServiceImpl implements UserAvatarService {

    static final long MAX_BYTES = 5L * 1024L * 1024L;
    static final int AVATAR_SIZE = 256;
    static final String CONTENT_TYPE_JPEG = "image/jpeg";
    static final String ACTION_UPDATE = "USER_AVATAR_UPDATE";
    static final String ACTION_DELETE = "USER_AVATAR_DELETE";

    private final UserAvatarRepository userAvatarRepository;
    private final UserRepository userRepository;
    private final SystemLogService systemLogService;

    @Override
    @Transactional
    public AvatarUploadResponse uploadAvatar(User user, MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new AppException(ErrorCode.AVATAR_INVALID);
        }

        byte[] normalizedJpeg = processToSquareJpeg(file);
        LocalDateTime now = LocalDateTime.now(TimeConfig.DEFAULT_ZONE);

        UserAvatar avatar = UserAvatar.builder()
                .userId(user.getUserId())
                .imageData(normalizedJpeg)
                .contentType(CONTENT_TYPE_JPEG)
                .updatedAt(now)
                .build();
        userAvatarRepository.saveAndFlush(avatar);

        systemLogService.log(user, ACTION_UPDATE, "User_Avatars", user.getUserId(), LogResult.SUCCESS,
                "Cập nhật ảnh đại diện (" + normalizedJpeg.length + " bytes)");

        return AvatarUploadResponse.builder()
                .avatarUrl(formatAvatarUrl(user.getUserId(), now))
                .build();
    }

    @Override
    @Transactional
    public void deleteAvatar(User user) {
        if (userAvatarRepository.existsById(user.getUserId())) {
            userAvatarRepository.deleteById(user.getUserId());
            systemLogService.log(user, ACTION_DELETE, "User_Avatars", user.getUserId(), LogResult.SUCCESS,
                    "Xóa ảnh đại diện");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserAvatar> getActiveUserAvatar(Integer userId) {
        if (userId == null) {
            return Optional.empty();
        }
        Optional<User> userOpt = userRepository.findById(userId).filter(u -> u.getDeletedAt() == null);
        if (userOpt.isEmpty()) {
            return Optional.empty();
        }
        return userAvatarRepository.findById(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public String resolveAvatarUrl(Integer userId) {
        if (userId == null) {
            return null;
        }
        return userAvatarRepository.findStampByUserId(userId)
                .map(stamp -> formatAvatarUrl(stamp.getUserId(), stamp.getUpdatedAt()))
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Integer, String> resolveAvatarUrls(Collection<Integer> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<Integer> cleaned = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (cleaned.isEmpty()) {
            return Map.of();
        }
        Map<Integer, String> map = new HashMap<>();
        for (UserAvatarRepository.AvatarStamp stamp : userAvatarRepository.findStampsByUserIdIn(cleaned)) {
            map.put(stamp.getUserId(), formatAvatarUrl(stamp.getUserId(), stamp.getUpdatedAt()));
        }
        return map;
    }

    static String formatAvatarUrl(Integer userId, LocalDateTime updatedAt) {
        long version = updatedAt != null
                ? updatedAt.atZone(TimeConfig.DEFAULT_ZONE).toInstant().toEpochMilli()
                : System.currentTimeMillis();
        return "/api/v1/users/" + userId + "/avatar?v=" + version;
    }

    private byte[] processToSquareJpeg(MultipartFile file) {
        try {
            byte[] raw = file.getBytes();
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(raw));
            if (source == null || source.getWidth() <= 0 || source.getHeight() <= 0) {
                throw new AppException(ErrorCode.AVATAR_INVALID);
            }

            int width = source.getWidth();
            int height = source.getHeight();
            int cropSize = Math.min(width, height);
            int cropX = (width - cropSize) / 2;
            int cropY = (height - cropSize) / 2;

            BufferedImage output = new BufferedImage(AVATAR_SIZE, AVATAR_SIZE, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = output.createGraphics();
            try {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, AVATAR_SIZE, AVATAR_SIZE);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.drawImage(source, 0, 0, AVATAR_SIZE, AVATAR_SIZE,
                        cropX, cropY, cropX + cropSize, cropY + cropSize, null);
            } finally {
                g.dispose();
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(output, "jpg", out)) {
                throw new AppException(ErrorCode.AVATAR_INVALID);
            }
            return out.toByteArray();
        } catch (AppException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            log.warn("Không thể đọc/chuyển đổi ảnh đại diện: {}", ex.getMessage());
            throw new AppException(ErrorCode.AVATAR_INVALID);
        }
    }
}
