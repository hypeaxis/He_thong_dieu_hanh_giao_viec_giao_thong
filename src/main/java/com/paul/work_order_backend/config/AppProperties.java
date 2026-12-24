package com.paul.work_order_backend.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final Jwt jwt = new Jwt();
    private final Cors cors = new Cors();
    private final Storage storage = new Storage();
    private final Push push = new Push();
    private final Schedule schedule = new Schedule();
    private final Alarm alarm = new Alarm();
    private final Seed seed = new Seed();

    public Jwt getJwt() { return jwt; }
    public Cors getCors() { return cors; }
    public Storage getStorage() { return storage; }
    public Push getPush() { return push; }
    public Schedule getSchedule() { return schedule; }
    public Alarm getAlarm() { return alarm; }
    public Seed getSeed() { return seed; }

    public static class Jwt {
        private String secretBase64;
        private Duration accessTokenTtl = Duration.ofHours(8);
        private String issuer = "wo-backend";
        private String audience = "wo-api";

        public String getSecretBase64() { return secretBase64; }
        public void setSecretBase64(String secretBase64) { this.secretBase64 = secretBase64; }
        public Duration getAccessTokenTtl() { return accessTokenTtl; }
        public void setAccessTokenTtl(Duration accessTokenTtl) { this.accessTokenTtl = accessTokenTtl; }
        public String getIssuer() { return issuer; }
        public void setIssuer(String issuer) { this.issuer = issuer; }
        public String getAudience() { return audience; }
        public void setAudience(String audience) { this.audience = audience; }
    }

    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>();

        public List<String> getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins == null ? new ArrayList<>() : new ArrayList<>(allowedOrigins);
        }
    }

    public static class Storage {
        private String endpoint = "http://127.0.0.1:9000";
        private String publicEndpoint = "http://127.0.0.1:9000";
        private String bucket = "wo-demo";
        private String region = "us-east-1";
        private String accessKey;
        private String secretKey;
        private int presignTtlSeconds = 600;

        public String getEndpoint() { return endpoint; }
        public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
        public String getPublicEndpoint() { return publicEndpoint; }
        public void setPublicEndpoint(String publicEndpoint) { this.publicEndpoint = publicEndpoint; }
        public String getBucket() { return bucket; }
        public void setBucket(String bucket) { this.bucket = bucket; }
        public String getRegion() { return region; }
        public void setRegion(String region) { this.region = region; }
        public String getAccessKey() { return accessKey; }
        public void setAccessKey(String accessKey) { this.accessKey = accessKey; }
        public String getSecretKey() { return secretKey; }
        public void setSecretKey(String secretKey) { this.secretKey = secretKey; }
        public int getPresignTtlSeconds() { return presignTtlSeconds; }
        public void setPresignTtlSeconds(int presignTtlSeconds) { this.presignTtlSeconds = presignTtlSeconds; }
    }

    public static class Push {
        private String provider = "MOCK";
        private String firebaseProjectId;
        private String credentialsPath;
        private int workerThreads = 2;
        private int queueCapacity = 100;

        public String getProvider() { return provider; }
        public void setProvider(String provider) { this.provider = provider; }
        public String getFirebaseProjectId() { return firebaseProjectId; }
        public void setFirebaseProjectId(String firebaseProjectId) { this.firebaseProjectId = firebaseProjectId; }
        public String getCredentialsPath() { return credentialsPath; }
        public void setCredentialsPath(String credentialsPath) { this.credentialsPath = credentialsPath; }
        public int getWorkerThreads() { return workerThreads; }
        public void setWorkerThreads(int workerThreads) { this.workerThreads = workerThreads; }
        public int getQueueCapacity() { return queueCapacity; }
        public void setQueueCapacity(int queueCapacity) { this.queueCapacity = queueCapacity; }
    }

    public static class Schedule {
        private boolean enabled = false;
        private String zone = "Asia/Ho_Chi_Minh";
        private long scanDelayMs = 10000L;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getZone() { return zone; }
        public void setZone(String zone) { this.zone = zone; }
        public long getScanDelayMs() { return scanDelayMs; }
        public void setScanDelayMs(long scanDelayMs) { this.scanDelayMs = scanDelayMs; }
    }

    public static class Alarm {
        private boolean demoEnabled = false;

        public boolean isDemoEnabled() { return demoEnabled; }
        public void setDemoEnabled(boolean demoEnabled) { this.demoEnabled = demoEnabled; }
    }

    public static class Seed {
        private boolean enabled = false;
        private String adminPassword;
        private String cdPassword;
        private String ftaPassword;
        private String ftbPassword;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getAdminPassword() { return adminPassword; }
        public void setAdminPassword(String adminPassword) { this.adminPassword = adminPassword; }
        public String getCdPassword() { return cdPassword; }
        public void setCdPassword(String cdPassword) { this.cdPassword = cdPassword; }
        public String getFtaPassword() { return ftaPassword; }
        public void setFtaPassword(String ftaPassword) { this.ftaPassword = ftaPassword; }
        public String getFtbPassword() { return ftbPassword; }
        public void setFtbPassword(String ftbPassword) { this.ftbPassword = ftbPassword; }
    }
}
