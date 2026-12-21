package me.cloudprint;

import java.net.URI;

/** Exact registered callback and fresh single-use state for one invitation. */
public record Onboarding(URI returnUri, String state) {
    public Onboarding {
        Callbacks.validate(returnUri, state, true);
    }

    @Override
    public String toString() {
        return "Onboarding[redacted]";
    }
}
