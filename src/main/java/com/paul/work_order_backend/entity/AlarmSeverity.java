package com.paul.work_order_backend.entity;

public enum AlarmSeverity {
    CRITICAL(Priority.P1),
    MAJOR(Priority.P2),
    MINOR(Priority.P3),
    WARNING(Priority.P4);

    private final Priority priority;

    AlarmSeverity(Priority priority) {
        this.priority = priority;
    }

    public Priority toPriority() {
        return priority;
    }
}
