/*
 * Vai trò: diễn giải chính xác accessPolicy đã có trên 74 API.
 * Role phải đến từ introspection, không tin role từ JWT/header.
 */
package com.libhub.gateway.security;

import java.util.Set;

enum AccessPolicy {
    PUBLIC(),
    AUTHENTICATED(),
    READER("READER"),
    LIBRARIAN("LIBRARIAN"),
    ADMIN("ADMIN"),
    LIBRARIAN_OR_ADMIN("LIBRARIAN", "ADMIN"),
    READER_OR_LIBRARIAN("READER", "LIBRARIAN"),
    READER_OR_LIBRARIAN_OR_ADMIN("READER", "LIBRARIAN", "ADMIN");

    private final Set<String> acceptedRoles;

    AccessPolicy(String... roles) {
        this.acceptedRoles = Set.of(roles);
    }

    static AccessPolicy fromMetadata(Object metadata) {
        if (!(metadata instanceof String value)) {
            throw new GatewaySecurityException(GatewaySecurityException.Reason.SERVICE_UNAVAILABLE);
        }
        try {
            return valueOf(value);
        } catch (IllegalArgumentException ex) {
            // Route thiếu/sai chính sách không bao giờ mặc định là PUBLIC.
            throw new GatewaySecurityException(GatewaySecurityException.Reason.SERVICE_UNAVAILABLE);
        }
    }

    boolean allows(Set<String> currentRoles) {
        return this == PUBLIC || this == AUTHENTICATED
                || currentRoles.stream().anyMatch(acceptedRoles::contains);
    }
}
