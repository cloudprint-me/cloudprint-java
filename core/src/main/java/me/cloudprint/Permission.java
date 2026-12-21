package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Shared OAuth scopes and Developer Application permissions. */
public enum Permission {
    AGENTS_READ("agents:read"),
    PRINTERS_READ("printers:read"),
    DOCUMENTS_WRITE("documents:write"),
    PRINT_JOBS_WRITE("print_jobs:write"),
    PRINT_JOBS_READ("print_jobs:read");

    private final String value;

    Permission(String value) {
        this.value = value;
    }

    /** Wire name used in consent and OAuth scope parameters. */
    @JsonValue
    public String value() {
        return value;
    }

    static List<Permission> ordered(Set<Permission> permissions) {
        if (permissions.isEmpty()) {
            throw new IllegalArgumentException("Select at least one permission");
        }
        return List.copyOf(EnumSet.copyOf(permissions));
    }

    static String scope(List<Permission> permissions) {
        return permissions.stream().map(Permission::value).collect(Collectors.joining(" "));
    }
}
