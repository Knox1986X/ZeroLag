package com.zerolag.core;

/**
 * Runtime status of a {@link ZeroLagModule}.
 */
public enum ModuleStatus {
    ACTIVE("ACTIVE"),
    PARTIAL("PARTIAL"),
    YIELDED("YIELDED"),
    DISABLED_CONFIG("DISABLED"),
    DISABLED_EARLY("DISABLED (MIXIN)"),
    CLIENT_ONLY("CLIENT ONLY");

    private final String label;

    ModuleStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean isOperational() {
        return this == ACTIVE || this == PARTIAL;
    }
}
