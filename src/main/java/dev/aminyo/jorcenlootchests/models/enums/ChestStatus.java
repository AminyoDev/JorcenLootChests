package dev.aminyo.jorcenlootchests.models.enums;

/**
 * Chest status enumeration
 */
public enum ChestStatus {
    AVAILABLE("Available"),
    RESPAWNING("Respawning"),
    UNAVAILABLE("Unavailable"),
    MAINTENANCE("Maintenance");

    private final String displayName;

    ChestStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}