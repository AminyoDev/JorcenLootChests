package dev.aminyo.jorcenlootchests;

import dev.aminyo.jorcenlootchests.database.DatabaseManager;
import dev.aminyo.jorcenlootchests.managers.AnimationManager;
import dev.aminyo.jorcenlootchests.managers.ChestManager;
import dev.aminyo.jorcenlootchests.managers.RewardManager;
import dev.aminyo.jorcenlootchests.utils.VersionUtils;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * JorcenLootChests - Advanced Loot Chests Plugin
 * Professional loot chest system with Hypixel-style animations
 *
 * @author Jorcen
 * @version 1.0.0
 */
public class JorcenLootChests extends JavaPlugin {

    private static JorcenLootChests instance;
    private static JorcenLootChestsAPI api;

    // Core Managers
    private ConfigManager configManager;
    private DatabaseManager databaseManager;
    private ChestManager chestManager;
    private RewardManager rewardManager;
    private AnimationManager animationManager;
    private HologramManager hologramManager;
    private CooldownManager cooldownManager;
    private GuiManager guiManager;
    private EconomyManager economyManager;

    // Utilities
    private VersionUtils versionUtils;
    private Logger logger;
    private UpdateChecker updateChecker;

    // External integrations
    private Economy economy;
    private boolean placeholderAPIEnabled = false;
    private boolean decentHologramsEnabled = false;
    private boolean vaultEnabled = false;

    @Override
    public void onEnable() {
        long startTime = System.currentTimeMillis();
        instance = this;

        // Initialize logger
        logger = new Logger(this);
        logger.info("&aEnabling JorcenLootChests v" + getDescription().getVersion());

        try {
            // Initialize version utilities first
            versionUtils = new VersionUtils();
            logger.info("&7Detected server version: &e" + versionUtils.getVersionString());

            // Check dependencies
            checkDependencies();

            // Initialize core managers
            initializeManagers();

            // Register commands and listeners
            registerCommands();
            registerListeners();

            // Initialize API
            api = new JorcenLootChestsAPI(this);

            // Load chest data
            chestManager.loadChests();

            // Start metrics and update checker
            startMetrics();
            checkForUpdates();

            long loadTime = System.currentTimeMillis() - startTime;
            logger.info("&aSuccessfully enabled! &7(Took " + loadTime + "ms)");
            logger.info("&7Thank you for using JorcenLootChests!");

        } catch (Exception e) {
            logger.severe("&cFailed to enable plugin: " + e.getMessage());
            e.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        logger.info("&cDisabling JorcenLootChests...");

        try {
            // Save all data
            if (chestManager != null) {
                chestManager.saveChests();
            }

            // Close database connections
            if (databaseManager != null) {
                databaseManager.close();
            }

            // Cancel all tasks
            getServer().getScheduler().cancelTasks(this);

            logger.info("&cSuccessfully disabled JorcenLootChests!");

        } catch (Exception e) {
            logger.severe("&cError during disable: " + e.getMessage());
            e.printStackTrace();
        }

        instance = null;
        api = null;
    }

    /**
     * Check and initialize dependencies
     */
    private void checkDependencies() {
        // Check Vault
        if (getServer().getPluginManager().getPlugin("Vault") != null) {
            setupEconomy();
        }

        // Check PlaceholderAPI
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            placeholderAPIEnabled = true;
            logger.info("&7PlaceholderAPI found! Placeholder support enabled.");
        }

        // Check DecentHolograms
        if (getServer().getPluginManager().getPlugin("DecentHolograms") != null) {
            decentHologramsEnabled = true;
            logger.info("&7DecentHolograms found! Hologram support enabled.");
        }

        logger.info("&7Dependencies checked successfully!");
    }

    /**
     * Setup economy integration
     */
    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            return false;
        }
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            return false;
        }
        economy = rsp.getProvider();
        vaultEnabled = economy != null;
        if (vaultEnabled) {
            logger.info("&7Vault found! Economy support enabled.");
        }
        return vaultEnabled;
    }

    /**
     * Initialize all core managers
     */
    private void initializeManagers() {
        logger.info("&7Initializing core managers...");

        configManager = new ConfigManager(this);
        databaseManager = new DatabaseManager(this);
        cooldownManager = new CooldownManager(this);
        economyManager = new EconomyManager(this);
        rewardManager = new RewardManager(this);
        animationManager = new AnimationManager(this);
        hologramManager = new HologramManager(this);
        chestManager = new ChestManager(this);
        guiManager = new GuiManager(this);

        logger.info("&7All managers initialized successfully!");
    }

    /**
     * Register commands
     */
    private void registerCommands() {
        getCommand("lootchest").setExecutor(new LootChestCommand(this));
        logger.info("&7Commands registered successfully!");
    }

    /**
     * Register event listeners
     */
    private void registerListeners() {
        getServer().getPluginManager().registerEvents(new ChestClickListener(this), this);
        getServer().getPluginManager().registerEvents(new ChestBreakListener(this), this);
        getServer().getPluginManager().registerEvents(new ChestPlaceListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerJoinListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerQuitListener(this), this);
        getServer().getPluginManager().registerEvents(new WorldLoadListener(this), this);
        getServer().getPluginManager().registerEvents(new InventoryClickListener(this), this);

        logger.info("&7Event listeners registered successfully!");
    }

    /**
     * Start metrics collection
     */
    private void startMetrics() {
        if (configManager.getConfig().getBoolean("metrics.enabled", true)) {
            // You can add bStats metrics here if needed
            logger.info("&7Metrics collection started!");
        }
    }

    /**
     * Check for updates
     */
    private void checkForUpdates() {
        if (configManager.getConfig().getBoolean("update-checker.enabled", true)) {
            updateChecker = new UpdateChecker(this);
            updateChecker.checkForUpdates();
        }
    }

    /**
     * Reload the plugin configuration
     */
    public void reloadPlugin() {
        try {
            logger.info("&7Reloading JorcenLootChests...");

            // Save current data
            chestManager.saveChests();

            // Reload configurations
            configManager.reloadConfigs();

            // Reload managers that depend on config
            rewardManager.reload();
            animationManager.reload();
            hologramManager.reload();
            chestManager.reload();

            logger.info("&aSuccessfully reloaded JorcenLootChests!");

        } catch (Exception e) {
            logger.severe("&cFailed to reload plugin: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // Getters for managers and utilities
    public static JorcenLootChests getInstance() {
        return instance;
    }

    public static JorcenLootChestsAPI getApi() {
        return api;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public ChestManager getChestManager() {
        return chestManager;
    }

    public RewardManager getRewardManager() {
        return rewardManager;
    }

    public AnimationManager getAnimationManager() {
        return animationManager;
    }

    public HologramManager getHologramManager() {
        return hologramManager;
    }

    public CooldownManager getCooldownManager() {
        return cooldownManager;
    }

    public GuiManager getGuiManager() {
        return guiManager;
    }

    public EconomyManager getEconomyManager() {
        return economyManager;
    }

    public VersionUtils getVersionUtils() {
        return versionUtils;
    }

    public Logger getPluginLogger() {
        return logger;
    }

    public Economy getEconomy() {
        return economy;
    }

    public boolean isPlaceholderAPIEnabled() {
        return placeholderAPIEnabled;
    }

    public boolean isDecentHologramsEnabled() {
        return decentHologramsEnabled;
    }

    public boolean isVaultEnabled() {
        return vaultEnabled;
    }
}
