package dev.aminyo.jorcenlootchests.managers;

import dev.aminyo.jorcenlootchests.JorcenLootChests;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.text.DecimalFormat;

/**
 * Manages economy integration with Vault
 */
public class EconomyManager {

    private final JorcenLootChests plugin;
    private final Logger logger;

    // Economy settings
    private boolean economyEnabled;
    private String currencySymbol;
    private DecimalFormat currencyFormat;

    public EconomyManager(JorcenLootChests plugin) {
        this.plugin = plugin;
        this.logger = plugin.getPluginLogger();

        loadEconomySettings();
    }

    /**
     * Load economy settings from configuration
     */
    private void loadEconomySettings() {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        economyEnabled = config.getBoolean("economy.enabled", true) && plugin.isVaultEnabled();
        currencySymbol = config.getString("economy.currency-symbol", "$");
        currencyFormat = new DecimalFormat("#,##0.00");

        logger.info("&7Economy settings loaded! Economy: " + (economyEnabled ? "&aEnabled" : "&cDisabled"));
    }

    /**
     * Check if player has enough money
     */
    public boolean hasEnoughMoney(Player player, double amount) {
        if (!economyEnabled || !plugin.isVaultEnabled()) {
            return true; // If economy is disabled, always allow
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            return true;
        }

        return economy.has(player, amount);
    }

    /**
     * Withdraw money from player account
     */
    public boolean withdrawMoney(Player player, double amount) {
        if (!economyEnabled || !plugin.isVaultEnabled()) {
            return true; // If economy is disabled, always succeed
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            return true;
        }

        if (!economy.has(player, amount)) {
            return false;
        }

        return economy.withdrawPlayer(player, amount).transactionSuccess();
    }

    /**
     * Deposit money to player account
     */
    public boolean depositMoney(Player player, double amount) {
        if (!economyEnabled || !plugin.isVaultEnabled()) {
            return true; // If economy is disabled, always succeed
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            return true;
        }

        return economy.depositPlayer(player, amount).transactionSuccess();
    }

    /**
     * Get player balance
     */
    public double getBalance(Player player) {
        if (!economyEnabled || !plugin.isVaultEnabled()) {
            return 0.0;
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            return 0.0;
        }

        return economy.getBalance(player);
    }

    /**
     * Format currency amount
     */
    public String formatCurrency(double amount) {
        if (amount == 0) {
            return "Free";
        }

        return currencySymbol + currencyFormat.format(amount);
    }

    /**
     * Format currency amount without symbol
     */
    public String formatAmount(double amount) {
        return currencyFormat.format(amount);
    }

    /**
     * Get formatted balance for player
     */
    public String getFormattedBalance(Player player) {
        return formatCurrency(getBalance(player));
    }

    /**
     * Apply cost discount based on permissions
     */
    public double applyCostDiscount(Player player, double originalCost) {
        if (!economyEnabled || originalCost <= 0) {
            return originalCost;
        }

        // Check admin bypass
        if (player.hasPermission("lootchests.admin.bypass")) {
            return 0.0;
        }

        // Check discount permissions in order (highest discount first)
        if (player.hasPermission("lootchests.cost.discount.75")) {
            return originalCost * 0.25; // 75% discount
        } else if (player.hasPermission("lootchests.cost.discount.50")) {
            return originalCost * 0.50; // 50% discount
        } else if (player.hasPermission("lootchests.cost.discount.25")) {
            return originalCost * 0.75; // 25% discount
        }

        return originalCost;
    }

    /**
     * Get currency symbol
     */
    public String getCurrencySymbol() {
        return currencySymbol;
    }

    /**
     * Check if economy is enabled
     */
    public boolean isEnabled() {
        return economyEnabled && plugin.isVaultEnabled();
    }

    /**
     * Get economy name
     */
    public String getEconomyName() {
        if (!economyEnabled || !plugin.isVaultEnabled()) {
            return "None";
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            return "None";
        }

        return economy.getName();
    }

    /**
     * Check if economy supports banks
     */
    public boolean hasBankSupport() {
        if (!economyEnabled || !plugin.isVaultEnabled()) {
            return false;
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            return false;
        }

        return economy.hasBankSupport();
    }

    /**
     * Get currency name (singular)
     */
    public String currencyNameSingular() {
        if (!economyEnabled || !plugin.isVaultEnabled()) {
            return "coin";
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            return "coin";
        }

        return economy.currencyNameSingular();
    }

    /**
     * Get currency name (plural)
     */
    public String currencyNamePlural() {
        if (!economyEnabled || !plugin.isVaultEnabled()) {
            return "coins";
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            return "coins";
        }

        return economy.currencyNamePlural();
    }

    /**
     * Create player account if it doesn't exist
     */
    public boolean createPlayerAccount(Player player) {
        if (!economyEnabled || !plugin.isVaultEnabled()) {
            return true;
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            return true;
        }

        if (!economy.hasAccount(player)) {
            return economy.createPlayerAccount(player);
        }

        return true;
    }

    /**
     * Check if player has account
     */
    public boolean hasAccount(Player player) {
        if (!economyEnabled || !plugin.isVaultEnabled()) {
            return true;
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            return true;
        }

        return economy.hasAccount(player);
    }

    /**
     * Reload economy settings
     */
    public void reload() {
        logger.info("&7Reloading economy manager...");

        loadEconomySettings();

        logger.info("&aEconomy manager reloaded successfully!");
    }
}
