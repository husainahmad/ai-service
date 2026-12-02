package com.harmoni.pos.ai.domain;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Authenticated caller identity derived from the gateway headers. The browser
 * never supplies this; the gateway parses the bearer token and injects the
 * headers, so permissions and scopes here are trusted.
 */
public record CallerIdentity(String username, String roles, String permissions, String scopes) {

    public CallerIdentity {
        username = normalize(username);
        roles = normalize(roles);
        permissions = normalize(permissions);
        scopes = normalize(scopes);
    }

    public boolean isPresent() {
        return username != null && !username.isBlank();
    }

    public Set<String> permissionSet() {
        return split(permissions);
    }

    public boolean hasPermission(String permission) {
        if (permission == null || permission.isBlank()) {
            return true;
        }
        return permissionSet().contains(permission);
    }

    private static Set<String> split(String csv) {
        if (csv == null || csv.isBlank()) {
            return Set.of();
        }
        return new LinkedHashSet<>(Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList());
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
