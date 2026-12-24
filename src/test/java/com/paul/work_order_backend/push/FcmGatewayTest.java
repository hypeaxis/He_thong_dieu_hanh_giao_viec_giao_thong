package com.paul.work_order_backend.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.paul.work_order_backend.config.AppProperties;
import com.paul.work_order_backend.integration.push.FcmPushGateway;
import com.paul.work_order_backend.integration.push.PushGatewayConfig;
import com.paul.work_order_backend.integration.push.PushMessage;
import com.paul.work_order_backend.integration.push.PushOutcome;
import com.paul.work_order_backend.integration.push.PushType;
import java.time.Clock;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FcmGatewayTest {

    private PushMessage sampleMessage() {
        return new PushMessage(
                "trace-1", 10L, PushType.ASSIGNED, 101L, 31L, 51L,
                "install-a", "bind-1", "fake-token",
                "WO-000101 [P2]", "Mất nguồn BTS",
                Map.of("type", "ASSIGNED", "ticketId", "101", "eventId", "10", "woCode", "WO-000101", "priority", "P2")
        );
    }

    @Test
    void q26_stubShouldMapAcceptedUnregisteredAndOtherErrors() {
        FcmPushGateway okGateway = new FcmPushGateway(msg -> "projects/demo/messages/1");
        var okRes = okGateway.send(sampleMessage());
        assertThat(okRes.outcome()).isEqualTo(PushOutcome.PROVIDER_ACCEPTED);

        FirebaseMessagingException unregEx = mock(FirebaseMessagingException.class);
        when(unregEx.getMessagingErrorCode()).thenReturn(MessagingErrorCode.UNREGISTERED);
        FcmPushGateway unregGateway = new FcmPushGateway(msg -> { throw unregEx; });
        var unregRes = unregGateway.send(sampleMessage());
        assertThat(unregRes.outcome()).isEqualTo(PushOutcome.UNREGISTERED);
        assertThat(unregRes.errorCode()).isEqualTo("UNREGISTERED");

        FirebaseMessagingException quotaEx = mock(FirebaseMessagingException.class);
        when(quotaEx.getMessagingErrorCode()).thenReturn(MessagingErrorCode.QUOTA_EXCEEDED);
        FcmPushGateway quotaGateway = new FcmPushGateway(msg -> { throw quotaEx; });
        var quotaRes = quotaGateway.send(sampleMessage());
        assertThat(quotaRes.outcome()).isEqualTo(PushOutcome.FAILED);
        assertThat(quotaRes.errorCode()).isEqualTo("QUOTA_EXCEEDED");
    }

    @Test
    void fcmModeMustFailFastWhenCredentialsMissing() {
        AppProperties props = new AppProperties();
        props.getPush().setProvider("FCM");
        PushGatewayConfig cfg = new PushGatewayConfig();
        assertThatThrownBy(() -> cfg.pushGateway(props, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("FIREBASE_PROJECT_ID");
    }
}
