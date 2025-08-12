package dev.aminyo.jorcenlootchests.managers;

import dev.aminyo.jorcenlootchests.JorcenLootChests;
import dev.aminyo.jorcenlootchests.models.ChestData;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Manages chest opening animations
 */
public class AnimationManager {

    private final JorcenLootChests plugin;
    private final Logger logger;
    private final Map<UUID, ChestAnimation> activeAnimations;

    // Animation settings
    private boolean animationsEnabled;
    private int animationDuration;
    private int spinSpeed;
    private int slowdownDuration;
    private boolean soundsEnabled;
    private String spinningSound;
    private String slowdownSound;
    private String revealSound;
    private boolean particlesEnabled;
    private String spinningParticle;
    private String revealParticle;

    public AnimationManager(JorcenLootChests plugin) {
        this.plugin = plugin;
        this.logger = plugin.getPluginLogger();
        this.activeAnimations = new ConcurrentHashMap<>();

        loadAnimationSettings();
    }

    /**
     * Load animation settings from configuration
     */
    private void loadAnimationSettings() {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        animationsEnabled = config.getBoolean("animations.enabled", true);
        animationDuration = config.getInt("animations.duration", 60);
        spinSpeed = config.getInt("animations.spin-speed", 3);
        slowdownDuration = config.getInt("animations.slowdown-duration", 20);

        // Sound settings
        soundsEnabled = config.getBoolean("animations.sounds.enabled", true);
        spinningSound = config.getString("animations.sounds.spinning", "BLOCK_NOTE_BLOCK_PLING");
        slowdownSound = config.getString("animations.sounds.slowdown", "BLOCK_NOTE_BLOCK_BASS");
        revealSound = config.getString("animations.sounds.reveal", "ENTITY_PLAYER_LEVELUP");

        // Particle settings
        particlesEnabled = config.getBoolean("animations.particles.enabled", true);
        spinningParticle = config.getString("animations.particles.spinning", "ENCHANTMENT_TABLE");
        revealParticle = config.getString("animations.particles.reveal", "FIREWORK");

        logger.info("&7Animation settings loaded! Animations: " + (animationsEnabled ? "&aEnabled" : "&cDisabled"));
    }

    /**
     * Start chest opening animation
     */
    public void startAnimation(Player player, ChestData chestData, RewardManager.Reward finalReward) {
        if (!animationsEnabled) {
            // Give reward immediately without animation
            plugin.getRewardManager().giveReward(player, chestData);
            return;
        }

        // Check if player already has an animation running
        if (activeAnimations.containsKey(player.getUniqueId())) {
            return;
        }

        // Create animation GUI
        String title = plugin.getConfigManager().getGuiConfig().getString("animation-gui.title", "&6&lLoot Chest - Opening...");
        title = plugin.getVersionUtils().colorize(title);

        int size = plugin.getConfigManager().getGuiConfig().getInt("animation-gui.size", 3) * 9;
        Inventory animationGUI = Bukkit.createInventory(new AnimationInventoryHolder(), size, title);

        // Setup GUI layout
        setupAnimationGUI(animationGUI);

        // Open GUI for player
        player.openInventory(animationGUI);

        // Start animation
        ChestAnimation animation = new ChestAnimation(player, chestData, finalReward, animationGUI);
        activeAnimations.put(player.getUniqueId(), animation);
        animation.start();

        logger.info("&7Started animation for " + player.getName() + " (chest: " + chestData.getType() + ")");
    }

    /**
     * Setup animation GUI layout
     */
    private void setupAnimationGUI(Inventory gui) {
        FileConfiguration guiConfig = plugin.getConfigManager().getGuiConfig();

        // Fill with filler items
        if (guiConfig.getBoolean("animation-gui.filler.enabled", true)) {
            String materialName = guiConfig.getString("animation-gui.filler.material", "BLACK_STAINED_GLASS_PANE");
            String name = guiConfig.getString("animation-gui.filler.name", " ");

            Material material;
            try {
                material = Material.valueOf(materialName.toUpperCase());
            } catch (IllegalArgumentException e) {
                material = Material.BLACK_STAINED_GLASS_PANE;
            }

            ItemStack filler = new ItemStack(material);
            ItemMeta meta = filler.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(plugin.getVersionUtils().colorize(name));
                filler.setItemMeta(meta);
            }

            // Fill all slots
            for (int i = 0; i < gui.getSize(); i++) {
                gui.setItem(i, filler);
            }
        }

        // Add border items
        if (guiConfig.getBoolean("animation-gui.border.enabled", true)) {
            String materialName = guiConfig.getString("animation-gui.border.material", "GRAY_STAINED_GLASS_PANE");
            String name = guiConfig.getString("animation-gui.border.name", " ");

            Material material;
            try {
                material = Material.valueOf(materialName.toUpperCase());
            } catch (IllegalArgumentException e) {
                material = Material.GRAY_STAINED_GLASS_PANE;
            }

            ItemStack border = new ItemStack(material);
            ItemMeta meta = border.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(plugin.getVersionUtils().colorize(name));
                border.setItemMeta(meta);
            }

            // Set border slots
            List<Integer> borderSlots = guiConfig.getIntegerList("animation-gui.border.slots");
            for (int slot : borderSlots) {
                if (slot >= 0 && slot < gui.getSize()) {
                    gui.setItem(slot, border);
                }
            }
        }
    }

    /**
     * Get animation items for spinning
     */
    private List<ItemStack> getAnimationItems() {
        FileConfiguration guiConfig = plugin.getConfigManager().getGuiConfig();
        List<ItemStack> items = new ArrayList<>();

        if (guiConfig.isList("animation-gui.animation-items")) {
            List<Map<?, ?>> itemMaps = guiConfig.getMapList("animation-gui.animation-items");

            for (Map<?, ?> itemMap : itemMaps) {
                String materialName = (String) itemMap.getOrDefault("material", "STONE");
                String name = (String) itemMap.getOrDefault("name", "?");

                Material material;
                try {
                    material = Material.valueOf(materialName.toUpperCase());
                } catch (IllegalArgumentException e) {
                    material = Material.STONE;
                }

                ItemStack item = new ItemStack(material);
                ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName(plugin.getVersionUtils().colorize(name));
                    item.setItemMeta(meta);
                }

                items.add(item);
            }
        }

        // Add default items if none configured
        if (items.isEmpty()) {
            addDefaultAnimationItems(items);
        }

        return items;
    }

    /**
     * Add default animation items
     */
    private void addDefaultAnimationItems(List<ItemStack> items) {
        Material[] materials = {
                Material.COAL, Material.IRON_INGOT, Material.GOLD_INGOT,
                Material.DIAMOND, Material.EMERALD
        };

        for (Material material : materials) {
            ItemStack item = new ItemStack(material);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(plugin.getVersionUtils().colorize("&f?"));
                item.setItemMeta(meta);
            }
            items.add(item);
        }
    }

    /**
     * Stop animation for player
     */
    public void stopAnimation(Player player) {
        ChestAnimation animation = activeAnimations.remove(player.getUniqueId());
        if (animation != null) {
            animation.stop();
        }
    }

    /**
     * Check if player has active animation
     */
    public boolean hasActiveAnimation(Player player) {
        return activeAnimations.containsKey(player.getUniqueId());
    }

    /**
     * Reload animation settings
     */
    public void reload() {
        logger.info("&7Reloading animation manager...");

        // Stop all active animations
        for (ChestAnimation animation : activeAnimations.values()) {
            animation.stop();
        }
        activeAnimations.clear();

        // Reload settings
        loadAnimationSettings();

        logger.info("&aAnimation manager reloaded successfully!");
    }

    /**
     * Chest animation class
     */
    private class ChestAnimation {
        private final Player player;
        private final ChestData chestData;
        private final RewardManager.Reward finalReward;
        private final Inventory gui;
        private final List<ItemStack> animationItems;
        private final int centerSlot;

        private BukkitTask animationTask;
        private int currentTick;
        private boolean isSlowingDown;
        private int itemIndex;

        public ChestAnimation(Player player, ChestData chestData, RewardManager.Reward finalReward, Inventory gui) {
            this.player = player;
            this.chestData = chestData;
            this.finalReward = finalReward;
            this.gui = gui;
            this.animationItems = getAnimationItems();
            this.centerSlot = plugin.getConfigManager().getGuiConfig().getInt("animation-gui.animation-slot", 13);
            this.currentTick = 0;
            this.isSlowingDown = false;
            this.itemIndex = 0;
        }

        public void start() {
            animationTask = new BukkitRunnable() {
                @Override
                public void run() {
                    tick();
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        public void stop() {
            if (animationTask != null) {
                animationTask.cancel();
                animationTask = null;
            }
        }

        private void tick() {
            currentTick++;

            // Check if animation should end
            if (currentTick >= animationDuration) {
                finishAnimation();
                return;
            }

            // Check if we should start slowing down
            if (!isSlowingDown && currentTick >= (animationDuration - slowdownDuration)) {
                isSlowingDown = true;
                playSlowdownSound();
            }

            // Update spinning items
            updateSpinningItems();

            // Play spinning sounds and particles
            if (!isSlowingDown && currentTick % 5 == 0) {
                playSpinningEffects();
            }
        }

        private void updateSpinningItems() {
            if (animationItems.isEmpty()) {
                return;
            }

            int speed = isSlowingDown ? Math.max(1, spinSpeed - (currentTick - (animationDuration - slowdownDuration))) : spinSpeed;

            if (currentTick % Math.max(1, 4 - speed) == 0) {
                itemIndex = (itemIndex + 1) % animationItems.size();
                ItemStack currentItem = animationItems.get(itemIndex);

                if (centerSlot >= 0 && centerSlot < gui.getSize()) {
                    gui.setItem(centerSlot, currentItem);
                }
            }
        }

        private void playSpinningEffects() {
            if (soundsEnabled && spinningSound != null) {
                plugin.getVersionUtils().playSound(player.getWorld(), player.getLocation(), spinningSound, 0.5f, 1.0f);
            }

            if (particlesEnabled && spinningParticle != null) {
                plugin.getVersionUtils().spawnParticle(player.getWorld(), player.getLocation().add(0, 1, 0),
                        spinningParticle, 5, 0.5, 0.5, 0.5, 0.1);
            }
        }

        private void playSlowdownSound() {
            if (soundsEnabled && slowdownSound != null) {
                plugin.getVersionUtils().playSound(player.getWorld(), player.getLocation(), slowdownSound, 1.0f, 0.8f);
            }
        }

        private void finishAnimation() {
            stop();
            activeAnimations.remove(player.getUniqueId());

            // Show final reward
            ItemStack rewardItem = finalReward.getDisplayItem();
            if (rewardItem == null && !finalReward.getItems().isEmpty()) {
                rewardItem = finalReward.getItems().get(0);
            }

            if (rewardItem != null && centerSlot >= 0 && centerSlot < gui.getSize()) {
                // Create display item with rarity colors
                ItemStack displayItem = rewardItem.clone();
                ItemMeta meta = displayItem.getItemMeta();
                if (meta != null) {
                    RewardManager.RewardRarity rarity = plugin.getRewardManager().getRewardRarity(finalReward.getRarity());
                    if (rarity != null) {
                        String displayName = meta.getDisplayName();
                        if (displayName == null || displayName.isEmpty()) {
                            displayName = displayItem.getType().name();
                        }
                        meta.setDisplayName(plugin.getVersionUtils().colorize(rarity.getColor() + displayName));

                        // Add rarity to lore
                        List<String> lore = meta.getLore();
                        if (lore == null) {
                            lore = new ArrayList<>();
                        }
                        lore.add("");
                        lore.add(plugin.getVersionUtils().colorize(rarity.getColor() + rarity.getDisplayName() + " Reward"));
                        meta.setLore(lore);
                    }
                    displayItem.setItemMeta(meta);
                }

                gui.setItem(centerSlot, displayItem);
            }

            // Play reveal effects
            playRevealEffects();

            // Give reward to player
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                plugin.getRewardManager().giveReward(player, chestData);

                // Close GUI after delay
                FileConfiguration guiConfig = plugin.getConfigManager().getGuiConfig();
                int displayTime = guiConfig.getInt("animation-gui.reward-display.display-time", 60);

                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline() && player.getOpenInventory().getTopInventory().equals(gui)) {
                        player.closeInventory();
                    }
                }, displayTime);

            }, 10L); // Small delay before giving reward
        }

        private void playRevealEffects() {
            // Sound
            if (soundsEnabled && revealSound != null) {
                plugin.getVersionUtils().playSound(player.getWorld(), player.getLocation(), revealSound, 1.0f, 1.0f);
            }

            // Particles
            if (particlesEnabled && revealParticle != null) {
                plugin.getVersionUtils().spawnParticle(player.getWorld(), player.getLocation().add(0, 1, 0),
                        revealParticle, 20, 1.0, 1.0, 1.0, 0.2);
            }

            // GUI particles
            FileConfiguration guiConfig = plugin.getConfigManager().getGuiConfig();
            if (guiConfig.getBoolean("animation-gui.reward-display.particles.enabled", true)) {
                String particleType = guiConfig.getString("animation-gui.reward-display.particles.type", "FIREWORK");
                int amount = guiConfig.getInt("animation-gui.reward-display.particles.amount", 10);

                plugin.getVersionUtils().spawnParticle(player.getWorld(), player.getLocation(),
                        particleType, amount, 2.0, 2.0, 2.0, 0.1);
            }

            // Title messages
            sendRevealTitle();
        }

        private void sendRevealTitle() {
            RewardManager.RewardRarity rarity = plugin.getRewardManager().getRewardRarity(finalReward.getRarity());
            if (rarity != null) {
                String title = rarity.getColor() + rarity.getDisplayName().toUpperCase() + " REWARD!";
                String subtitle = "&7You received: " + rarity.getColor() + finalReward.getName();

                plugin.getVersionUtils().sendTitle(player, title, subtitle, 10, 40, 20);
            }
        }
    }

    /**
     * Custom inventory holder for animation GUI
     */
    private static class AnimationInventoryHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }
}
