package com.paul.work_order_backend.integration.push;

public interface PushGateway {

    record PushSendResult(PushOutcome outcome, String errorCode) {
    }

    String mode();

    PushSendResult send(PushMessage message);
}
