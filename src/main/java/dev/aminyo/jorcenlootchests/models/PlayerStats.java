package dev.aminyo.jorcenlootchests.models;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Data model for player statistics
 */
public class PlayerStats {

    private UUID uuid;
    private String username;
    private int totalOpens;
    private int commonOpens;
    private int rareOpens;
    private int epicOpens;
    private int legendaryOpens;
    private int mythicOpens;
    private double totalMoneySpent;
    private String lastReward;
    private LocalDateTime firstOpen;
    private LocalDateTime lastOpen;

    public PlayerStats(UUID uuid, String username) {
        this.uuid = uuid;
        this.username = username;
        this.totalOpens = 0;
        this.commonOpens = 0;
        this.rareOpens = 0;
        this.epicOpens = 0;
        this.legendaryOpens = 0;
        this.mythicOpens = 0;
        this.totalMoneySpent = 0.0;
        this.lastReward = "None";
        this.firstOpen = null;
        this.lastOpen = null;
    }

    // Getters
    public UUID getUuid() {
        return uuid;
    }

    public String getUsername() {
        return username;
    }

    public int getTotalOpens() {
        return totalOpens;
    }

    public int getCommonOpens() {
        return commonOpens;
    }

    public int getRareOpens() {
        return rareOpens;
    }

    public int getEpicOpens() {
        return epicOpens;
    }

    public int getLegendaryOpens() {
        return legendaryOpens;
    }

    public int getMythicOpens() {
        return mythicOpens;
    }

    public double getTotalMoneySpent() {
        return totalMoneySpent;
    }

    public String getLastReward() {
        return lastReward != null ? lastReward : "None";
    }

    public LocalDateTime getFirstOpen() {
        return firstOpen;
    }

    public LocalDateTime getLastOpen() {
        return lastOpen;
    }

    // Setters
    public void setUuid(UUID uuid) {
        this.uuid = uuid;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public void setTotalOpens(int totalOpens) {
        this.totalOpens = totalOpens;
    }

    public void setCommonOpens(int commonOpens) {
        this.commonOpens = commonOpens;
    }

    public void setRareOpens(int rareOpens) {
        this.rareOpens = rareOpens;
    }

    public void setEpicOpens(int epicOpens) {
        this.epicOpens = epicOpens;
    }

    public void setLegendaryOpens(int legendaryOpens) {
        this.legendaryOpens = legendaryOpens;
    }

    public void setMythicOpens(int mythicOpens) {
        this.mythicOpens = mythicOpens;
    }

    public void setTotalMoneySpent(double totalMoneySpent) {
        this.totalMoneySpent = totalMoneySpent;
    }

    public void setLastReward(String lastReward) {
        this.lastReward = lastReward;
    }

    public void setFirstOpen(LocalDateTime firstOpen) {
        this.firstOpen = firstOpen;
    }

    public void setLastOpen(LocalDateTime lastOpen) {
        this.lastOpen = lastOpen;
    }

    // Utility methods

    /**
     * Add a chest opening to statistics
     */
    public void addChestOpen(String chestType, String reward, double cost) {
        totalOpens++;
        totalMoneySpent += cost;
        lastReward = reward;
        lastOpen = LocalDateTime.now();

        if (firstOpen == null) {
            firstOpen = LocalDateTime.now();
        }

        // Increment specific chest type counter
        switch (chestType.toUpperCase()) {
            case "COMMON":
                commonOpens++;
                break;
            case "RARE":
                rareOpens++;
                break;
            case "EPIC":
                epicOpens++;
                break;
            case "LEGENDARY":
                legendaryOpens++;
                break;
            case "MYTHIC":
                mythicOpens++;
                break;
        }
    }

    /**
     * Get opens for specific chest type
     */
    public int getOpensForType(String chestType) {
        switch (chestType.toUpperCase()) {
            case "COMMON":
                return commonOpens;
            case "RARE":
                return rareOpens;
            case "EPIC":
                return epicOpens;
            case "LEGENDARY":
                return legendaryOpens;
            case "MYTHIC":
                return mythicOpens;
            default:
                return 0;
        }
    }

    /**
     * Calculate success rate for a chest type (placeholder - could be enhanced)
     */
    public double getSuccessRate(String chestType) {
        int opens = getOpensForType(chestType);
        if (opens == 0) {
            return 0.0;
        }

        // For now, assume all opens are successful
        // This could be enhanced to track failed attempts
        return 100.0;
    }

    /**
     * Get formatted first open date
     */
    public String getFormattedFirstOpen() {
        if (firstOpen == null) {
            return "Never";
        }
        return firstOpen.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    /**
     * Get formatted last open date
     */
    public String getFormattedLastOpen() {
        if (lastOpen == null) {
            return "Never";
        }
        return lastOpen.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    /**
     * Get days since first open
     */
    public long getDaysSinceFirstOpen() {
        if (firstOpen == null) {
            return 0;
        }
        return java.time.Duration.between(firstOpen, LocalDateTime.now()).toDays();
    }

    /**
     * Get most opened chest type
     */
    public String getMostOpenedChestType() {
        int maxOpens = 0;
        String mostOpened = "None";

        if (commonOpens > maxOpens) {
            maxOpens = commonOpens;
            mostOpened = "Common";
        }
        if (rareOpens > maxOpens) {
            maxOpens = rareOpens;
            mostOpened = "Rare";
        }
        if (epicOpens > maxOpens) {
            maxOpens = epicOpens;
            mostOpened = "Epic";
        }
        if (legendaryOpens > maxOpens) {
            maxOpens = legendaryOpens;
            mostOpened = "Legendary";
        }
        if (mythicOpens > maxOpens) {
            mostOpened = "Mythic";
        }

        return mostOpened;
    }

    /**
     * Get average money spent per open
     */
    public double getAverageMoneyPerOpen() {
        if (totalOpens == 0) {
            return 0.0;
        }
        return totalMoneySpent / totalOpens;
    }

    /**
     * Check if player is active (opened chest in last 30 days)
     */
    public boolean isActive() {
        if (lastOpen == null) {
            return false;
        }
        return java.time.Duration.between(lastOpen, LocalDateTime.now()).toDays() <= 30;
    }

    /**
     * Get activity level based on total opens
     */
    public String getActivityLevel() {
        if (totalOpens == 0) {
            return "New";
        } else if (totalOpens < 10) {
            return "Beginner";
        } else if (totalOpens < 50) {
            return "Regular";
        } else if (totalOpens < 200) {
            return "Veteran";
        } else {
            return "Expert";
        }
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;

        PlayerStats that = (PlayerStats) obj;
        return uuid.equals(that.uuid);
    }

    @Override
    public int hashCode() {
        return uuid.hashCode();
    }

    @Override
    public String toString() {
        return "PlayerStats{" +
                "uuid=" + uuid +
                ", username='" + username + '\'' +
                ", totalOpens=" + totalOpens +
                ", commonOpens=" + commonOpens +
                ", epicOpens=" + epicOpens +
                ", legendaryOpens=" + legendaryOpens +
                ", mythicOpens=" + mythicOpens +
                ", totalMoneySpent=" + totalMoneySpent +
                ", lastReward='" + lastReward + '\'' +
                ", lastOpen=" + getFormattedLastOpen() +
                '}';
    }
}
