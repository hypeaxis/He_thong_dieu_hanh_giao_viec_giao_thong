package com.paul.work_order_backend.entity;

public enum WoStatus {
    WAITING_CD,
    WAITING_FT,
    IN_PROGRESS,
    PAUSED,
    PENDING_APPROVAL,
    CLOSED,
    REJECTED_BY_CD;

    public boolean isTerminal() {
        return this == CLOSED || this == REJECTED_BY_CD;
    }
}
