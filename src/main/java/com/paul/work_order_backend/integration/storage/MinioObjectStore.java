package com.paul.work_order_backend.integration.storage;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.config.AppProperties;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.Signer;
import io.minio.StatObjectArgs;
import io.minio.Time;
import io.minio.Utils;
import io.minio.errors.ErrorResponseException;
import io.minio.Http;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.RequestBody;
import org.springframework.stereotype.Component;

@Component
public class MinioObjectStore implements ObjectStore {

    private final AppProperties.Storage storage;
    private final MinioClient internalClient;
    private final MinioClient publicSigningClient;

    public MinioObjectStore(AppProperties properties) {
        this.storage = properties.getStorage();
        this.internalClient = buildClient(storage.getEndpoint());
        this.publicSigningClient = storage.getEndpoint().equals(storage.getPublicEndpoint())
                ? this.internalClient
                : buildClient(storage.getPublicEndpoint());
    }

    private MinioClient buildClient(String endpoint) {
        return MinioClient.builder()
                .endpoint(endpoint)
                .region(storage.getRegion())
                .credentials(
                        storage.getAccessKey() != null ? storage.getAccessKey() : "",
                        storage.getSecretKey() != null ? storage.getSecretKey() : ""
                )
                .build();
    }

    @Override
    public String presignPut(String objectKey, String contentType, Duration ttl) {
        try {
            // Not getPresignedObjectUrl: it signs the host only, so a PUT with another Content-Type would be accepted
            HttpUrl url = HttpUrl.get(storage.getPublicEndpoint()).newBuilder()
                    .addPathSegment(storage.getBucket())
                    .addPathSegments(objectKey)
                    .build();
            Request request = new Request.Builder()
                    .url(url)
                    .method("PUT", RequestBody.create(new byte[0]))
                    .header("Host", Utils.getHostHeader(url))
                    .header("Content-Type", contentType)
                    .header("X-Amz-Date", ZonedDateTime.now(Time.UTC).format(Time.AMZ_DATE_FORMAT))
                    .build();
            return Signer.presignV4(request, storage.getRegion(), storage.getAccessKey(), storage.getSecretKey(),
                    (int) Math.min(600, ttl.toSeconds())).toString();
        } catch (Exception ex) {
            throw ApiException.serviceUnavailable(ErrorCode.STORAGE_UNAVAILABLE,
                    "Không thể ký URL tải ảnh lên.");
        }
    }

    @Override
    public String presignGet(String objectKey, Duration ttl) {
        try {
            return publicSigningClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Http.Method.GET)
                            .bucket(storage.getBucket())
                            .object(objectKey)
                            .expiry((int) Math.min(600, ttl.toSeconds()), TimeUnit.SECONDS)
                            .build()
            );
        } catch (Exception ex) {
            throw ApiException.serviceUnavailable(ErrorCode.STORAGE_UNAVAILABLE,
                    "Không thể ký URL đọc ảnh.");
        }
    }

    @Override
    public byte[] readBounded(String objectKey, int maxBytes) {
        try (InputStream is = internalClient.getObject(
                GetObjectArgs.builder()
                        .bucket(storage.getBucket())
                        .object(objectKey)
                        .build())) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while ((n = is.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                            "Kích thước tệp vượt quá giới hạn khai báo.");
                }
                baos.write(buf, 0, n);
            }
            return baos.toByteArray();
        } catch (ApiException ex) {
            throw ex;
        } catch (ErrorResponseException ex) {
            if ("NoSuchKey".equalsIgnoreCase(ex.errorResponse().code())) {
                throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                        "Ảnh chưa được tải lên kho lưu trữ.");
            }
            throw ApiException.serviceUnavailable(ErrorCode.STORAGE_UNAVAILABLE,
                    "Lỗi khi đọc ảnh từ kho lưu trữ.");
        } catch (Exception ex) {
            throw ApiException.serviceUnavailable(ErrorCode.STORAGE_UNAVAILABLE,
                    "Kho lưu trữ ảnh tạm thời không khả dụng.");
        }
    }

    @Override
    public void putObject(String objectKey, byte[] content, String contentType) {
        try (ByteArrayInputStream bais = new ByteArrayInputStream(content)) {
            internalClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(storage.getBucket())
                            .object(objectKey)
                            .stream(bais, (long) content.length, -1L)
                            .contentType(contentType)
                            .build()
            );
        } catch (Exception ex) {
            throw ApiException.serviceUnavailable(ErrorCode.STORAGE_UNAVAILABLE,
                    "Không thể lưu ảnh bằng chứng cố định.");
        }
    }

    @Override
    public long statSize(String objectKey) {
        try {
            return internalClient.statObject(
                    StatObjectArgs.builder()
                            .bucket(storage.getBucket())
                            .object(objectKey)
                            .build()
            ).size();
        } catch (Exception ex) {
            throw ApiException.serviceUnavailable(ErrorCode.STORAGE_UNAVAILABLE,
                    "Không thể xác minh metadata ảnh đã lưu.");
        }
    }

    @Override
    public void deleteQuietly(String objectKey) {
        try {
            internalClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket(storage.getBucket())
                            .object(objectKey)
                            .build()
            );
        } catch (Exception ignored) {
            // Best-effort cleanup
        }
    }
}
