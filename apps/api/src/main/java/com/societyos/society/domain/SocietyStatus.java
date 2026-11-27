package com.societyos.society.domain;

public enum SocietyStatus {
    PENDING,
    ACTIVE,
    SUSPENDED,
    EXPIRED,
    ARCHIVED;

    public boolean isActive() {
        return this == ACTIVE;
    }
}
