package com.paul.work_order_backend.integration.push;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.paul.work_order_backend.config.AppProperties;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PushGatewayConfig {

    @Bean
    public PushGateway pushGateway(AppProperties properties, Clock clock) {
        String raw = properties.getPush().getProvider();
        String provider = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if ("MOCK".equals(provider)) {
            return new RecordingPushGateway(clock);
        }
        if ("FCM".equals(provider)) {
            String projectId = properties.getPush().getFirebaseProjectId();
            String credPath = properties.getPush().getCredentialsPath();
            if (projectId == null || projectId.isBlank() || credPath == null || credPath.isBlank()) {
                throw new IllegalStateException(
                        "PUSH_PROVIDER=FCM requires both FIREBASE_PROJECT_ID and GOOGLE_APPLICATION_CREDENTIALS.");
            }
            Path path = Path.of(credPath.trim());
            if (!Files.isRegularFile(path)) {
                throw new IllegalStateException(
                        "GOOGLE_APPLICATION_CREDENTIALS file does not exist or is not readable.");
            }
            try (FileInputStream fis = new FileInputStream(path.toFile())) {
                GoogleCredentials credentials = GoogleCredentials.fromStream(fis);
                FirebaseOptions options = FirebaseOptions.builder()
                        .setCredentials(credentials)
                        .setProjectId(projectId.trim())
                        .build();
                FirebaseApp app = FirebaseApp.getApps().stream()
                        .filter(a -> "wo-fcm".equals(a.getName()))
                        .findFirst()
                        .orElseGet(() -> FirebaseApp.initializeApp(options, "wo-fcm"));
                return new FcmPushGateway(FirebaseMessaging.getInstance(app));
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to initialize Firebase Admin SDK for FCM.", ex);
            }
        }
        throw new IllegalStateException("Unsupported PUSH_PROVIDER '" + raw + "'. Allowed values: MOCK, FCM.");
    }
}
