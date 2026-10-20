package com.se100.se100backend.service.impl;

import com.se100.se100backend.entity.DeviceToken;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.DevicePlatform;
import com.se100.se100backend.repository.DeviceTokenRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class DeviceTokenServiceImplTest {

    private final DeviceTokenRepository repository = mock(DeviceTokenRepository.class);
    private final DeviceTokenServiceImpl service = new DeviceTokenServiceImpl(repository);

    @Test
    void register_createsNewToken() {
        User user = User.builder().userId(1).build();
        when(repository.findByFcmToken("fcm")).thenReturn(Optional.empty());

        service.register(user, "fcm", DevicePlatform.IOS);

        ArgumentCaptor<DeviceToken> saved = ArgumentCaptor.forClass(DeviceToken.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(saved.getValue().getPlatform()).isEqualTo(DevicePlatform.IOS);
    }

    @Test
    void register_movesExistingTokenToNewUser() {
        User previous = User.builder().userId(1).build();
        User current = User.builder().userId(2).build();
        DeviceToken existing = DeviceToken.builder().tokenId(9).fcmToken("fcm").user(previous)
                .platform(DevicePlatform.ANDROID).build();
        when(repository.findByFcmToken("fcm")).thenReturn(Optional.of(existing));

        service.register(current, "fcm", DevicePlatform.ANDROID);

        assertThat(existing.getUser()).isSameAs(current);
        verify(repository).save(existing);
    }
}
