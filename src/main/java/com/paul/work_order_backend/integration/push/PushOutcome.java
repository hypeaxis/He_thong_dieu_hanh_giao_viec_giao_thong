package com.paul.work_order_backend.integration.push;

public enum PushOutcome {
    RECORDED,
    QUEUED,
    PROVIDER_ACCEPTED,
    FAILED,
    NO_TARGET,
    SKIPPED_STALE,
    UNREGISTERED
}
