package dev.aminyo.jorcenlootchests.managers;

import dev.aminyo.jorcenlootchests.JorcenLootChests;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Manages reward pools and distribution
 */
public class RewardManager {

    private final JorcenLootChests plugin;
    private final Logger logger;
    private final Map<String, RewardPool> rewardPools;
    private final Map<String, RewardRarity> rarities;

    public RewardManager(JorcenLootChests plugin) {
        this.plugin = plugin;
        this.logger = plugin.getPluginLogger();
        this.rewardPools = new HashMap<>();
        this.rarities = new HashMap<>();

        loadRewardConfiguration();
    }

    /**
     * Load reward configuration from file
     */
    private void loadRewardConfiguration() {
        FileConfiguration config = plugin.getConfigManager().getRewardsConfig();

        // Load rarities
        loadRarities(config);

        // Load reward pools
        loadRewardPools(config);

        logger.info("&7Loaded &e" + rewardPools.size() + " &7reward pools and &e" + rarities.size() + " &7rarities!");
    }

    /**
     * Load reward rarities
     */
    private void loadRarities(FileConfiguration config) {
        ConfigurationSection raritiesSection = config.getConfigurationSection("rarities");
        if (raritiesSection == null) {
            logger.warn("&cNo rarities section found in rewards.yml!");
            return;
        }

        for (String rarityName : raritiesSection.getKeys(false)) {
            ConfigurationSection raritySection = raritiesSection.getConfigurationSection(rarityName);
            if (raritySection != null) {
                RewardRarity rarity = new RewardRarity(
                        rarityName.toUpperCase(),
                        raritySection.getString("color", "&f"),
                        raritySection.getString("display-name", rarityName),
                        raritySection.getBoolean("broadcast", false),
                        raritySection.getString("broadcast-message", "")
                );
                rarities.put(rarityName.toUpperCase(), rarity);
            }
        }
    }

    /**
     * Load reward pools
     */
    private void loadRewardPools(FileConfiguration config) {
        ConfigurationSection poolsSection = config.getConfigurationSection("reward-pools");
        if (poolsSection == null) {
            logger.warn("&cNo reward-pools section found in rewards.yml!");
            return;
        }

        for (String poolName : poolsSection.getKeys(false)) {
            ConfigurationSection poolSection = poolsSection.getConfigurationSection(poolName);
            if (poolSection != null) {
                try {
                    RewardPool pool = loadRewardPool(poolName, poolSection);
                    rewardPools.put(poolName, pool);
                    logger.info("&7Loaded reward pool: &e" + poolName + " &7(&e" + pool.getRewards().size() + " rewards&7)");
                } catch (Exception e) {
                    logger.warn("&cFailed to load reward pool: " + poolName + " - " + e.getMessage());
                    e.printStackTrace();
                }
            }
        }
    }

    /**
     * Load a specific reward pool
     */
    /**
     * Load a specific reward pool
     */
    private RewardPool loadRewardPool(String name, ConfigurationSection section) {
        int totalWeight = section.getInt("total-weight", 1000);
        RewardPool pool = new RewardPool(name, totalWeight);

        ConfigurationSection rewardsSection = section.getConfigurationSection("rewards");
        if (rewardsSection == null) {
            logger.warn("&cNo rewards section found in pool: " + name);
            return pool;
        }

        for (String rewardName : rewardsSection.getKeys(false)) {
            ConfigurationSection rewardSection = rewardsSection.getConfigurationSection(rewardName);
            if (rewardSection != null) {
                try {
                    Reward reward = loadReward(rewardName, rewardSection);
                    pool.addReward(reward);
                } catch (Exception e) {
                    logger.warn("&cFailed to load reward: " + rewardName + " - " + e.getMessage());
                }
            }
        }

        return pool;
    }

    /**
     * Load a specific reward
     */
    private Reward loadReward(String name, ConfigurationSection section) {
        String type = section.getString("type", "ITEM").toUpperCase();
        int weight = section.getInt("weight", 100);
        String rarity = section.getString("rarity", "COMMON").toUpperCase();

        Reward reward = new Reward(name, RewardType.valueOf(type), weight, rarity);

        // Load reward data based on type
        switch (reward.getType()) {
            case ITEM:
                loadItemReward(reward, section);
                break;
            case COMMAND:
                loadCommandReward(reward, section);
                break;
        }

        // Load effects
        loadRewardEffects(reward, section);

        return reward;
    }

    /**
     * Load item reward data
     */
    private void loadItemReward(Reward reward, ConfigurationSection section) {
        // Single item
        if (section.isConfigurationSection("item")) {
            ConfigurationSection itemSection = section.getConfigurationSection("item");
            ItemStack item = createItemFromSection(itemSection);
            reward.addItem(item);
        }

        // Multiple items
        if (section.isList("items")) {
            List<Map<?, ?>> itemsList = section.getMapList("items");
            for (Map<?, ?> itemMap : itemsList) {
                ItemStack item = createItemFromMap(itemMap);
                reward.addItem(item);
            }
        }

        // Display item for GUI
        if (section.isConfigurationSection("display-item")) {
            ConfigurationSection displaySection = section.getConfigurationSection("display-item");
            ItemStack displayItem = createItemFromSection(displaySection);
            reward.setDisplayItem(displayItem);
        }
    }

    /**
     * Load command reward data
     */
    private void loadCommandReward(Reward reward, ConfigurationSection section) {
        if (section.isList("commands")) {
            reward.setCommands(section.getStringList("commands"));
        }

        // Display item for command rewards
        if (section.isConfigurationSection("display-item")) {
            ConfigurationSection displaySection = section.getConfigurationSection("display-item");
            ItemStack displayItem = createItemFromSection(displaySection);
            reward.setDisplayItem(displayItem);
        }
    }

    /**
     * Load reward effects
     */
    private void loadRewardEffects(Reward reward, ConfigurationSection section) {
        if (section.isConfigurationSection("effects")) {
            ConfigurationSection effectsSection = section.getConfigurationSection("effects");

            RewardEffects effects = new RewardEffects();
            effects.setParticles(effectsSection.getString("particles"));
            effects.setSound(effectsSection.getString("sound"));
            effects.setFirework(effectsSection.getBoolean("firework", false));
            effects.setLightning(effectsSection.getBoolean("lightning", false));
            effects.setBroadcast(effectsSection.getBoolean("broadcast", false));
            effects.setBroadcastMessage(effectsSection.getString("broadcast-message", ""));

            if (effectsSection.isList("firework-colors")) {
                effects.setFireworkColors(effectsSection.getStringList("firework-colors"));
            }

            reward.setEffects(effects);
        }
    }

    /**
     * Create ItemStack from configuration section
     */
    private ItemStack createItemFromSection(ConfigurationSection section) {
        String materialName = section.getString("material", "STONE");
        Material material;

        try {
            material = Material.valueOf(materialName.toUpperCase());
        } catch (IllegalArgumentException e) {
            logger.warn("&cInvalid material: " + materialName + ", using STONE instead");
            material = Material.STONE;
        }

        int amount = section.getInt("amount", 1);
        ItemStack item = new ItemStack(material, amount);

        // Set item meta
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            // Name
            if (section.contains("name")) {
                meta.setDisplayName(plugin.getVersionUtils().colorize(section.getString("name")));
            }

            // Lore
            if (section.isList("lore")) {
                List<String> lore = new ArrayList<>();
                for (String line : section.getStringList("lore")) {
                    lore.add(plugin.getVersionUtils().colorize(line));
                }
                meta.setLore(lore);
            }

            item.setItemMeta(meta);
        }

        // Enchantments
        if (section.isList("enchantments")) {
            for (String enchantString : section.getStringList("enchantments")) {
                String[] parts = enchantString.split(":");
                if (parts.length == 2) {
                    try {
                        Enchantment enchant = Enchantment.getByName(parts[0].toUpperCase());
                        if (enchant != null) {
                            int level = Integer.parseInt(parts[1]);
                            item.addUnsafeEnchantment(enchant, level);
                        }
                    } catch (Exception e) {
                        logger.warn("&cInvalid enchantment: " + enchantString);
                    }
                }
            }
        }

        return item;
    }

    /**
     * Create ItemStack from map (for multiple items)
     */
    @SuppressWarnings("unchecked")
    private ItemStack createItemFromMap(Map<?, ?> map) {
        String materialName = (String) map.getOrDefault("material", "STONE");
        Material material;

        try {
            material = Material.valueOf(materialName.toUpperCase());
        } catch (IllegalArgumentException e) {
            logger.warn("&cInvalid material: " + materialName + ", using STONE instead");
            material = Material.STONE;
        }

        int amount = (Integer) map.getOrDefault("amount", 1);
        ItemStack item = new ItemStack(material, amount);

        // Set item meta
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            // Name
            if (map.containsKey("name")) {
                meta.setDisplayName(plugin.getVersionUtils().colorize((String) map.get("name")));
            }

            // Lore
            if (map.containsKey("lore") && map.get("lore") instanceof List) {
                List<String> lore = new ArrayList<>();
                for (String line : (List<String>) map.get("lore")) {
                    lore.add(plugin.getVersionUtils().colorize(line));
                }
                meta.setLore(lore);
            }

            item.setItemMeta(meta);
        }

        // Enchantments
        if (map.containsKey("enchantments") && map.get("enchantments") instanceof List) {
            for (String enchantString : (List<String>) map.get("enchantments")) {
                String[] parts = enchantString.split(":");
                if (parts.length == 2) {
                    try {
                        Enchantment enchant = Enchantment.getByName(parts[0].toUpperCase());
                        if (enchant != null) {
                            int level = Integer.parseInt(parts[1]);
                            item.addUnsafeEnchantment(enchant, level);
                        }
                    } catch (Exception e) {
                        logger.warn("&cInvalid enchantment: " + enchantString);
                    }
                }
            }
        }

        return item;
    }

    /**
     * Give reward to player
     */
    public boolean giveReward(Player player, ChestData chestData) {
        String rewardPool = getRewardPoolForChest(chestData.getType());
        if (rewardPool == null) {
            logger.warn("&cNo reward pool found for chest type: " + chestData.getType());
            return false;
        }

        RewardPool pool = rewardPools.get(rewardPool);
        if (pool == null) {
            logger.warn("&cReward pool not loaded: " + rewardPool);
            return false;
        }

        // Select random reward
        Reward reward = pool.selectRandomReward();
        if (reward == null) {
            logger.warn("&cNo reward selected from pool: " + rewardPool);
            return false;
        }

        // Give reward to player
        return giveRewardToPlayer(player, reward, chestData);
    }

    /**
     * Give specific reward to player
     */
    private boolean giveRewardToPlayer(Player player, Reward reward, ChestData chestData) {
        boolean success = false;

        switch (reward.getType()) {
            case ITEM:
                success = giveItemReward(player, reward);
                break;
            case COMMAND:
                success = giveCommandReward(player, reward);
                break;
        }

        if (success) {
            // Play reward effects
            playRewardEffects(player, reward, chestData);

            // Add to history
            addToHistory(player, reward, chestData);

            // Send reward message
            sendRewardMessage(player, reward);
        }

        return success;
    }

    /**
     * Give item reward
     */
    private boolean giveItemReward(Player player, Reward reward) {
        List<ItemStack> items = reward.getItems();
        if (items.isEmpty()) {
            return false;
        }

        // Check inventory space
        if (!hasInventorySpace(player, items)) {
            FileConfiguration config = plugin.getConfigManager().getRewardsConfig();
            String action = config.getString("reward-settings.full-inventory-action", "DROP");

            switch (action.toUpperCase()) {
                case "DENY":
                    player.sendMessage(plugin.getConfigManager().getLanguageConfig().getString("chest.inventory-full"));
                    return false;
                case "DROP":
                    // Drop items at player location
                    for (ItemStack item : items) {
                        player.getWorld().dropItemNaturally(player.getLocation(), item);
                    }
                    break;
                case "STORE":
                    // TODO: Implement storage system for later retrieval
                    break;
                default:
                    // Try to add to inventory anyway
                    for (ItemStack item : items) {
                        player.getInventory().addItem(item);
                    }
                    break;
            }
        } else {
            // Add items to inventory
            for (ItemStack item : items) {
                player.getInventory().addItem(item);
            }
        }

        return true;
    }

    /**
     * Give command reward
     */
    private boolean giveCommandReward(Player player, Reward reward) {
        List<String> commands = reward.getCommands();
        if (commands.isEmpty()) {
            return false;
        }

        for (String command : commands) {
            String processedCommand = command.replace("%player%", player.getName())
                    .replace("%uuid%", player.getUniqueId().toString());

            // Execute command as console
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), processedCommand);
        }

        return true;
    }

    /**
     * Check if player has inventory space
     */
    private boolean hasInventorySpace(Player player, List<ItemStack> items) {
        int emptySlots = 0;
        for (ItemStack slot : player.getInventory().getStorageContents()) {
            if (slot == null || slot.getType() == Material.AIR) {
                emptySlots++;
            }
        }

        return emptySlots >= items.size();
    }

    /**
     * Play reward effects
     */
    private void playRewardEffects(Player player, Reward reward, ChestData chestData) {
        RewardEffects effects = reward.getEffects();
        if (effects == null) {
            return;
        }

        // Particles
        if (effects.getParticles() != null) {
            plugin.getVersionUtils().spawnParticle(player.getWorld(), player.getLocation(),
                    effects.getParticles(), 20, 1.0, 1.0, 1.0, 0.1);
        }

        // Sound
        if (effects.getSound() != null) {
            plugin.getVersionUtils().playSound(player.getWorld(), player.getLocation(),
                    effects.getSound(), 1.0f, 1.0f);
        }

        // Lightning
        if (effects.isLightning()) {
            player.getWorld().strikeLightningEffect(player.getLocation());
        }

        // Firework
        if (effects.isFirework()) {
            plugin.getVersionUtils().spawnFirework(player.getLocation(), effects.getFireworkColors());
        }

        // Broadcast
        if (effects.isBroadcast() && !effects.getBroadcastMessage().isEmpty()) {
            String message = effects.getBroadcastMessage()
                    .replace("%player%", player.getName())
                    .replace("%reward%", reward.getName())
                    .replace("%chest%", chestData.getType());

            Bukkit.broadcastMessage(plugin.getVersionUtils().colorize(message));
        }

        // Check rarity broadcast
        RewardRarity rarity = rarities.get(reward.getRarity());
        if (rarity != null && rarity.isBroadcast() && !rarity.getBroadcastMessage().isEmpty()) {
            String message = rarity.getBroadcastMessage()
                    .replace("%player%", player.getName())
                    .replace("%reward%", reward.getName());

            Bukkit.broadcastMessage(plugin.getVersionUtils().colorize(message));
        }
    }

    /**
     * Add reward to player history
     */
    private void addToHistory(Player player, Reward reward, ChestData chestData) {
        RewardHistory history = new RewardHistory(
                player.getUniqueId(),
                chestData.getId(),
                chestData.getType(),
                reward.getName(),
                reward.getRarity(),
                chestData.getLocation().getWorld().getName(),
                chestData.getLocation().getBlockX(),
                chestData.getLocation().getBlockY(),
                chestData.getLocation().getBlockZ(),
                chestData.getCost()
        );

        plugin.getDatabaseManager().addRewardHistoryAsync(history);
    }

    /**
     * Send reward message to player
     */
    private void sendRewardMessage(Player player, Reward reward) {
        FileConfiguration lang = plugin.getConfigManager().getLanguageConfig();
        String prefix = lang.getString("general.prefix", "");

        // Rarity message
        String rarityKey = "rewards.rarity-" + reward.getRarity().toLowerCase();
        if (lang.contains(rarityKey)) {
            player.sendMessage(prefix + plugin.getVersionUtils().colorize(lang.getString(rarityKey)));
        }

        // Reward received message
        String rewardMessage = lang.getString("rewards.received", "&aYou received: &e%reward%")
                .replace("%reward%", reward.getName());
        player.sendMessage(prefix + plugin.getVersionUtils().colorize(rewardMessage));
    }

    /**
     * Get reward pool for chest type
     */
    private String getRewardPoolForChest(String chestType) {
        ChestManager.ChestType type = plugin.getChestManager().getChestType(chestType);
        return type != null ? type.getRewardPool() : null;
    }

    /**
     * Get reward pool by name
     */
    public RewardPool getRewardPool(String name) {
        return rewardPools.get(name);
    }

    /**
     * Get all reward pools
     */
    public Map<String, RewardPool> getRewardPools() {
        return Collections.unmodifiableMap(rewardPools);
    }

    /**
     * Get reward rarity
     */
    public RewardRarity getRewardRarity(String name) {
        return rarities.get(name.toUpperCase());
    }

    /**
     * Reload reward manager
     */
    public void reload() {
        logger.info("&7Reloading reward manager...");

        rewardPools.clear();
        rarities.clear();

        loadRewardConfiguration();

        logger.info("&aReward manager reloaded successfully!");
    }

    // ================================
    // DATA CLASSES
    // ================================

    /**
     * Reward pool class
     */
    public static class RewardPool {
        private final String name;
        private final int totalWeight;
        private final List<Reward> rewards;

        public RewardPool(String name, int totalWeight) {
            this.name = name;
            this.totalWeight = totalWeight;
            this.rewards = new ArrayList<>();
        }

        public void addReward(Reward reward) {
            rewards.add(reward);
        }

        public Reward selectRandomReward() {
            if (rewards.isEmpty()) {
                return null;
            }

            int randomWeight = ThreadLocalRandom.current().nextInt(totalWeight);
            int currentWeight = 0;

            for (Reward reward : rewards) {
                currentWeight += reward.getWeight();
                if (randomWeight < currentWeight) {
                    return reward;
                }
            }

            // Fallback to last reward
            return rewards.get(rewards.size() - 1);
        }

        public String getName() { return name; }
        public int getTotalWeight() { return totalWeight; }
        public List<Reward> getRewards() { return rewards; }
    }

    /**
     * Reward class
     */
    public static class Reward {
        private final String name;
        private final RewardType type;
        private final int weight;
        private final String rarity;
        private final List<ItemStack> items;
        private final List<String> commands;
        private ItemStack displayItem;
        private RewardEffects effects;

        public Reward(String name, RewardType type, int weight, String rarity) {
            this.name = name;
            this.type = type;
            this.weight = weight;
            this.rarity = rarity;
            this.items = new ArrayList<>();
            this.commands = new ArrayList<>();
        }

        public void addItem(ItemStack item) { items.add(item); }
        public void setCommands(List<String> commands) { this.commands.addAll(commands); }
        public void setDisplayItem(ItemStack displayItem) { this.displayItem = displayItem; }
        public void setEffects(RewardEffects effects) { this.effects = effects; }

        // Getters
        public String getName() { return name; }
        public RewardType getType() { return type; }
        public int getWeight() { return weight; }
        public String getRarity() { return rarity; }
        public List<ItemStack> getItems() { return items; }
        public List<String> getCommands() { return commands; }
        public ItemStack getDisplayItem() { return displayItem; }
        public RewardEffects getEffects() { return effects; }
    }

    /**
     * Reward type enumeration
     */
    public enum RewardType {
        ITEM, COMMAND
    }

    /**
     * Reward rarity class
     */
    public static class RewardRarity {
        private final String name;
        private final String color;
        private final String displayName;
        private final boolean broadcast;
        private final String broadcastMessage;

        public RewardRarity(String name, String color, String displayName, boolean broadcast, String broadcastMessage) {
            this.name = name;
            this.color = color;
            this.displayName = displayName;
            this.broadcast = broadcast;
            this.broadcastMessage = broadcastMessage;
        }

        // Getters
        public String getName() { return name; }
        public String getColor() { return color; }
        public String getDisplayName() { return displayName; }
        public boolean isBroadcast() { return broadcast; }
        public String getBroadcastMessage() { return broadcastMessage; }
    }

    /**
     * Reward effects class
     */
    public static class RewardEffects {
        private String particles;
        private String sound;
        private boolean firework;
        private boolean lightning;
        private boolean broadcast;
        private String broadcastMessage;
        private List<String> fireworkColors;

        public RewardEffects() {
            this.fireworkColors = new ArrayList<>();
        }

        // Getters and setters
        public String getParticles() { return particles; }
        public void setParticles(String particles) { this.particles = particles; }

        public String getSound() { return sound; }
        public void setSound(String sound) { this.sound = sound; }

        public boolean isFirework() { return firework; }
        public void setFirework(boolean firework) { this.firework = firework; }

        public boolean isLightning() { return lightning; }
        public void setLightning(boolean lightning) { this.lightning = lightning; }

        public boolean isBroadcast() { return broadcast; }
        public void setBroadcast(boolean broadcast) { this.broadcast = broadcast; }

        public String getBroadcastMessage() { return broadcastMessage; }
        public void setBroadcastMessage(String broadcastMessage) { this.broadcastMessage = broadcastMessage; }

        public List<String> getFireworkColors() { return fireworkColors; }
        public void setFireworkColors(List<String> fireworkColors) { this.fireworkColors = fireworkColors; }
    }
}
