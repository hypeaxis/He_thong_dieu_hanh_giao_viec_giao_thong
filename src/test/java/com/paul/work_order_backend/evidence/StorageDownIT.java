package com.paul.work_order_backend.evidence;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.integration.storage.ObjectStore;
import com.paul.work_order_backend.support.AppInstance;
import com.paul.work_order_backend.support.TcpProxy;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.config.BeanPostProcessor;
import tools.jackson.databind.JsonNode;

/**
 * Q29: Redis or MinIO is away. The application reaches both through a proxy in this test, so its real adapters fail while
 * the shared containers keep running.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StorageDownIT {

    /** Signing needs no network, so a failure to sign has to be faked. */
    private static final class FailingSigner implements BeanPostProcessor {
        private final Set<String> keys = ConcurrentHashMap.newKeySet();

        @Override
        public Object postProcessAfterInitialization(Object bean, String beanName) {
            if (!(bean instanceof ObjectStore real)) {
                return bean;
            }
            return Proxy.newProxyInstance(ObjectStore.class.getClassLoader(), new Class<?>[] {ObjectStore.class}, (p, method, args) -> {
                if (method.getName().equals("presignGet") && keys.contains((String) args[0])) {
                    throw ApiException.serviceUnavailable(ErrorCode.STORAGE_UNAVAILABLE, "test: cannot sign");
                }
                try {
                    return method.invoke(real, args);
                } catch (InvocationTargetException ex) {
                    throw ex.getCause();
                }
            });
        }
    }

    private final FailingSigner signer = new FailingSigner();
    private TcpProxy redis;
    private TcpProxy minio;
    private AppInstance app;
    private WoApi api;
    private Actor ft;
    private byte[] jpeg;

    @BeforeAll
    void startBehindProxies() throws Exception {
        redis = new TcpProxy(6379);
        minio = new TcpProxy(9000);
        app = AppInstance.start(Map.of("spring.data.redis.port", redis.port(),
                "app.storage.endpoint", "http://127.0.0.1:" + minio.port()), signer);
        api = app.api();
        ft = api.newFtWithDevice("a");
        jpeg = WoApi.image("jpg", 320, 240);
    }

    @AfterAll
    void stop() throws Exception {
        if (api != null) {
            api.close();
        }
        if (app != null) {
            app.close();
        }
        redis.close();
        minio.close();
    }

    @Test
    void q29_redisDown() throws Exception {
        textPassesAndImagesGet503While(redis);
    }

    @Test
    void q29_minioDown() throws Exception {
        textPassesAndImagesGet503While(minio);
    }

    private void textPassesAndImagesGet503While(TcpProxy service) throws Exception {
        long withImage = api.acceptedTicket(ft);
        long textOnly = api.acceptedTicket(ft);
        String submit = "\"description\":\"Kèm chữ\"," + WoApi.keys(api.upload(ft, withImage, 3, jpeg));
        String before = api.state(withImage);
        service.down();
        try {
            api.command(ft, textOnly, "complete", 3, "\"description\":\"Chỉ chữ\"").ok(200);
            api.command(ft, withImage, "complete", 3, submit).fails(503, "STORAGE_UNAVAILABLE");
            assertThat(api.state(withImage)).as("nothing submitted, not even the text").isEqualTo(before);
            if (service == redis) {
                api.askUpload(ft, withImage, 3, WoApi.file("image/jpeg", 100)).fails(503, "STORAGE_UNAVAILABLE");
            }
            JsonNode shown = api.detail(api.cd(), textOnly).ok(200);
            assertThat(shown.path("evidences").get(0).path("description").asString()).isEqualTo("Chỉ chữ");
        } finally {
            service.up();
        }
        if (service == redis) {
            // The Redis client reconnects by itself, with growing pauses; the submit below is sent once, after that
            long deadline = System.nanoTime() + 40_000_000_000L;
            while (api.askUpload(ft, withImage, 3, WoApi.file("image/jpeg", 100)).status() != 200) {
                assertThat(System.nanoTime()).as("Redis client did not reconnect in 40 s").isLessThan(deadline);
                Thread.sleep(200);
            }
        }
        api.command(ft, withImage, "complete", 3, submit).ok(200);
    }

    @Test
    void q29_t03MarksEachImageItCannotSign() throws Exception {
        long id = api.acceptedTicket(ft);
        api.command(ft, id, "complete", 3, "\"description\":\"Hai ảnh\"," + WoApi.keys(api.upload(ft, id, 3, jpeg),
                api.upload(ft, id, 3, jpeg))).ok(200);
        JsonNode images = images(id);
        String first = images.get(0).path("objectKey").asString();
        String second = images.get(1).path("objectKey").asString();
        signer.keys.add(first);
        images = images(id);
        assertUnavailable(images.get(0), first);
        assertThat(images.get(1).path("errorCode").isNull()).isTrue();
        assertThat(api.get(images.get(1).path("getUrl").asString()).body()).isEqualTo(jpeg);
        signer.keys.add(second);
        images = images(id);
        assertUnavailable(images.get(0), first);
        assertUnavailable(images.get(1), second);
        signer.keys.clear();
        assertThat(images(id).get(0).path("getUrl").isNull()).as("back to normal").isFalse();
    }

    private JsonNode images(long id) throws Exception {
        JsonNode evidence = api.detail(api.cd(), id).ok(200).path("evidences").get(0);
        assertThat(evidence.path("description").asString()).isEqualTo("Hai ảnh");
        assertThat(evidence.path("images").size()).isEqualTo(2);
        return evidence.path("images");
    }

    private static void assertUnavailable(JsonNode image, String key) {
        assertThat(image.path("objectKey").asString()).isEqualTo(key);
        assertThat(image.path("errorCode").asString()).isEqualTo("STORAGE_UNAVAILABLE");
        assertThat(image.path("getUrl").isNull()).isTrue();
        assertThat(image.path("expiresAt").isNull()).isTrue();
    }
}
