package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint authorization mode. */
public enum AuthorizationMode {
    @JsonProperty("client_credentials") CLIENT_CREDENTIALS,
    @JsonProperty("app_installation") APP_INSTALLATION
}
