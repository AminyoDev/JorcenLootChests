package dev.aminyo.jorcenlootchests.managers;

import dev.aminyo.jorcenlootchests.JorcenLootChests;
import dev.aminyo.jorcenlootchests.models.ChestData;
import eu.decentsoftware.holograms.api.DHAPI;
import eu.decentsoftware.holograms.api.holograms.Hologram;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages holograms for loot chests
 */
public class HologramManager {

    private final JorcenLootChests plugin;
    private final Logger logger;
    private final Map<Integer, Hologram> chestHolograms;

    // Hologram settings
    private boolean hologramsEnabled;
    private double heightOffset;
    private int updateInterval;
    private boolean showType;
    private boolean showTimer;
    private boolean showPlayers;

    // Update task
    private BukkitRunnable updateTask;

    public HologramManager(JorcenLootChests plugin) {
        this.plugin = plugin;
        this.logger = plugin.getPluginLogger();
        this.chestHolograms = new ConcurrentHashMap<>();

        loadHologramSettings();

        if (hologramsEnabled && plugin.isDecentHologramsEnabled()) {
            startUpdateTask();
        }
    }

    /**
     * Load hologram settings from configuration
     */
    private void loadHologramSettings() {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        hologramsEnabled = config.getBoolean("holograms.enabled", true) && plugin.isDecentHologramsEnabled();
        heightOffset = config.getDouble("holograms.height-offset", 2.0);
        updateInterval = config.getInt("holograms.update-interval", 20);
        showType = config.getBoolean("holograms.show-type", true);
        showTimer = config.getBoolean("holograms.show-timer", true);
        showPlayers = config.getBoolean("holograms.show-players", false);
    }

    /**
     * Create hologram for chest
     */
    public void createHologram(ChestData chestData) {
        if (!hologramsEnabled || !plugin.isDecentHologramsEnabled()) {
            return;
        }

        try {
            Location location = chestData.getLocation().clone().add(0.5, heightOffset, 0.5);
            String hologramId = "lootchest_" + chestData.getId();

            // Remove existing hologram if present
            removeHologram(chestData.getId());

            // Get hologram lines from chest configuration
            List<String> lines = getHologramLines(chestData);

            if (!lines.isEmpty()) {
                Hologram hologram = DHAPI.createHologram(hologramId, location, lines);
                if (hologram != null) {
                    chestHolograms.put(chestData.getId(), hologram);
                    logger.debug("&7Created hologram for chest ID: " + chestData.getId());
                }
            }

        } catch (Exception e) {
            logger.warn("&cFailed to create hologram for chest " + chestData.getId() + ": " + e.getMessage());
        }
    }

    /**
     * Update hologram for chest
     */
    public void updateHologram(ChestData chestData) {
        if (!hologramsEnabled || !plugin.isDecentHologramsEnabled()) {
            return;
        }

        Hologram hologram = chestHolograms.get(chestData.getId());
        if (hologram != null) {
            try {
                List<String> lines = getHologramLines(chestData);
                DHAPI.setHologramLines(hologram, lines);
            } catch (Exception e) {
                logger.warn("&cFailed to update hologram for chest " + chestData.getId() + ": " + e.getMessage());
            }
        } else {
            // Create hologram if it doesn't exist
            createHologram(chestData);
        }
    }

    /**
     * Remove hologram for chest
     */
    public void removeHologram(int chestId) {
        Hologram hologram = chestHolograms.remove(chestId);
        if (hologram != null) {
            try {
                hologram.delete();
                logger.debug("&7Removed hologram for chest ID: " + chestId);
            } catch (Exception e) {
                logger.warn("&cFailed to remove hologram for chest " + chestId + ": " + e.getMessage());
            }
        }
    }

    /**
     * Get hologram lines for chest
     */
    private List<String> getHologramLines(ChestData chestData) {
        List<String> lines = new ArrayList<>();

        // Get chest type configuration
        FileConfiguration chestConfig = plugin.getConfigManager().getChestConfig();
        String chestType = chestData.getType();

        if (chestConfig.contains("chest-types." + chestType + ".hologram")) {
            List<String> configLines = chestConfig.getStringList("chest-types." + chestType + ".hologram");

            for (String line : configLines) {
                String processedLine = processHologramLine(line, chestData);
                lines.add(plugin.getMessageManager().colorize(processedLine));
            }
        } else {
            // Default hologram if not configured
            lines.add("&f&l" + chestType.toUpperCase() + " CHEST");
            lines.add(getStatusLine(chestData));
        }

        return lines;
    }

    /**
     * Process hologram line with placeholders
     */
    private String processHologramLine(String line, ChestData chestData) {
        // Replace placeholders
        line = line.replace("%type%", chestData.getType());
        line = line.replace("%status%", getStatusLine(chestData));
        line = line.replace("%uses%", String.valueOf(chestData.getCurrentUses()));

        // Get max uses from configuration
        FileConfiguration chestConfig = plugin.getConfigManager().getChestConfig();
        int maxUses = chestConfig.getInt("chest-types." + chestData.getType() + ".max-uses", -1);
        line = line.replace("%max_uses%", maxUses == -1 ? "∞" : String.valueOf(maxUses));

        // Time-based placeholders
        if (line.contains("%respawn_time%") || line.contains("%cooldown_time%")) {
            long currentTime = System.currentTimeMillis();
            long respawnTime = chestData.getLastRespawn() + (getRespawnTime(chestData.getType()) * 1000L);

            if (respawnTime > currentTime) {
                String timeRemaining = formatTime((respawnTime - currentTime) / 1000);
                line = line.replace("%respawn_time%", timeRemaining);
                line = line.replace("%cooldown_time%", timeRemaining);
            } else {
                line = line.replace("%respawn_time%", "0s");
                line = line.replace("%cooldown_time%", "0s");
            }
        }

        // Player count placeholder
        if (line.contains("%players%")) {
            int nearbyPlayers = chestData.getLocation().getWorld()
                    .getNearbyEntities(chestData.getLocation(), 10, 10, 10)
                    .size();
            line = line.replace("%players%", String.valueOf(nearbyPlayers));
        }

        // Cost placeholder
        if (line.contains("%cost%")) {
            FileConfiguration chestConfig = plugin.getConfigManager().getChestConfig();
            double cost = chestConfig.getDouble("chest-types." + chestData.getType() + ".cost", 0);
            if (cost > 0) {
                line = line.replace("%cost%", "$" + cost);
            } else {
                line = line.replace("%cost%", "Free");
            }
        }

        return line;
    }

    /**
     * Get status line for chest
     */
    private String getStatusLine(ChestData chestData) {
        FileConfiguration chestConfig = plugin.getConfigManager().getChestConfig();

        switch (chestData.getStatus()) {
            case AVAILABLE:
                return chestConfig.getString("hologram-status.available", "&a&lAVAILABLE");

            case COOLDOWN:
                long currentTime = System.currentTimeMillis();
                long respawnTime = chestData.getLastRespawn() + (getRespawnTime(chestData.getType()) * 1000L);

                if (respawnTime > currentTime) {
                    String timeRemaining = formatTime((respawnTime - currentTime) / 1000);
                    return chestConfig.getString("hologram-status.cooldown", "&c&lCOOLDOWN: &r&c%time%")
                            .replace("%time%", timeRemaining);
                } else {
                    return chestConfig.getString("hologram-status.available", "&a&lAVAILABLE");
                }

            case OPENING:
                return "&e&lOPENING...";

            default:
                return "&7&lUNKNOWN";
        }
    }

    /**
     * Get respawn time for chest type
     */
    private int getRespawnTime(String chestType) {
        FileConfiguration chestConfig = plugin.getConfigManager().getChestConfig();
        return chestConfig.getInt("chest-types." + chestType + ".respawn-time", 300);
    }

    /**
     * Format time in seconds to readable format
     */
    private String formatTime(long seconds) {
        if (seconds <= 0) {
            return "0s";
        }

        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;

        if (hours > 0) {
            return String.format("%dh %dm %ds", hours, minutes, secs);
        } else if (minutes > 0) {
            return String.format("%dm %ds", minutes, secs);
        } else {
            return String.format("%ds", secs);
        }
    }

    /**
     * Start hologram update task
     */
    private void startUpdateTask() {
        if (updateTask != null) {
            updateTask.cancel();
        }

        updateTask = new BukkitRunnable() {
            @Override
            public void run() {
                updateAllHolograms();
            }
        };

        updateTask.runTaskTimerAsynchronously(plugin, 20L, updateInterval);
        logger.debug("&7Started hologram update task with interval: " + updateInterval + " ticks");
    }

    /**
     * Update all holograms
     */
    private void updateAllHolograms() {
        if (!hologramsEnabled || !plugin.isDecentHologramsEnabled()) {
            return;
        }

        try {
            Collection<ChestData> allChests = plugin.getChestManager().getAllChests();

            for (ChestData chestData : allChests) {
                // Schedule hologram update on main thread
                Bukkit.getScheduler().runTask(plugin, () -> updateHologram(chestData));
            }

        } catch (Exception e) {
            logger.warn("&cError updating holograms: " + e.getMessage());
        }
    }

    /**
     * Reload hologram manager
     */
    public void reload() {
        logger.info("&7Reloading hologram manager...");

        // Stop current task
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }

        // Remove all existing holograms
        removeAllHolograms();

        // Reload settings
        loadHologramSettings();

        // Restart if enabled
        if (hologramsEnabled && plugin.isDecentHologramsEnabled()) {
            startUpdateTask();

            // Recreate all holograms
            Collection<ChestData> allChests = plugin.getChestManager().getAllChests();
            for (ChestData chestData : allChests) {
                createHologram(chestData);
            }
        }

        logger.info("&7Hologram manager reloaded successfully!");
    }

    /**
     * Remove all holograms
     */
    public void removeAllHolograms() {
        for (Map.Entry<Integer, Hologram> entry : chestHolograms.entrySet()) {
            try {
                entry.getValue().delete();
            } catch (Exception e) {
                logger.warn("&cFailed to remove hologram " + entry.getKey() + ": " + e.getMessage());
            }
        }
        chestHolograms.clear();
        logger.debug("&7Removed all holograms");
    }

    /**
     * Shutdown hologram manager
     */
    public void shutdown() {
        logger.info("&7Shutting down hologram manager...");

        // Stop update task
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }

        // Remove all holograms
        removeAllHolograms();

        logger.info("&7Hologram manager shut down successfully!");
    }

    /**
     * Check if holograms are enabled
     */
    public boolean isEnabled() {
        return hologramsEnabled && plugin.isDecentHologramsEnabled();
    }

    /**
     * Get hologram for chest
     */
    public Hologram getHologram(int chestId) {
        return chestHolograms.get(chestId);
    }

    /**
     * Get all managed holograms
     */
    public Collection<Hologram> getAllHolograms() {
        return chestHolograms.values();
    }

    /**
     * Get hologram count
     */
    public int getHologramCount() {
        return chestHolograms.size();
    }
}
