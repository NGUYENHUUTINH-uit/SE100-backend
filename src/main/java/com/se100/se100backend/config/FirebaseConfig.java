package com.se100.se100backend.config;

import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Cấu hình Firebase Admin SDK chỉ dùng cho FCM HTTP v1 (SE1-72).
 * Nếu thiếu biến môi trường FIREBASE_CREDENTIALS_PATH hoặc file chưa tồn tại (môi trường dev),
 * bean trả về null để Spring inject Optional.empty() vào FcmPushServiceImpl.
 */
@Slf4j
@Configuration
public class FirebaseConfig {

    private static final String APP_NAME = "se100-fcm";

    @Bean
    public FirebaseMessaging firebaseMessaging(
            @Value("${app.firebase.credentials-path:}") String credentialsPath
    ) {
        if (!StringUtils.hasText(credentialsPath)) {
            log.warn("[FCM] Chưa cấu hình FIREBASE_CREDENTIALS_PATH. Chế độ gửi FCM sẽ ở trạng thái chưa sẵn sàng (FAILED).");
            return null;
        }

        Path path = Path.of(credentialsPath.trim());
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            log.warn("[FCM] Không tìm thấy file credentials tại đường dẫn đã cấu hình. Chế độ gửi FCM tạm vô hiệu.");
            return null;
        }

        try (FileInputStream serviceAccount = new FileInputStream(path.toFile())) {
            FirebaseApp existing = FirebaseApp.getApps().stream()
                    .filter(app -> APP_NAME.equals(app.getName()))
                    .findFirst()
                    .orElse(null);

            FirebaseApp app = existing != null ? existing : FirebaseApp.initializeApp(
                    FirebaseOptions.builder()
                            .setCredentials(GoogleCredentials.fromStream(serviceAccount))
                            .setHttpTransport(new NetHttpTransport())
                            .build(),
                    APP_NAME
            );
            log.info("[FCM] Đã khởi tạo FirebaseMessaging (HTTP v1) thành công.");
            return FirebaseMessaging.getInstance(app);
        } catch (IOException ex) {
            log.warn("[FCM] Không đọc được file credentials Firebase: {}. Chế độ gửi FCM tạm vô hiệu.", ex.getMessage());
            return null;
        }
    }
}
