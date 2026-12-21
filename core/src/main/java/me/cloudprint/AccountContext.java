package me.cloudprint;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Identity and granted access returned by me(). Only the fields of the current authorization mode are populated. */
public record AccountContext(
        UUID accountId,
        String accountName,
        @Nullable UUID clientAppId,
        @Nullable String clientAppName,
        @Nullable UUID applicationId,
        @Nullable String applicationName,
        AuthorizationMode authorizationMode,
        @Nullable UUID installationId,
        @Nullable List<Permission> scopes,
        @Nullable List<Permission> permissions) {
    public AccountContext {
        Objects.requireNonNull(accountId);
        Objects.requireNonNull(accountName);
        Objects.requireNonNull(authorizationMode);
        scopes = scopes == null ? null : List.copyOf(scopes);
        permissions = permissions == null ? null : List.copyOf(permissions);
        if (authorizationMode == AuthorizationMode.APP_INSTALLATION) {
            Objects.requireNonNull(installationId);
            Objects.requireNonNull(permissions);
        } else {
            Objects.requireNonNull(scopes);
        }
    }

    boolean matches(AccessToken token) {
        if (authorizationMode == AuthorizationMode.APP_INSTALLATION) {
            return accountId.equals(token.accountId()) && installationId.equals(token.installationId())
                    && token.permissions().equals(Set.copyOf(permissions));
        }
        return installationId == null && token.installationId() == null && token.permissions().equals(Set.copyOf(scopes));
    }

    @Override
    public String toString() {
        return "AccountContext[redacted]";
    }
}
