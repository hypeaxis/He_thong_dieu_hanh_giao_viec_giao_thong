package com.paul.work_order_backend.entity;

public enum Priority {
    P1(1),
    P2(2),
    P3(3),
    P4(4);

    private final int rank;

    Priority(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }

    public boolean isHigherThan(Priority other) {
        return this.rank < other.rank;
    }
}
