package com.mediconnect.api.dto;

/** Only ACTIVE accounts can sign in. */
public enum AccountStatus {
    PENDING,
    ACTIVE,
    REJECTED,
    DEACTIVATED
}
