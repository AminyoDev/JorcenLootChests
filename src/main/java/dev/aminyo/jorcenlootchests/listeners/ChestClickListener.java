package dev.aminyo.jorcenlootchests.listeners;


import dev.aminyo.jorcenlootchests.JorcenLootChests;
import dev.aminyo.jorcenlootchests.models.ChestData;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;

/**
 * Handles player interactions with loot chests
 */
public class ChestClickListener implements Listener {

    private final JorcenLootChests plugin;
    private final Logger logger;

    public ChestClickListener(JorcenLootChests plugin) {
        this.plugin = plugin;
        this.logger = plugin.getPluginLogger();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        // Only handle right-click on blocks
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }

        // Check if this is a loot chest
        ChestData chestData = plugin.getChestManager().getChestAt(block.getLocation());
        if (chestData == null) {
            return;
        }

        Player player = event.getPlayer();

        // Cancel the event to prevent normal chest opening
        event.setCancelled(true);

        // Handle chest opening
        handleChestClick(player, chestData);
    }

    /**
     * Handle chest click by player
     */
    private void handleChestClick(Player player, ChestData chestData) {
        FileConfiguration config = plugin.getConfigManager().getConfig();
        FileConfiguration lang = plugin.getConfigManager().getLanguageConfig();
        String prefix = lang.getString("general.prefix", "");

        // Check if player needs to sneak
        if (config.getBoolean("chests.global-settings.require-sneak", false) && !player.isSneaking()) {
            return;
        }

        // Check world restrictions
        if (!isWorldAllowed(player.getWorld().getName())) {
            return;
        }

        // Check adventure mode
        if (player.getGameMode() == org.bukkit.GameMode.ADVENTURE &&
                !config.getBoolean("chests.global-settings.allow-adventure-mode", true)) {
            return;
        }

        // Check interaction distance
        double maxDistance = config.getDouble("chests.global-settings.interaction-distance", 5.0);
        if (player.getLocation().distance(chestData.getLocation()) > maxDistance) {
            return;
        }

        // Check if chest is available
        if (!chestData.isAvailable()) {
            handleUnavailableChest(player, chestData, prefix, lang);
            return;
        }

        // Check permission
        if (!player.hasPermission(chestData.getPermission())) {
            String message = lang.getString("chest.no-permission", "&cYou don't have permission to open this chest!");
            player.sendMessage(prefix + plugin.getVersionUtils().colorize(message));
            return;
        }

        // Check cooldown
        if (plugin.getCooldownManager().isOnCooldown(player, chestData.getType())) {
            long timeLeft = plugin.getCooldownManager().getCooldownTime(player, chestData.getType());
            String timeString = formatTime(timeLeft);
            String message = lang.getString("chest.on-cooldown", "&cYou must wait &e%time% &cbefore opening another chest!")
                    .replace("%time%", timeString);
            player.sendMessage(prefix + plugin.getVersionUtils().colorize(message));
            return;
        }

        // Check cost
        double cost = chestData.getCost();
        if (cost > 0 && plugin.isVaultEnabled()) {
            if (!hasEnoughMoney(player, cost)) {
                String costString = String.format("%.2f", cost);
                String message = lang.getString("chest.insufficient-funds", "&cYou need &e%cost% &cto open this chest!")
                        .replace("%cost%", plugin.getEconomyManager().formatCurrency(cost));
                player.sendMessage(prefix + plugin.getVersionUtils().colorize(message));
                return;
            }
        }

        // Check if player already has an animation running
        if (plugin.getAnimationManager().hasActiveAnimation(player)) {
            return;
        }

        // All checks passed - open chest
        openChest(player, chestData);
    }

    /**
     * Handle unavailable chest
     */
    private void handleUnavailableChest(Player player, ChestData chestData, String prefix, FileConfiguration lang) {
        switch (chestData.getStatus()) {
            case RESPAWNING:
                long timeLeft = chestData.getTimeUntilRespawn();
                String timeString = formatTime(timeLeft);
                String message = lang.getString("chest.respawning", "&eThis chest is respawning. Time left: &c%time%")
                        .replace("%time%", timeString);
                player.sendMessage(prefix + plugin.getVersionUtils().colorize(message));
                break;

            case UNAVAILABLE:
                String unavailableMsg = lang.getString("chest.chest-unavailable", "&cThis chest is currently unavailable!");
                player.sendMessage(prefix + plugin.getVersionUtils().colorize(unavailableMsg));
                break;

            case MAINTENANCE:
                String maintenanceMsg = lang.getString("chest.maintenance", "&cThis chest is under maintenance!");
                player.sendMessage(prefix + plugin.getVersionUtils().colorize(maintenanceMsg));
                break;

            default:
                String defaultMsg = lang.getString("chest.chest-unavailable", "&cThis chest is currently unavailable!");
                player.sendMessage(prefix + plugin.getVersionUtils().colorize(defaultMsg));
                break;
        }
    }

    /**
     * Open chest for player
     */
    private void openChest(Player player, ChestData chestData) {
        FileConfiguration lang = plugin.getConfigManager().getLanguageConfig();
        String prefix = lang.getString("general.prefix", "");

        try {
            // Deduct cost if applicable
            double cost = chestData.getCost();
            if (cost > 0 && plugin.isVaultEnabled()) {
                if (!plugin.getEconomyManager().withdrawMoney(player, cost)) {
                    String message = lang.getString("chest.insufficient-funds", "&cYou need &e%cost% &cto open this chest!")
                            .replace("%cost%", plugin.getEconomyManager().formatCurrency(cost));
                    player.sendMessage(prefix + plugin.getVersionUtils().colorize(message));
                    return;
                }

                // Notify cost deduction
                String costMsg = lang.getString("economy.cost-deducted", "&7Cost deducted: &e%cost%")
                        .replace("%cost%", plugin.getEconomyManager().formatCurrency(cost));
                player.sendMessage(prefix + plugin.getVersionUtils().colorize(costMsg));
            }

            // Set cooldown
            plugin.getCooldownManager().setCooldown(player, chestData.getType());

            // Use the chest
            chestData.use();

            // Save chest data
            plugin.getDatabaseManager().saveChestAsync(chestData);

            // Update hologram
            plugin.getHologramManager().updateHologram(chestData);

            // Get reward
            RewardManager.Reward reward = getRandomReward(chestData);
            if (reward == null) {
                logger.warn("&cNo reward found for chest type: " + chestData.getType());
                String errorMsg = lang.getString("errors.unknown-error", "&cAn unknown error occurred! Please contact an administrator.");
                player.sendMessage(prefix + plugin.getVersionUtils().colorize(errorMsg));
                return;
            }

            // Start animation or give reward directly
            if (plugin.getConfigManager().getConfig().getBoolean("animations.enabled", true)) {
                plugin.getAnimationManager().startAnimation(player, chestData, reward);
            } else {
                // Give reward immediately
                plugin.getRewardManager().giveReward(player, chestData);
            }

            // Update player statistics
            plugin.getDatabaseManager().getPlayerStatsAsync(player.getUniqueId()).thenAccept(stats -> {
                stats.addChestOpen(chestData.getType(), reward.getName(), cost);
                plugin.getDatabaseManager().updatePlayerStatsAsync(stats);
            });

            // Log interaction
            if (plugin.getConfigManager().getChestsConfig().getBoolean("global-settings.log-interactions", true)) {
                logger.info("&7" + player.getName() + " opened " + chestData.getType() + " chest at " +
                        chestData.getLocationString() + " (reward: " + reward.getName() + ")");
            }

            // Play opening sound
            String openingMsg = lang.getString("chest.opening", "&7Opening chest...");
            player.sendMessage(prefix + plugin.getVersionUtils().colorize(openingMsg));

        } catch (Exception e) {
            logger.severe("&cError opening chest for " + player.getName() + ": " + e.getMessage());
            e.printStackTrace();

            String errorMsg = lang.getString("errors.unknown-error", "&cAn unknown error occurred! Please contact an administrator.");
            player.sendMessage(prefix + plugin.getVersionUtils().colorize(errorMsg));
        }
    }

    /**
     * Get random reward for chest
     */
    private RewardManager.Reward getRandomReward(ChestData chestData) {
        String rewardPoolName = getRewardPoolName(chestData.getType());
        if (rewardPoolName == null) {
            return null;
        }

        RewardManager.RewardPool pool = plugin.getRewardManager().getRewardPool(rewardPoolName);
        if (pool == null) {
            return null;
        }

        return pool.selectRandomReward();
    }

    /**
     * Get reward pool name for chest type
     */
    private String getRewardPoolName(String chestType) {
        ChestManager.ChestType type = plugin.getChestManager().getChestType(chestType);
        return type != null ? type.getRewardPool() : null;
    }

    /**
     * Check if world is allowed for chests
     */
    private boolean isWorldAllowed(String worldName) {
        FileConfiguration config = plugin.getConfigManager().getChestsConfig();

        // Check enabled worlds
        if (config.isList("world-settings.enabled-worlds")) {
            List<String> enabledWorlds = config.getStringList("world-settings.enabled-worlds");
            if (!enabledWorlds.isEmpty() && !enabledWorlds.contains(worldName)) {
                return false;
            }
        }

        // Check disabled worlds
        if (config.isList("world-settings.disabled-worlds")) {
            List<String> disabledWorlds = config.getStringList("world-settings.disabled-worlds");
            if (disabledWorlds.contains(worldName)) {
                return false;
            }
        }

        return true;
    }

    /**
     * Check if player has enough money
     */
    private boolean hasEnoughMoney(Player player, double amount) {
        return plugin.getEconomyManager().hasEnoughMoney(player, amount);
    }

    /**
     * Format time duration
     */
    private String formatTime(long milliseconds) {
        if (milliseconds <= 0) {
            return "0s";
        }

        long seconds = milliseconds / 1000;
        long minutes = seconds / 60;
        long hours = minutes / 60;
        long days = hours / 24;

        if (days > 0) {
            return days + "d " + (hours % 24) + "h";
        } else if (hours > 0) {
            return hours + "h " + (minutes % 60) + "m";
        } else if (minutes > 0) {
            return minutes + "m " + (seconds % 60) + "s";
        } else {
            return seconds + "s";
        }
    }
}