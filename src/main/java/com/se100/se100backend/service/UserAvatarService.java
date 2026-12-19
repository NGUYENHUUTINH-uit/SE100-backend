package com.se100.se100backend.service;

import com.se100.se100backend.dto.avatar.AvatarUploadResponse;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.entity.UserAvatar;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public interface UserAvatarService {

    AvatarUploadResponse uploadAvatar(User user, MultipartFile file);

    void deleteAvatar(User user);

    Optional<UserAvatar> getActiveUserAvatar(Integer userId);

    String resolveAvatarUrl(Integer userId);

    Map<Integer, String> resolveAvatarUrls(Collection<Integer> userIds);
}
