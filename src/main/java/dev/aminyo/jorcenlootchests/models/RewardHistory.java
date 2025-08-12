package dev.aminyo.jorcenlootchests.models;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Data model for reward history entries
 */
public class RewardHistory {

    private int id;
    private UUID playerUuid;
    private Integer chestId;
    private String chestType;
    private String rewardName;
    private String rewardRarity;
    private String world;
    private int x;
    private int y;
    private int z;
    private double cost;
    private LocalDateTime timestamp;

    public RewardHistory(UUID playerUuid, Integer chestId, String chestType, String rewardName,
                         String rewardRarity, String world, int x, int y, int z, double cost) {
        this.playerUuid = playerUuid;
        this.chestId = chestId;
        this.chestType = chestType;
        this.rewardName = rewardName;
        this.rewardRarity = rewardRarity;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.cost = cost;
        this.timestamp = LocalDateTime.now();
    }

    // Getters
    public int getId() {
        return id;
    }

    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public Integer getChestId() {
        return chestId;
    }

    public String getChestType() {
        return chestType;
    }

    public String getRewardName() {
        return rewardName;
    }

    public String getRewardRarity() {
        return rewardRarity;
    }

    public String getWorld() {
        return world;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public double getCost() {
        return cost;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    // Setters
    public void setId(int id) {
        this.id = id;
    }

    public void setPlayerUuid(UUID playerUuid) {
        this.playerUuid = playerUuid;
    }

    public void setChestId(Integer chestId) {
        this.chestId = chestId;
    }

    public void setChestType(String chestType) {
        this.chestType = chestType;
    }

    public void setRewardName(String rewardName) {
        this.rewardName = rewardName;
    }

    public void setRewardRarity(String rewardRarity) {
        this.rewardRarity = rewardRarity;
    }

    public void setWorld(String world) {
        this.world = world;
    }

    public void setX(int x) {
        this.x = x;
    }

    public void setY(int y) {
        this.y = y;
    }

    public void setZ(int z) {
        this.z = z;
    }

    public void setCost(double cost) {
        this.cost = cost;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }

    // Utility methods

    /**
     * Get formatted timestamp
     */
    public String getFormattedTimestamp() {
        if (timestamp == null) {
            return "Unknown";
        }
        return timestamp.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    /**
     * Get formatted location string
     */
    public String getLocationString() {
        return world + " (" + x + ", " + y + ", " + z + ")";
    }

    /**
     * Get time ago string
     */
    public String getTimeAgo() {
        if (timestamp == null) {
            return "Unknown";
        }

        LocalDateTime now = LocalDateTime.now();
        java.time.Duration duration = java.time.Duration.between(timestamp, now);

        long days = duration.toDays();
        long hours = duration.toHours() % 24;
        long minutes = duration.toMinutes() % 60;
        long seconds = duration.getSeconds() % 60;

        if (days > 0) {
            return days + " day" + (days == 1 ? "" : "s") + " ago";
        } else if (hours > 0) {
            return hours + " hour" + (hours == 1 ? "" : "s") + " ago";
        } else if (minutes > 0) {
            return minutes + " minute" + (minutes == 1 ? "" : "s") + " ago";
        } else {
            return seconds + " second" + (seconds == 1 ? "" : "s") + " ago";
        }
    }

    /**
     * Check if this reward was obtained recently (within last hour)
     */
    public boolean isRecent() {
        if (timestamp == null) {
            return false;
        }

        LocalDateTime oneHourAgo = LocalDateTime.now().minusHours(1);
        return timestamp.isAfter(oneHourAgo);
    }

    /**
     * Get rarity color code
     */
    public String getRarityColor() {
        if (rewardRarity == null) {
            return "&f";
        }

        switch (rewardRarity.toUpperCase()) {
            case "COMMON":
                return "&f";
            case "RARE":
                return "&9";
            case "EPIC":
                return "&5";
            case "LEGENDARY":
                return "&6";
            case "MYTHIC":
                return "&c";
            default:
                return "&f";
        }
    }

    /**
     * Get colored reward name with rarity
     */
    public String getColoredRewardName() {
        return getRarityColor() + rewardName;
    }

    /**
     * Get formatted cost string
     */
    public String getFormattedCost() {
        if (cost <= 0) {
            return "Free";
        }
        return String.format("$%.2f", cost);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        RewardHistory that = (RewardHistory) obj;
        return id == that.id;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(id);
    }

    @Override
    public String toString() {
        return "RewardHistory{" +
                "id=" + id +
                ", playerUuid=" + playerUuid +
                ", chestType='" + chestType + '\'' +
                ", rewardName='" + rewardName + '\'' +
                ", rewardRarity='" + rewardRarity + '\'' +
                ", location=" + getLocationString() +
                ", cost=" + cost +
                ", timestamp=" + getFormattedTimestamp() +
                '}';
    }
}
