package dev.aminyo.jorcenlootchests;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/**
 * Manages all configuration files for the plugin
 */
public class ConfigManager {

    private final JorcenLootChests plugin;
    private final Logger logger;
    private final Map<String, FileConfiguration> configs;
    private final Map<String, File> configFiles;

    // Config file names
    public static final String MAIN_CONFIG = "config";
    public static final String CHESTS_CONFIG = "chests";
    public static final String REWARDS_CONFIG = "rewards";
    public static final String LANGUAGE_CONFIG = "language";
    public static final String GUI_CONFIG = "gui";

    public ConfigManager(JorcenLootChests plugin) {
        this.plugin = plugin;
        this.logger = plugin.getPluginLogger();
        this.configs = new HashMap<>();
        this.configFiles = new HashMap<>();

        initializeConfigs();
    }

    /**
     * Initialize all configuration files
     */
    private void initializeConfigs() {
        logger.info("&7Initializing configuration files...");

        // Create plugin data folder if it doesn't exist
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }

        // Initialize all config files
        createConfig(MAIN_CONFIG, "config.yml");
        createConfig(CHESTS_CONFIG, "chests.yml");
        createConfig(REWARDS_CONFIG, "rewards.yml");
        createConfig(LANGUAGE_CONFIG, "languages/en-language.yml");
        createConfig(GUI_CONFIG, "gui.yml");

        logger.info("&7Configuration files initialized successfully!");
    }

    /**
     * Create and load a configuration file
     */
    private void createConfig(String name, String fileName) {
        File file = new File(plugin.getDataFolder(), fileName);

        // Create directories if needed
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        // Copy default file from resources if it doesn't exist
        if (!file.exists()) {
            try (InputStream inputStream = plugin.getResource(fileName)) {
                if (inputStream != null) {
                    Files.copy(inputStream, file.toPath());
                    logger.info("&7Created default configuration: &e" + fileName);
                } else {
                    logger.warn("&cCould not find default configuration in resources: " + fileName);
                    // Create empty file
                    try {
                        file.createNewFile();
                    } catch (IOException e) {
                        logger.severe("&cFailed to create config file: " + fileName);
                        e.printStackTrace();
                    }
                }
            } catch (IOException e) {
                logger.severe("&cFailed to copy default config: " + fileName);
                e.printStackTrace();
            }
        }

        // Load the configuration
        FileConfiguration config = YamlConfiguration.loadConfiguration(file);
        configs.put(name, config);
        configFiles.put(name, file);
    }

    /**
     * Get a configuration by name
     */
    public FileConfiguration getConfig(String name) {
        return configs.get(name);
    }

    /**
     * Get the main config.yml
     */
    public FileConfiguration getConfig() {
        return getConfig(MAIN_CONFIG);
    }

    /**
     * Get the chests.yml config
     */
    public FileConfiguration getChestsConfig() {
        return getConfig(CHESTS_CONFIG);
    }

    /**
     * Get the rewards.yml config
     */
    public FileConfiguration getRewardsConfig() {
        return getConfig(REWARDS_CONFIG);
    }

    /**
     * Get the language config
     */
    public FileConfiguration getLanguageConfig() {
        return getConfig(LANGUAGE_CONFIG);
    }

    /**
     * Get the GUI config
     */
    public FileConfiguration getGuiConfig() {
        return getConfig(GUI_CONFIG);
    }

    /**
     * Save a specific configuration file
     */
    public void saveConfig(String name) {
        FileConfiguration config = configs.get(name);
        File file = configFiles.get(name);

        if (config == null || file == null) {
            logger.warn("&cTried to save non-existent config: " + name);
            return;
        }

        try {
            config.save(file);
        } catch (IOException e) {
            logger.severe("&cFailed to save config: " + name);
            e.printStackTrace();
        }
    }

    /**
     * Save all configuration files
     */
    public void saveAllConfigs() {
        for (String name : configs.keySet()) {
            saveConfig(name);
        }
    }

    /**
     * Reload a specific configuration file
     */
    public void reloadConfig(String name) {
        File file = configFiles.get(name);
        if (file == null) {
            logger.warn("&cTried to reload non-existent config: " + name);
            return;
        }

        FileConfiguration config = YamlConfiguration.loadConfiguration(file);
        configs.put(name, config);
    }

    /**
     * Reload all configuration files
     */
    public void reloadConfigs() {
        logger.info("&7Reloading all configuration files...");

        for (String name : configs.keySet()) {
            reloadConfig(name);
        }

        logger.info("&7All configuration files reloaded successfully!");
    }

    /**
     * Check if a config value exists with a default
     */
    @SuppressWarnings("unchecked")
    public <T> T getConfigValue(String configName, String path, T defaultValue) {
        FileConfiguration config = getConfig(configName);
        if (config == null) {
            return defaultValue;
        }

        Object value = config.get(path);
        if (value == null) {
            return defaultValue;
        }

        try {
            return (T) value;
        } catch (ClassCastException e) {
            logger.warn("&cInvalid config value type for " + configName + "." + path + ", using default");
            return defaultValue;
        }
    }

    /**
     * Get configuration file by name
     */
    public File getConfigFile(String name) {
        return configFiles.get(name);
    }

    /**
     * Check if configuration exists
     */
    public boolean hasConfig(String name) {
        return configs.containsKey(name);
    }
}
