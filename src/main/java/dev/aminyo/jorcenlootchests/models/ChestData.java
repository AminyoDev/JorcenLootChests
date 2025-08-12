package dev.aminyo.jorcenlootchests.models;

import dev.aminyo.jorcenlootchests.models.enums.ChestStatus;
import org.bukkit.Location;

/**
 * Data model for loot chests
 */
public class ChestData {

    private int id;
    private Location location;
    private String type;
    private ChestStatus status;
    private int currentUses;
    private int maxUses;
    private long lastRespawn;
    private long respawnTime; // in milliseconds
    private double cost;
    private String permission;

    public ChestData(int id, Location location, String type) {
        this.id = id;
        this.location = location;
        this.type = type;
        this.status = ChestStatus.AVAILABLE;
        this.currentUses = 0;
        this.maxUses = 1;
        this.lastRespawn = System.currentTimeMillis();
        this.respawnTime = 300000; // 5 minutes default
        this.cost = 0.0;
        this.permission = "lootchests.open." + type.toLowerCase();
    }

    // Getters
    public int getId() {
        return id;
    }

    public Location getLocation() {
        return location;
    }

    public String getType() {
        return type;
    }

    public ChestStatus getStatus() {
        return status;
    }

    public int getCurrentUses() {
        return currentUses;
    }

    public int getMaxUses() {
        return maxUses;
    }

    public long getLastRespawn() {
        return lastRespawn;
    }

    public long getRespawnTime() {
        return respawnTime;
    }

    public double getCost() {
        return cost;
    }

    public String getPermission() {
        return permission;
    }

    // Setters
    public void setId(int id) {
        this.id = id;
    }

    public void setLocation(Location location) {
        this.location = location;
    }

    public void setType(String type) {
        this.type = type;
    }

    public void setStatus(ChestStatus status) {
        this.status = status;
    }

    public void setCurrentUses(int currentUses) {
        this.currentUses = currentUses;
    }

    public void setMaxUses(int maxUses) {
        this.maxUses = maxUses;
    }

    public void setLastRespawn(long lastRespawn) {
        this.lastRespawn = lastRespawn;
    }

    public void setRespawnTime(long respawnTime) {
        this.respawnTime = respawnTime;
    }

    public void setCost(double cost) {
        this.cost = cost;
    }

    public void setPermission(String permission) {
        this.permission = permission;
    }

    // Utility methods

    /**
     * Check if chest is available for use
     */
    public boolean isAvailable() {
        return status == ChestStatus.AVAILABLE && currentUses < maxUses;
    }

    /**
     * Check if chest needs respawn
     */
    public boolean needsRespawn() {
        if (currentUses < maxUses) {
            return false;
        }

        long timeSinceLastRespawn = System.currentTimeMillis() - lastRespawn;
        return timeSinceLastRespawn >= respawnTime;
    }

    /**
     * Get time remaining until respawn (in milliseconds)
     */
    public long getTimeUntilRespawn() {
        if (!needsRespawn() && currentUses >= maxUses) {
            long timeSinceLastRespawn = System.currentTimeMillis() - lastRespawn;
            return Math.max(0, respawnTime - timeSinceLastRespawn);
        }
        return 0;
    }

    /**
     * Use the chest (increment uses)
     */
    public void use() {
        currentUses++;
        if (currentUses >= maxUses) {
            status = ChestStatus.RESPAWNING;
        }
    }

    /**
     * Respawn the chest (reset uses)
     */
    public void respawn() {
        currentUses = 0;
        lastRespawn = System.currentTimeMillis();
        status = ChestStatus.AVAILABLE;
    }

    /**
     * Get formatted location string
     */
    public String getLocationString() {
        if (location == null || location.getWorld() == null) {
            return "Unknown";
        }
        return location.getWorld().getName() + " (" +
                location.getBlockX() + ", " +
                location.getBlockY() + ", " +
                location.getBlockZ() + ")";
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        ChestData chestData = (ChestData) obj;
        return id == chestData.id;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(id);
    }

    @Override
    public String toString() {
        return "ChestData{" +
                "id=" + id +
                ", location=" + getLocationString() +
                ", type='" + type + '\'' +
                ", status=" + status +
                ", currentUses=" + currentUses +
                ", maxUses=" + maxUses +
                '}';
    }
}
