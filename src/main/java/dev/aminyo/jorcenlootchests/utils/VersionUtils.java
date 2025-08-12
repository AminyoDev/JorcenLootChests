package dev.aminyo.jorcenlootchests.utils;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Utility class for multi-version compatibility
 */
public class VersionUtils {

    private final String serverVersion;
    private final int majorVersion;
    private final int minorVersion;
    private final boolean isLegacy;

    // Reflection cache
    private Class<?> craftPlayerClass;
    private Class<?> packetPlayOutTitleClass;
    private Class<?> chatComponentTextClass;
    private Class<?> enumTitleActionClass;
    private Method sendPacketMethod;
    private Method getHandleMethod;
    private Constructor<?> titleConstructor;
    private Constructor<?> chatComponentConstructor;

    public VersionUtils() {
        this.serverVersion = Bukkit.getServer().getClass().getPackage().getName().split("\\.")[3];

        // Parse version numbers
        String[] versionParts = serverVersion.substring(1).split("_");
        this.majorVersion = Integer.parseInt(versionParts[0]);
        this.minorVersion = Integer.parseInt(versionParts[1]);
        this.isLegacy = majorVersion < 13 || (majorVersion == 13 && minorVersion < 2);

        initializeReflection();
    }

    /**
     * Initialize reflection for cross-version compatibility
     */
    private void initializeReflection() {
        try {
            // Get CraftPlayer class
            craftPlayerClass = Class.forName("org.bukkit.craftbukkit." + serverVersion + ".entity.CraftPlayer");
            getHandleMethod = craftPlayerClass.getMethod("getHandle");

            // For title packets (1.8-1.16)
            if (majorVersion <= 16) {
                packetPlayOutTitleClass = Class.forName("net.minecraft.server." + serverVersion + ".PacketPlayOutTitle");
                chatComponentTextClass = Class.forName("net.minecraft.server." + serverVersion + ".ChatComponentText");
                enumTitleActionClass = Class.forName("net.minecraft.server." + serverVersion + ".PacketPlayOutTitle$EnumTitleAction");

                chatComponentConstructor = chatComponentTextClass.getConstructor(String.class);
                titleConstructor = packetPlayOutTitleClass.getConstructor(
                        enumTitleActionClass, chatComponentTextClass, int.class, int.class, int.class);

                Class<?> entityPlayerClass = Class.forName("net.minecraft.server." + serverVersion + ".EntityPlayer");
                Class<?> playerConnectionClass = Class.forName("net.minecraft.server." + serverVersion + ".PlayerConnection");
                sendPacketMethod = playerConnectionClass.getMethod("sendPacket",
                        Class.forName("net.minecraft.server." + serverVersion + ".Packet"));
            }

        } catch (Exception e) {
            // Reflection failed - will use fallback methods
        }
    }

    /**
     * Get server version string
     */
    public String getVersionString() {
        return serverVersion + " (" + majorVersion + "." + minorVersion + ")";
    }

    /**
     * Check if server version is legacy (pre-1.13)
     */
    public boolean isLegacy() {
        return isLegacy;
    }

    /**
     * Get major version number
     */
    public int getMajorVersion() {
        return majorVersion;
    }

    /**
     * Get minor version number
     */
    public int getMinorVersion() {
        return minorVersion;
    }

    /**
     * Colorize text with color codes
     */
    public String colorize(String text) {
        if (text == null) {
            return null;
        }
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    /**
     * Play sound at location
     */
    public void playSound(World world, Location location, String soundName, float volume, float pitch) {
        try {
            if (majorVersion >= 9) {
                // Use Sound enum for newer versions
                org.bukkit.Sound sound = org.bukkit.Sound.valueOf(soundName.toUpperCase());
                world.playSound(location, sound, volume, pitch);
            } else {
                // Use string for older versions
                world.playSound(location, soundName.toLowerCase(), volume, pitch);
            }
        } catch (Exception e) {
            // Sound not found or invalid - ignore silently
        }
    }

    /**
     * Spawn particles at location
     */
    public void spawnParticle(World world, Location location, String particleName, int count,
                              double offsetX, double offsetY, double offsetZ, double speed) {
        try {
            if (majorVersion >= 9) {
                // Use Particle enum for newer versions
                org.bukkit.Particle particle = org.bukkit.Particle.valueOf(particleName.toUpperCase());
                world.spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, speed);
            } else {
                // Use reflection for older versions
                spawnParticleLegacy(world, location, particleName, count, offsetX, offsetY, offsetZ, speed);
            }
        } catch (Exception e) {
            // Particle not found or invalid - ignore silently
        }
    }

    /**
     * Spawn particles for legacy versions
     */
    private void spawnParticleLegacy(World world, Location location, String particleName, int count,
                                     double offsetX, double offsetY, double offsetZ, double speed) {
        try {
            // Convert modern particle names to legacy names
            String legacyName = convertToLegacyParticle(particleName);

            // Use deprecated method for 1.8
            world.spigot().playEffect(location, org.bukkit.Effect.valueOf(legacyName),
                    0, 0, (float)offsetX, (float)offsetY, (float)offsetZ, (float)speed, count, 64);
        } catch (Exception e) {
            // Fallback - just ignore
        }
    }

    /**
     * Convert modern particle names to legacy equivalents
     */
    private String convertToLegacyParticle(String modernName) {
        switch (modernName.toUpperCase()) {
            case "ENCHANTMENT_TABLE":
                return "ENCHANTMENT_TABLE";
            case "FIREWORK":
                return "FIREWORKS_SPARK";
            case "SPELL_WITCH":
                return "SPELL";
            case "DRAGON_BREATH":
                return "DRAGON_BREATH";
            case "END_ROD":
                return "END_ROD";
            case "TOTEM":
                return "TOTEM";
            default:
                return "SPELL";
        }
    }

    /**
     * Send title to player
     */
    public void sendTitle(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        if (majorVersion >= 11) {
            // Use modern API
            player.sendTitle(colorize(title), colorize(subtitle), fadeIn, stay, fadeOut);
        } else {
            // Use reflection for older versions
            sendTitleLegacy(player, title, subtitle, fadeIn, stay, fadeOut);
        }
    }

    /**
     * Send title using reflection for legacy versions
     */
    private void sendTitleLegacy(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        try {
            Object craftPlayer = craftPlayerClass.cast(player);
            Object entityPlayer = getHandleMethod.invoke(craftPlayer);
            Object playerConnection = entityPlayer.getClass().getField("playerConnection").get(entityPlayer);

            // Send title
            if (title != null && !title.isEmpty()) {
                Object titleComponent = chatComponentConstructor.newInstance(colorize(title));
                Object titlePacket = titleConstructor.newInstance(
                        enumTitleActionClass.getEnumConstants()[0], // TITLE
                        titleComponent, fadeIn, stay, fadeOut);
                sendPacketMethod.invoke(playerConnection, titlePacket);
            }

            // Send subtitle
            if (subtitle != null && !subtitle.isEmpty()) {
                Object subtitleComponent = chatComponentConstructor.newInstance(colorize(subtitle));
                Object subtitlePacket = titleConstructor.newInstance(
                        enumTitleActionClass.getEnumConstants()[1], // SUBTITLE
                        subtitleComponent, fadeIn, stay, fadeOut);
                sendPacketMethod.invoke(playerConnection, subtitlePacket);
            }

        } catch (Exception e) {
            // Fallback to chat message
            player.sendMessage(colorize(title));
            if (subtitle != null && !subtitle.isEmpty()) {
                player.sendMessage(colorize(subtitle));
            }
        }
    }

    /**
     * Spawn firework at location
     */
    public void spawnFirework(Location location, List<String> colors) {
        World world = location.getWorld();
        if (world == null) {
            return;
        }

        Firework firework = world.spawn(location, Firework.class);
        FireworkMeta meta = firework.getFireworkMeta();

        // Create firework effect
        FireworkEffect.Builder effectBuilder = FireworkEffect.builder()
                .with(FireworkEffect.Type.BALL_LARGE)
                .flicker(true)
                .trail(true);

        // Add colors
        if (colors != null && !colors.isEmpty()) {
            for (String colorName : colors) {
                Color color = parseColor(colorName);
                if (color != null) {
                    effectBuilder.withColor(color);
                }
            }
        } else {
            // Default colors
            effectBuilder.withColor(Color.RED, Color.ORANGE, Color.YELLOW);
        }

        meta.addEffect(effectBuilder.build());
        meta.setPower(1);
        firework.setFireworkMeta(meta);

        // Detonate immediately for effect
        Bukkit.getScheduler().runTaskLater(
                Bukkit.getPluginManager().getPlugin("JorcenLootChests"),
                firework::detonate, 1L);
    }

    /**
     * Parse color from string
     */
    private Color parseColor(String colorName) {
        try {
            switch (colorName.toUpperCase()) {
                case "RED": return Color.RED;
                case "BLUE": return Color.BLUE;
                case "GREEN": return Color.GREEN;
                case "YELLOW": return Color.YELLOW;
                case "ORANGE": return Color.ORANGE;
                case "PURPLE": return Color.PURPLE;
                case "PINK": return Color.FUCHSIA;
                case "WHITE": return Color.WHITE;
                case "BLACK": return Color.BLACK;
                case "GOLD": return Color.fromRGB(255, 215, 0);
                default: return Color.WHITE;
            }
        } catch (Exception e) {
            return Color.WHITE;
        }
    }

    /**
     * Get material by name (handles legacy names)
     */
    public Material getMaterial(String name) {
        try {
            // Try modern name first
            return Material.valueOf(name.toUpperCase());
        } catch (IllegalArgumentException e) {
            // Try legacy conversion
            return getLegacyMaterial(name);
        }
    }

    /**
     * Get legacy material conversion
     */
    private Material getLegacyMaterial(String name) {
        switch (name.toUpperCase()) {
            case "STAINED_GLASS_PANE":
                return isLegacy ? Material.valueOf("STAINED_GLASS_PANE") : Material.BLACK_STAINED_GLASS_PANE;
            case "WOOL":
                return isLegacy ? Material.valueOf("WOOL") : Material.WHITE_WOOL;
            case "STAINED_CLAY":
                return isLegacy ? Material.valueOf("STAINED_CLAY") : Material.WHITE_TERRACOTTA;
            default:
                return Material.STONE;
        }
    }

    /**
     * Check if material exists
     */
    public boolean materialExists(String name) {
        try {
            Material.valueOf(name.toUpperCase());
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Get player ping
     */
    public int getPlayerPing(Player player) {
        try {
            if (majorVersion >= 17) {
                // Use modern API
                return player.getPing();
            } else {
                // Use reflection
                Object craftPlayer = craftPlayerClass.cast(player);
                Object entityPlayer = getHandleMethod.invoke(craftPlayer);
                return (int) entityPlayer.getClass().getField("ping").get(entityPlayer);
            }
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * Check if player is flying
     */
    public boolean isFlying(Player player) {
        return player.isFlying();
    }

    /**
     * Set player flying
     */
    public void setFlying(Player player, boolean flying) {
        player.setFlying(flying);
    }

    /**
     * Get formatted version for display
     */
    public String getFormattedVersion() {
        return "MC " + majorVersion + "." + minorVersion + (isLegacy ? " (Legacy)" : "");
    }
}
