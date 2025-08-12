package dev.aminyo.jorcenlootchests.managers;

import dev.aminyo.jorcenlootchests.JorcenLootChests;
import dev.aminyo.jorcenlootchests.models.ChestData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Manages all loot chests in the world
 */
public class ChestManager {

    private final JorcenLootChests plugin;
    private final Logger logger;
    private final Map<Location, ChestData> chests;
    private final Map<String, ChestType> chestTypes;
    private final Set<String> enabledWorlds;
    private final Set<String> disabledWorlds;

    // Respawn task
    private BukkitRunnable respawnTask;

    public ChestManager(JorcenLootChests plugin) {
        this.plugin = plugin;
        this.logger = plugin.getPluginLogger();
        this.chests = new ConcurrentHashMap<>();
        this.chestTypes = new HashMap<>();
        this.enabledWorlds = new HashSet<>();
        this.disabledWorlds = new HashSet<>();

        loadChestTypes();
        loadWorldSettings();
        startRespawnTask();
    }

    /**
     * Load chest types from configuration
     */
    private void loadChestTypes() {
        FileConfiguration config = plugin.getConfigManager().getChestsConfig();

        if (config.getConfigurationSection("chest-types") == null) {
            logger.warn("&cNo chest types found in configuration!");
            return;
        }

        for (String typeName : config.getConfigurationSection("chest-types").getKeys(false)) {
            try {
                ChestType chestType = new ChestType(typeName, config.getConfigurationSection("chest-types." + typeName));
                chestTypes.put(typeName.toLowerCase(), chestType);
                logger.info("&7Loaded chest type: &e" + typeName);
            } catch (Exception e) {
                logger.warn("&cFailed to load chest type: " + typeName + " - " + e.getMessage());
            }
        }

        logger.info("&7Loaded &e" + chestTypes.size() + " &7chest types!");
    }

    /**
     * Load world settings from configuration
     */
    private void loadWorldSettings() {
        FileConfiguration config = plugin.getConfigManager().getChestsConfig();

        // Load enabled worlds
        if (config.isList("world-settings.enabled-worlds")) {
            enabledWorlds.addAll(config.getStringList("world-settings.enabled-worlds"));
        }

        // Load disabled worlds
        if (config.isList("world-settings.disabled-worlds")) {
            disabledWorlds.addAll(config.getStringList("world-settings.disabled-worlds"));
        }

        logger.info("&7World settings loaded. Enabled: " + enabledWorlds.size() + ", Disabled: " + disabledWorlds.size());
    }

    /**
     * Start the respawn task
     */
    private void startRespawnTask() {
        if (respawnTask != null) {
            respawnTask.cancel();
        }

        respawnTask = new BukkitRunnable() {
            @Override
            public void run() {
                checkRespawns();
            }
        };

        // Run every 30 seconds
        respawnTask.runTaskTimerAsynchronously(plugin, 600L, 600L);
        logger.info("&7Respawn task started!");
    }

    /**
     * Check for chests that need respawning
     */
    private void checkRespawns() {
        int respawned = 0;

        for (ChestData chestData : chests.values()) {
            if (chestData.needsRespawn()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    respawnChest(chestData);
                });
                respawned++;
            }
        }

        if (respawned > 0) {
            logger.info("&7Auto-respawned &e" + respawned + " &7chest(s)!");
        }
    }

    /**
     * Create a new loot chest
     */
    public boolean createChest(Location location, String type, Player creator) {
        // Validate location
        if (!isValidLocation(location)) {
            return false;
        }

        // Check if chest type exists
        ChestType chestType = getChestType(type);
        if (chestType == null) {
            logger.warn("&cUnknown chest type: " + type);
            return false;
        }

        // Check if location is already occupied
        if (hasChestAt(location)) {
            return false;
        }

        // Get next chest ID
        plugin.getDatabaseManager().getNextChestIdAsync().thenAccept(nextId -> {
            // Create chest data
            ChestData chestData = new ChestData(nextId, location, type);
            chestData.setMaxUses(chestType.getMaxUses());
            chestData.setRespawnTime(chestType.getRespawnTime() * 1000L); // Convert to milliseconds
            chestData.setCost(chestType.getCost());
            chestData.setPermission(chestType.getPermission());

            // Set block material
            location.getBlock().setType(chestType.getMaterial());

            // Add to memory
            chests.put(location, chestData);

            // Save to database
            plugin.getDatabaseManager().saveChestAsync(chestData);

            // Create hologram
            plugin.getHologramManager().createHologram(chestData);

            logger.info("&aCreated &e" + type + " &achest at " + chestData.getLocationString() + " by " + creator.getName());
        });

        return true;
    }

    /**
     * Remove a loot chest
     */
    public boolean removeChest(Location location) {
        ChestData chestData = chests.get(location);
        if (chestData == null) {
            return false;
        }

        // Remove from memory
        chests.remove(location);

        // Remove from database
        plugin.getDatabaseManager().removeChestAsync(chestData.getId());

        // Remove hologram
        plugin.getHologramManager().removeHologram(chestData);

        // Reset block
        location.getBlock().setType(Material.AIR);

        logger.info("&cRemoved chest at " + chestData.getLocationString());
        return true;
    }

    /**
     * Get chest at location
     */
    public ChestData getChestAt(Location location) {
        return chests.get(location);
    }

    /**
     * Check if there's a chest at location
     */
    public boolean hasChestAt(Location location) {
        return chests.containsKey(location);
    }

    /**
     * Get all chests
     */
    public Collection<ChestData> getAllChests() {
        return chests.values();
    }

    /**
     * Get chests by type
     */
    public List<ChestData> getChestsByType(String type) {
        return chests.values().stream()
                .filter(chest -> chest.getType().equalsIgnoreCase(type))
                .collect(Collectors.toList());
    }

    /**
     * Get chests in world
     */
    public List<ChestData> getChestsInWorld(World world) {
        return chests.values().stream()
                .filter(chest -> chest.getLocation().getWorld().equals(world))
                .collect(Collectors.toList());
    }

    /**
     * Get available chests
     */
    public List<ChestData> getAvailableChests() {
        return chests.values().stream()
                .filter(ChestData::isAvailable)
                .collect(Collectors.toList());
    }

    /**
     * Get chest type configuration
     */
    public ChestType getChestType(String type) {
        return chestTypes.get(type.toLowerCase());
    }

    /**
     * Get all chest types
     */
    public Map<String, ChestType> getChestTypes() {
        return Collections.unmodifiableMap(chestTypes);
    }

    /**
     * Respawn a chest
     */
    public void respawnChest(ChestData chestData) {
        chestData.respawn();

        // Update hologram
        plugin.getHologramManager().updateHologram(chestData);

        // Play respawn effects
        playRespawnEffects(chestData);

        // Notify nearby players
        notifyNearbyPlayers(chestData);

        // Save to database
        plugin.getDatabaseManager().saveChestAsync(chestData);

        logger.info("&aRespawned &e" + chestData.getType() + " &achest at " + chestData.getLocationString());
    }

    /**
     * Force respawn all chests of a type
     */
    public int forceRespawnType(String type) {
        List<ChestData> chestsToRespawn = getChestsByType(type);

        for (ChestData chestData : chestsToRespawn) {
            respawnChest(chestData);
        }

        return chestsToRespawn.size();
    }

    /**
     * Force respawn all chests
     */
    public int forceRespawnAll() {
        int count = 0;

        for (ChestData chestData : chests.values()) {
            respawnChest(chestData);
            count++;
        }

        return count;
    }

    /**
     * Play respawn effects
     */
    private void playRespawnEffects(ChestData chestData) {
        Location location = chestData.getLocation();
        World world = location.getWorld();

        if (world == null) return;

        FileConfiguration config = plugin.getConfigManager().getChestsConfig();

        // Particles
        if (config.getBoolean("chests.respawn.effects.particles", true)) {
            String particleType = config.getString("chests.respawn.effects.particles", "EXPLOSION_LARGE");
            plugin.getVersionUtils().spawnParticle(world, location.add(0.5, 0.5, 0.5), particleType, 10, 0.5, 0.5, 0.5, 0.1);
        }

        // Sound
        if (config.getBoolean("chests.respawn.effects.sound", true)) {
            String soundType = config.getString("chests.respawn.effects.sound", "ENTITY_WITHER_SPAWN");
            plugin.getVersionUtils().playSound(world, location, soundType, 1.0f, 1.0f);
        }

        // Lightning
        if (config.getBoolean("chests.respawn.effects.lightning", false)) {
            world.strikeLightningEffect(location);
        }
    }

    /**
     * Notify nearby players of chest respawn
     */
    private void notifyNearbyPlayers(ChestData chestData) {
        FileConfiguration config = plugin.getConfigManager().getChestsConfig();
        int radius = config.getInt("chests.respawn.notification-radius", 32);

        Location location = chestData.getLocation();
        World world = location.getWorld();

        if (world == null) return;

        String message = plugin.getConfigManager().getLanguageConfig()
                .getString("chest.respawn-notification", "&6A &e%type% &6chest has respawned nearby!")
                .replace("%type%", chestData.getType());

        for (Player player : world.getPlayers()) {
            if (player.getLocation().distance(location) <= radius) {
                player.sendMessage(plugin.getConfigManager().getLanguageConfig().getString("general.prefix", "") + message);
            }
        }
    }

    /**
     * Validate chest location
     */
    private boolean isValidLocation(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }

        World world = location.getWorld();
        String worldName = world.getName();

        // Check enabled/disabled worlds
        if (!enabledWorlds.isEmpty() && !enabledWorlds.contains(worldName)) {
            return false;
        }

        if (disabledWorlds.contains(worldName)) {
            return false;
        }

        // Check if block is solid
        Block block = location.getBlock();
        return !block.getType().isSolid() || block.getType() == Material.AIR;
    }

    /**
     * Load chests from database
     */
    public void loadChests() {
        logger.info("&7Loading chests from database...");

        plugin.getDatabaseManager().loadChestsAsync().thenAccept(loadedChests -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                chests.clear();

                for (ChestData chestData : loadedChests) {
                    Location location = chestData.getLocation();
                    if (location.getWorld() != null) {
                        chests.put(location, chestData);

                        // Create hologram
                        plugin.getHologramManager().createHologram(chestData);

                        // Set block material if needed
                        ChestType chestType = getChestType(chestData.getType());
                        if (chestType != null) {
                            location.getBlock().setType(chestType.getMaterial());
                        }
                    }
                }

                logger.info("&aLoaded &e" + chests.size() + " &achests from database!");
            });
        });
    }

    /**
     * Save all chests to database
     */
    public void saveChests() {
        logger.info("&7Saving all chests to database...");

        for (ChestData chestData : chests.values()) {
            plugin.getDatabaseManager().saveChestAsync(chestData);
        }

        logger.info("&7Saved &e" + chests.size() + " &7chests to database!");
    }

    /**
     * Reload chest manager
     */
    public void reload() {
        logger.info("&7Reloading chest manager...");

        // Save current data
        saveChests();

        // Clear current data
        chests.clear();
        chestTypes.clear();
        enabledWorlds.clear();
        disabledWorlds.clear();

        // Reload configurations
        loadChestTypes();
        loadWorldSettings();

        // Reload chests
        loadChests();

        // Restart respawn task
        startRespawnTask();

        logger.info("&aChest manager reloaded successfully!");
    }

    /**
     * Shutdown chest manager
     */
    public void shutdown() {
        if (respawnTask != null) {
            respawnTask.cancel();
        }

        saveChests();
        chests.clear();
    }

    /**
     * Chest type configuration class
     */
    public static class ChestType {
        private final String name;
        private final String displayName;
        private final Material material;
        private final String permission;
        private final double cost;
        private final long cooldown;
        private final long respawnTime;
        private final int maxUses;
        private final String rewardPool;
        private final List<String> hologramLines;

        public ChestType(String name, org.bukkit.configuration.ConfigurationSection section) {
            this.name = name;
            this.displayName = section.getString("display-name", name);
            this.material = Material.valueOf(section.getString("material", "CHEST").toUpperCase());
            this.permission = section.getString("permission", "lootchests.open." + name.toLowerCase());
            this.cost = section.getDouble("cost", 0.0);
            this.cooldown = section.getLong("cooldown", 300) * 1000L; // Convert to milliseconds
            this.respawnTime = section.getLong("respawn-time", 300); // Keep in seconds for now
            this.maxUses = section.getInt("max-uses", 1);
            this.rewardPool = section.getString("reward-pool", name.toLowerCase() + "_rewards");
            this.hologramLines = section.getStringList("hologram");
        }

        // Getters
        public String getName() { return name; }
        public String getDisplayName() { return displayName; }
        public Material getMaterial() { return material; }
        public String getPermission() { return permission; }
        public double getCost() { return cost; }
        public long getCooldown() { return cooldown; }
        public long getRespawnTime() { return respawnTime; }
        public int getMaxUses() { return maxUses; }
        public String getRewardPool() { return rewardPool; }
        public List<String> getHologramLines() { return hologramLines; }
    }
}
