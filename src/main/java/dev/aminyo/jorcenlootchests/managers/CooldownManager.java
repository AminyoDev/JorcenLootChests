package dev.aminyo.jorcenlootchests.managers;

import dev.aminyo.jorcenlootchests.JorcenLootChests;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages player cooldowns for chest opening
 */
public class CooldownManager {

    private final JorcenLootChests plugin;
    private final Logger logger;
    private final Map<String, Long> cooldownCache;

    // Cooldown settings
    private boolean cooldownsEnabled;
    private long globalCooldown;
    private final Map<String, Long> perPlayerCooldowns;

    // Cleanup task
    private BukkitRunnable cleanupTask;

    public CooldownManager(JorcenLootChests plugin) {
        this.plugin = plugin;
        this.logger = plugin.getPluginLogger();
        this.cooldownCache = new ConcurrentHashMap<>();
        this.perPlayerCooldowns = new HashMap<>();

        loadCooldownSettings();
        startCleanupTask();
    }

    /**
     * Load cooldown settings from configuration
     */
    private void loadCooldownSettings() {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        cooldownsEnabled = config.getBoolean("cooldowns.enabled", true);
        globalCooldown = config.getLong("cooldowns.global", 0) * 1000L; // Convert to milliseconds

        // Load per-player cooldowns
        perPlayerCooldowns.clear();
        if (config.isConfigurationSection("cooldowns.per-player")) {
            for (String chestType : config.getConfigurationSection("cooldowns.per-player").getKeys(false)) {
                long cooldown = config.getLong("cooldowns.per-player." + chestType, 300) * 1000L;
                perPlayerCooldowns.put(chestType.toLowerCase(), cooldown);
            }
        }

        logger.info("&7Cooldown settings loaded! Cooldowns: " + (cooldownsEnabled ? "&aEnabled" : "&cDisabled"));
    }

    /**
     * Start cleanup task to remove expired cooldowns
     */
    private void startCleanupTask() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
        }

        cleanupTask = new BukkitRunnable() {
            @Override
            public void run() {
                cleanupExpiredCooldowns();
            }
        };

        // Run every 5 minutes
        cleanupTask.runTaskTimerAsynchronously(plugin, 6000L, 6000L);
    }

    /**
     * Set cooldown for player and chest type
     */
    public void setCooldown(Player player, String chestType) {
        if (!cooldownsEnabled) {
            return;
        }

        long cooldownTime = getCooldownTime(chestType);
        if (cooldownTime <= 0) {
            return;
        }

        // Apply cooldown reduction based on permissions
        cooldownTime = applyCooldownReduction(player, cooldownTime);

        long cooldownUntil = System.currentTimeMillis() + cooldownTime;
        String key = getCooldownKey(player.getUniqueId(), chestType);

        // Cache locally
        cooldownCache.put(key, cooldownUntil);

        // Save to database
        plugin.getDatabaseManager().setCooldownAsync(player.getUniqueId(), chestType, cooldownUntil);
    }

    /**
     * Check if player is on cooldown for chest type
     */
    public boolean isOnCooldown(Player player, String chestType) {
        if (!cooldownsEnabled) {
            return false;
        }

        // Check if player has bypass permission
        if (player.hasPermission("lootchests.admin.bypass") ||
                player.hasPermission("lootchests.cooldown.bypass")) {
            return false;
        }

        String key = getCooldownKey(player.getUniqueId(), chestType);

        // Check cache first
        Long cachedCooldown = cooldownCache.get(key);
        if (cachedCooldown != null) {
            return cachedCooldown > System.currentTimeMillis();
        }

        // Check database asynchronously and cache result
        plugin.getDatabaseManager().getCooldownAsync(player.getUniqueId(), chestType).thenAccept(cooldownUntil -> {
            if (cooldownUntil > System.currentTimeMillis()) {
                cooldownCache.put(key, cooldownUntil);
            }
        });

        return false;
    }

    /**
     * Get remaining cooldown time for player and chest type
     */
    public long getCooldownTime(Player player, String chestType) {
        if (!cooldownsEnabled) {
            return 0L;
        }

        String key = getCooldownKey(player.getUniqueId(), chestType);
        Long cooldownUntil = cooldownCache.get(key);

        if (cooldownUntil == null) {
            // Try to get from database
            try {
                cooldownUntil = plugin.getDatabaseManager().getCooldownAsync(player.getUniqueId(), chestType).get();
                if (cooldownUntil != null && cooldownUntil > System.currentTimeMillis()) {
                    cooldownCache.put(key, cooldownUntil);
                }
            } catch (Exception e) {
                return 0L;
            }
        }

        if (cooldownUntil == null || cooldownUntil <= System.currentTimeMillis()) {
            return 0L;
        }

        return cooldownUntil - System.currentTimeMillis();
    }

    /**
     * Remove cooldown for player and chest type
     */
    public void removeCooldown(Player player, String chestType) {
        String key = getCooldownKey(player.getUniqueId(), chestType);
        cooldownCache.remove(key);

        // Set expired cooldown in database
        plugin.getDatabaseManager().setCooldownAsync(player.getUniqueId(), chestType, 0L);
    }

    /**
     * Clear all cooldowns for player
     */
    public void clearPlayerCooldowns(Player player) {
        UUID playerUUID = player.getUniqueId();

        // Remove from cache
        cooldownCache.entrySet().removeIf(entry -> entry.getKey().startsWith(playerUUID.toString()));

        // Clear from database would require additional query - for now just set expired times
        for (String chestType : perPlayerCooldowns.keySet()) {
            plugin.getDatabaseManager().setCooldownAsync(playerUUID, chestType, 0L);
        }
    }

    /**
     * Get cooldown time for chest type
     */
    private long getCooldownTime(String chestType) {
        // Check global cooldown first
        if (globalCooldown > 0) {
            return globalCooldown;
        }

        // Check per-player cooldown
        return perPlayerCooldowns.getOrDefault(chestType.toLowerCase(), 0L);
    }

    /**
     * Apply cooldown reduction based on permissions
     */
    private long applyCooldownReduction(Player player, long originalCooldown) {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        if (!config.isList("cooldowns.bypass-permissions")) {
            return originalCooldown;
        }

        // Check bypass permissions in order (highest reduction first)
        if (player.hasPermission("lootchests.cooldown.bypass.75")) {
            return (long) (originalCooldown * 0.25); // 75% reduction
        } else if (player.hasPermission("lootchests.cooldown.bypass.50")) {
            return (long) (originalCooldown * 0.50); // 50% reduction
        } else if (player.hasPermission("lootchests.cooldown.bypass.25")) {
            return (long) (originalCooldown * 0.75); // 25% reduction
        }

        return originalCooldown;
    }

    /**
     * Generate cooldown key
     */
    private String getCooldownKey(UUID playerUUID, String chestType) {
        return playerUUID.toString() + ":" + chestType.toLowerCase();
    }

    /**
     * Cleanup expired cooldowns from cache
     */
    private void cleanupExpiredCooldowns() {
        long currentTime = System.currentTimeMillis();
        int removed = 0;

        cooldownCache.entrySet().removeIf(entry -> {
            if (entry.getValue() <= currentTime) {
                return true;
            }
            return false;
        });

        if (removed > 0) {
            logger.info("&7Cleaned up &e" + removed + " &7expired cooldowns from cache.");
        }

        // Also cleanup database
        plugin.getDatabaseManager().cleanupCooldownsAsync();
    }

    /**
     * Get all active cooldowns for player
     */
    public Map<String, Long> getPlayerCooldowns(Player player) {
        Map<String, Long> playerCooldowns = new HashMap<>();
        UUID playerUUID = player.getUniqueId();
        String playerPrefix = playerUUID.toString() + ":";

        for (Map.Entry<String, Long> entry : cooldownCache.entrySet()) {
            if (entry.getKey().startsWith(playerPrefix) && entry.getValue() > System.currentTimeMillis()) {
                String chestType = entry.getKey().substring(playerPrefix.length());
                playerCooldowns.put(chestType, entry.getValue() - System.currentTimeMillis());
            }
        }

        return playerCooldowns;
    }

    /**
     * Get formatted cooldown time
     */
    public String getFormattedCooldownTime(long milliseconds) {
        if (milliseconds <= 0) {
            return "Ready";
        }

        long seconds = milliseconds / 1000;
        long minutes = seconds / 60;
        long hours = minutes / 60;
        long days = hours / 24;

        StringBuilder sb = new StringBuilder();

        if (days > 0) {
            sb.append(days).append("d ");
            hours %= 24;
        }
        if (hours > 0) {
            sb.append(hours).append("h ");
            minutes %= 60;
        }
        if (minutes > 0) {
            sb.append(minutes).append("m ");
            seconds %= 60;
        }
        if (seconds > 0 || sb.length() == 0) {
            sb.append(seconds).append("s");
        }

        return sb.toString().trim();
    }

    /**
     * Check if cooldowns are enabled
     */
    public boolean isEnabled() {
        return cooldownsEnabled;
    }

    /**
     * Get global cooldown
     */
    public long getGlobalCooldown() {
        return globalCooldown;
    }

    /**
     * Get per-player cooldown for chest type
     */
    public long getPerPlayerCooldown(String chestType) {
        return perPlayerCooldowns.getOrDefault(chestType.toLowerCase(), 0L);
    }

    /**
     * Reload cooldown settings
     */
    public void reload() {
        logger.info("&7Reloading cooldown manager...");

        loadCooldownSettings();

        logger.info("&aCooldown manager reloaded successfully!");
    }

    /**
     * Shutdown cooldown manager
     */
    public void shutdown() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
        }

        cooldownCache.clear();
    }
}
