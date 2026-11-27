package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.DeviceToken;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.DevicePlatform;
import com.se100.se100backend.repository.DeviceTokenRepository;
import com.se100.se100backend.service.DeviceTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DeviceTokenServiceImpl implements DeviceTokenService {

    private final DeviceTokenRepository deviceTokenRepository;

    @Override
    @Transactional
    public void register(User user, String fcmToken, DevicePlatform platform) {
        DeviceToken deviceToken = deviceTokenRepository.findByFcmToken(fcmToken)
                .orElseGet(() -> DeviceToken.builder().fcmToken(fcmToken).build());
        deviceToken.setUser(user);
        deviceToken.setPlatform(platform);
        deviceTokenRepository.save(deviceToken);
    }

    @Override
    @Transactional
    public void unregister(Integer userId, String fcmToken) {
        deviceTokenRepository.deleteByFcmTokenAndUserId(fcmToken, userId);
    }

    @Override
    @Transactional
    public void deleteInvalidToken(String fcmToken) {
        deviceTokenRepository.deleteByFcmToken(fcmToken);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeviceToken> findByUserId(Integer userId) {
        return deviceTokenRepository.findByUserUserId(userId);
    }
}
