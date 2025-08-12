package com.jorcen.lootchests.database;

import com.jorcen.lootchests.JorcenLootChests;
import com.jorcen.lootchests.models.ChestData;
import com.jorcen.lootchests.models.PlayerStats;
import com.jorcen.lootchests.models.RewardHistory;
import com.jorcen.lootchests.utils.Logger;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages all database operations for the plugin
 */
public class DatabaseManager {
    
    private final JorcenLootChests plugin;
    private final Logger logger;
    private HikariDataSource dataSource;
    private final Map<String, PreparedStatement> statementCache;
    
    // Database type
    private DatabaseType databaseType;
    
    // SQL Queries
    private static final String CREATE_CHESTS_TABLE = 
        "CREATE TABLE IF NOT EXISTS lc_chests (" +
        "id INTEGER PRIMARY KEY %s, " +
        "world VARCHAR(255) NOT NULL, " +
        "x INTEGER NOT NULL, " +
        "y INTEGER NOT NULL, " +
        "z INTEGER NOT NULL, " +
        "type VARCHAR(50) NOT NULL, " +
        "status VARCHAR(20) DEFAULT 'AVAILABLE', " +
        "uses_current INTEGER DEFAULT 0, " +
        "last_respawn BIGINT DEFAULT 0, " +
        "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
        "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP" +
        ")";
    
    private static final String CREATE_PLAYER_STATS_TABLE = 
        "CREATE TABLE IF NOT EXISTS lc_player_stats (" +
        "uuid VARCHAR(36) PRIMARY KEY, " +
        "username VARCHAR(16) NOT NULL, " +
        "total_opens INTEGER DEFAULT 0, " +
        "common_opens INTEGER DEFAULT 0, " +
        "rare_opens INTEGER DEFAULT 0, " +
        "epic_opens INTEGER DEFAULT 0, " +
        "legendary_opens INTEGER DEFAULT 0, " +
        "mythic_opens INTEGER DEFAULT 0, " +
        "total_money_spent DECIMAL(15,2) DEFAULT 0.00, " +
        "last_reward TEXT, " +
        "first_open TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
        "last_open TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP" +
        ")";
    
    private static final String CREATE_REWARD_HISTORY_TABLE = 
        "CREATE TABLE IF NOT EXISTS lc_reward_history (" +
        "id INTEGER PRIMARY KEY %s, " +
        "player_uuid VARCHAR(36) NOT NULL, " +
        "chest_id INTEGER, " +
        "chest_type VARCHAR(50) NOT NULL, " +
        "reward_name TEXT NOT NULL, " +
        "reward_rarity VARCHAR(20) NOT NULL, " +
        "world VARCHAR(255) NOT NULL, " +
        "x INTEGER NOT NULL, " +
        "y INTEGER NOT NULL, " +
        "z INTEGER NOT NULL, " +
        "cost DECIMAL(15,2) DEFAULT 0.00, " +
        "timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
        "FOREIGN KEY (chest_id) REFERENCES lc_chests(id) ON DELETE SET NULL" +
        ")";
    
    private static final String CREATE_COOLDOWNS_TABLE = 
        "CREATE TABLE IF NOT EXISTS lc_cooldowns (" +
        "player_uuid VARCHAR(36) NOT NULL, " +
        "chest_type VARCHAR(50) NOT NULL, " +
        "cooldown_until BIGINT NOT NULL, " +
        "PRIMARY KEY (player_uuid, chest_type)" +
        ")";
    
    public DatabaseManager(JorcenLootChests plugin) {
        this.plugin = plugin;
        this.logger = plugin.getPluginLogger();
        this.statementCache = new ConcurrentHashMap<>();
        
        initializeDatabase();
    }
    
    /**
     * Initialize database connection and tables
     */
    private void initializeDatabase() {
        try {
            FileConfiguration config = plugin.getConfigManager().getConfig();
            String type = config.getString("database.type", "SQLITE").toUpperCase();
            
            this.databaseType = DatabaseType.valueOf(type);
            logger.info("&7Initializing &e" + databaseType + " &7database...");
            
            switch (databaseType) {
                case SQLITE:
                    initializeSQLite(config);
                    break;
                case MYSQL:
                    initializeMySQL(config);
                    break;
                default:
                    throw new IllegalArgumentException("Unsupported database type: " + type);
            }
            
            createTables();
            logger.info("&7Database initialized successfully!");
            
        } catch (Exception e) {
            logger.severe("&cFailed to initialize database: " + e.getMessage());
            e.printStackTrace();
            plugin.getServer().getPluginManager().disablePlugin(plugin);
        }
    }
    
    /**
     * Initialize SQLite database
     */
    private void initializeSQLite(FileConfiguration config) {
        String fileName = config.getString("database.sqlite.file", "lootchests.db");
        File dbFile = new File(plugin.getDataFolder(), fileName);
        
        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setDriverClassName("org.sqlite.JDBC");
        hikariConfig.setJdbcUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
        hikariConfig.setMaximumPoolSize(1); // SQLite doesn't support multiple connections well
        hikariConfig.setConnectionTimeout(30000);
        hikariConfig.setIdleTimeout(600000);
        hikariConfig.setMaxLifetime(1800000);
        
        this.dataSource = new HikariDataSource(hikariConfig);
    }
    
    /**
     * Initialize MySQL database
     */
    private void initializeMySQL(FileConfiguration config) {
        String host = config.getString("database.mysql.host", "localhost");
        int port = config.getInt("database.mysql.port", 3306);
        String database = config.getString("database.mysql.database", "lootchests");
        String username = config.getString("database.mysql.username", "username");
        String password = config.getString("database.mysql.password", "password");
        
        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setDriverClassName("com.mysql.cj.jdbc.Driver");
        hikariConfig.setJdbcUrl(String.format("jdbc:mysql://%s:%d/%s?useSSL=false&serverTimezone=UTC", host, port, database));
        hikariConfig.setUsername(username);
        hikariConfig.setPassword(password);
        
        // Pool settings
        hikariConfig.setMaximumPoolSize(config.getInt("database.mysql.pool.maximum-pool-size", 10));
        hikariConfig.setMinimumIdle(config.getInt("database.mysql.pool.minimum-idle", 2));
        hikariConfig.setConnectionTimeout(config.getInt("database.mysql.pool.connection-timeout", 30000));
        hikariConfig.setIdleTimeout(config.getInt("database.mysql.pool.idle-timeout", 600000));
        hikariConfig.setMaxLifetime(config.getInt("database.mysql.pool.max-lifetime", 1800000));
        
        this.dataSource = new HikariDataSource(hikariConfig);
    }
    
    /**
     * Create database tables
     */
    private void createTables() {
        try (Connection connection = getConnection()) {
            String autoIncrement = databaseType == DatabaseType.SQLITE ? "AUTOINCREMENT" : "AUTO_INCREMENT";
            
            // Create chests table
            try (Statement stmt = connection.createStatement()) {
                stmt.execute(String.format(CREATE_CHESTS_TABLE, autoIncrement));
            }
            
            // Create player stats table
            try (Statement stmt = connection.createStatement()) {
                stmt.execute(CREATE_PLAYER_STATS_TABLE);
            }
            
            // Create reward history table
            try (Statement stmt = connection.createStatement()) {
                stmt.execute(String.format(CREATE_REWARD_HISTORY_TABLE, autoIncrement));
            }
            
            // Create cooldowns table
            try (Statement stmt = connection.createStatement()) {
                stmt.execute(CREATE_COOLDOWNS_TABLE);
            }
            
            // Create indexes for better performance
            createIndexes(connection);
            
        } catch (SQLException e) {
            logger.severe("&cFailed to create database tables: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    /**
     * Create database indexes for better performance
     */
    private void createIndexes(Connection connection) {
        String[] indexes = {
            "CREATE INDEX IF NOT EXISTS idx_chests_location ON lc_chests(world, x, y, z)",
            "CREATE INDEX IF NOT EXISTS idx_chests_type ON lc_chests(type)",
            "CREATE INDEX IF NOT EXISTS idx_chests_status ON lc_chests(status)",
            "CREATE INDEX IF NOT EXISTS idx_history_player ON lc_reward_history(player_uuid)",
            "CREATE INDEX IF NOT EXISTS idx_history_chest ON lc_reward_history(chest_type)",
            "CREATE INDEX IF NOT EXISTS idx_history_timestamp ON lc_reward_history(timestamp)",
            "CREATE INDEX IF NOT EXISTS idx_cooldowns_player ON lc_cooldowns(player_uuid)"
        };
        
        for (String index : indexes) {
            try (Statement stmt = connection.createStatement()) {
                stmt.execute(index);
            } catch (SQLException e) {
                // Ignore if index already exists
                if (!e.getMessage().contains("already exists")) {
                    logger.warn("&cFailed to create index: " + e.getMessage());
                }
            }
        }
    }
    
    /**
     * Get database connection
     */
    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }
    
    // ================================
    // CHEST DATA OPERATIONS
    // ================================
    
    /**
     * Save chest data to database
     */
    public CompletableFuture<Void> saveChestAsync(ChestData chestData) {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = getConnection()) {
                String sql = "INSERT OR REPLACE INTO lc_chests (id, world, x, y, z, type, status, uses_current, last_respawn) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
                if (databaseType == DatabaseType.MYSQL) {
                    sql = "INSERT INTO lc_chests (id, world, x, y, z, type, status, uses_current, last_respawn) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE world=VALUES(world), x=VALUES(x), y=VALUES(y), z=VALUES(z), type=VALUES(type), status=VALUES(status), uses_current=VALUES(uses_current), last_respawn=VALUES(last_respawn)";
                }
                
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setInt(1, chestData.getId());
                    stmt.setString(2, chestData.getLocation().getWorld().getName());
                    stmt.setInt(3, chestData.getLocation().getBlockX());
                    stmt.setInt(4, chestData.getLocation().getBlockY());
                    stmt.setInt(5, chestData.getLocation().getBlockZ());
                    stmt.setString(6, chestData.getType());
                    stmt.setString(7, chestData.getStatus().name());
                    stmt.setInt(8, chestData.getCurrentUses());
                    stmt.setLong(9, chestData.getLastRespawn());
                    stmt.executeUpdate();
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to save chest data: " + e.getMessage());
                e.printStackTrace();
            }
        });
    }
    
    /**
     * Load all chest data from database
     */
    public CompletableFuture<List<ChestData>> loadChestsAsync() {
        return CompletableFuture.supplyAsync(() -> {
            List<ChestData> chests = new ArrayList<>();
            
            try (Connection connection = getConnection()) {
                String sql = "SELECT * FROM lc_chests";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    ResultSet rs = stmt.executeQuery();
                    
                    while (rs.next()) {
                        Location location = new Location(
                            Bukkit.getWorld(rs.getString("world")),
                            rs.getInt("x"),
                            rs.getInt("y"),
                            rs.getInt("z")
                        );
                        
                        if (location.getWorld() != null) {
                            ChestData chestData = new ChestData(
                                rs.getInt("id"),
                                location,
                                rs.getString("type")
                            );
                            chestData.setStatus(ChestData.ChestStatus.valueOf(rs.getString("status")));
                            chestData.setCurrentUses(rs.getInt("uses_current"));
                            chestData.setLastRespawn(rs.getLong("last_respawn"));
                            
                            chests.add(chestData);
                        }
                    }
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to load chest data: " + e.getMessage());
                e.printStackTrace();
            }
            
            return chests;
        });
    }
    
    /**
     * Remove chest from database
     */
    public CompletableFuture<Void> removeChestAsync(int chestId) {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = getConnection()) {
                String sql = "DELETE FROM lc_chests WHERE id = ?";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setInt(1, chestId);
                    stmt.executeUpdate();
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to remove chest: " + e.getMessage());
                e.printStackTrace();
            }
        });
    }
    
    // ================================
    // PLAYER STATISTICS OPERATIONS
    // ================================
    
    /**
     * Get player statistics
     */
    public CompletableFuture<PlayerStats> getPlayerStatsAsync(UUID playerUUID) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = getConnection()) {
                String sql = "SELECT * FROM lc_player_stats WHERE uuid = ?";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setString(1, playerUUID.toString());
                    ResultSet rs = stmt.executeQuery();
                    
                    if (rs.next()) {
                        PlayerStats stats = new PlayerStats(
                            UUID.fromString(rs.getString("uuid")),
                            rs.getString("username")
                        );
                        stats.setTotalOpens(rs.getInt("total_opens"));
                        stats.setCommonOpens(rs.getInt("common_opens"));
                        stats.setRareOpens(rs.getInt("rare_opens"));
                        stats.setEpicOpens(rs.getInt("epic_opens"));
                        stats.setLegendaryOpens(rs.getInt("legendary_opens"));
                        stats.setMythicOpens(rs.getInt("mythic_opens"));
                        stats.setTotalMoneySpent(rs.getDouble("total_money_spent"));
                        stats.setLastReward(rs.getString("last_reward"));
                        
                        Timestamp firstOpen = rs.getTimestamp("first_open");
                        if (firstOpen != null) {
                            stats.setFirstOpen(firstOpen.toLocalDateTime());
                        }
                        
                        Timestamp lastOpen = rs.getTimestamp("last_open");
                        if (lastOpen != null) {
                            stats.setLastOpen(lastOpen.toLocalDateTime());
                        }
                        
                        return stats;
                    }
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to get player stats: " + e.getMessage());
                e.printStackTrace();
            }
            
            // Return new stats if not found
            return new PlayerStats(playerUUID, "Unknown");
        });
    }
    
    /**
     * Update player statistics
     */
    public CompletableFuture<Void> updatePlayerStatsAsync(PlayerStats stats) {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = getConnection()) {
                String sql = "INSERT OR REPLACE INTO lc_player_stats (uuid, username, total_opens, common_opens, rare_opens, epic_opens, legendary_opens, mythic_opens, total_money_spent, last_reward, first_open, last_open) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
                if (databaseType == DatabaseType.MYSQL) {
                    sql = "INSERT INTO lc_player_stats (uuid, username, total_opens, common_opens, rare_opens, epic_opens, legendary_opens, mythic_opens, total_money_spent, last_reward, first_open, last_open) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE username=VALUES(username), total_opens=VALUES(total_opens), common_opens=VALUES(common_opens), rare_opens=VALUES(rare_opens), epic_opens=VALUES(epic_opens), legendary_opens=VALUES(legendary_opens), mythic_opens=VALUES(mythic_opens), total_money_spent=VALUES(total_money_spent), last_reward=VALUES(last_reward), last_open=VALUES(last_open)";
                }
                
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setString(1, stats.getUuid().toString());
                    stmt.setString(2, stats.getUsername());
                    stmt.setInt(3, stats.getTotalOpens());
                    stmt.setInt(4, stats.getCommonOpens());
                    stmt.setInt(5, stats.getRareOpens());
                    stmt.setInt(6, stats.getEpicOpens());
                    stmt.setInt(7, stats.getLegendaryOpens());
                    stmt.setInt(8, stats.getMythicOpens());
                    stmt.setDouble(9, stats.getTotalMoneySpent());
                    stmt.setString(10, stats.getLastReward());
                    
                    if (stats.getFirstOpen() != null) {
                        stmt.setTimestamp(11, Timestamp.valueOf(stats.getFirstOpen()));
                    } else {
                        stmt.setTimestamp(11, Timestamp.valueOf(LocalDateTime.now()));
                    }
                    
                    if (stats.getLastOpen() != null) {
                        stmt.setTimestamp(12, Timestamp.valueOf(stats.getLastOpen()));
                    } else {
                        stmt.setTimestamp(12, Timestamp.valueOf(LocalDateTime.now()));
                    }
                    
                    stmt.executeUpdate();
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to update player stats: " + e.getMessage());
                e.printStackTrace();
            }
        });
    }
    
    // ================================
    // REWARD HISTORY OPERATIONS
    // ================================
    
    /**
     * Add reward to history
     */
    public CompletableFuture<Void> addRewardHistoryAsync(RewardHistory reward) {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = getConnection()) {
                String sql = "INSERT INTO lc_reward_history (player_uuid, chest_id, chest_type, reward_name, reward_rarity, world, x, y, z, cost) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setString(1, reward.getPlayerUuid().toString());
                    stmt.setObject(2, reward.getChestId());
                    stmt.setString(3, reward.getChestType());
                    stmt.setString(4, reward.getRewardName());
                    stmt.setString(5, reward.getRewardRarity());
                    stmt.setString(6, reward.getWorld());
                    stmt.setInt(7, reward.getX());
                    stmt.setInt(8, reward.getY());
                    stmt.setInt(9, reward.getZ());
                    stmt.setDouble(10, reward.getCost());
                    stmt.executeUpdate();
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to add reward history: " + e.getMessage());
                e.printStackTrace();
            }
        });
    }
    
    /**
     * Get player reward history
     */
    public CompletableFuture<List<RewardHistory>> getPlayerHistoryAsync(UUID playerUUID, int limit) {
        return CompletableFuture.supplyAsync(() -> {
            List<RewardHistory> history = new ArrayList<>();
            
            try (Connection connection = getConnection()) {
                String sql = "SELECT * FROM lc_reward_history WHERE player_uuid = ? ORDER BY timestamp DESC LIMIT ?";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setString(1, playerUUID.toString());
                    stmt.setInt(2, limit);
                    ResultSet rs = stmt.executeQuery();
                    
                    while (rs.next()) {
                        RewardHistory reward = new RewardHistory(
                            UUID.fromString(rs.getString("player_uuid")),
                            rs.getObject("chest_id", Integer.class),
                            rs.getString("chest_type"),
                            rs.getString("reward_name"),
                            rs.getString("reward_rarity"),
                            rs.getString("world"),
                            rs.getInt("x"),
                            rs.getInt("y"),
                            rs.getInt("z"),
                            rs.getDouble("cost")
                        );
                        
                        Timestamp timestamp = rs.getTimestamp("timestamp");
                        if (timestamp != null) {
                            reward.setTimestamp(timestamp.toLocalDateTime());
                        }
                        
                        history.add(reward);
                    }
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to get player history: " + e.getMessage());
                e.printStackTrace();
            }
            
            return history;
        });
    }
    
    // ================================
    // COOLDOWN OPERATIONS
    // ================================
    
    /**
     * Set player cooldown
     */
    public CompletableFuture<Void> setCooldownAsync(UUID playerUUID, String chestType, long cooldownUntil) {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = getConnection()) {
                String sql = "INSERT OR REPLACE INTO lc_cooldowns (player_uuid, chest_type, cooldown_until) VALUES (?, ?, ?)";
                if (databaseType == DatabaseType.MYSQL) {
                    sql = "INSERT INTO lc_cooldowns (player_uuid, chest_type, cooldown_until) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE cooldown_until=VALUES(cooldown_until)";
                }
                
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setString(1, playerUUID.toString());
                    stmt.setString(2, chestType);
                    stmt.setLong(3, cooldownUntil);
                    stmt.executeUpdate();
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to set cooldown: " + e.getMessage());
                e.printStackTrace();
            }
        });
    }
    
    /**
     * Get player cooldown
     */
    public CompletableFuture<Long> getCooldownAsync(UUID playerUUID, String chestType) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = getConnection()) {
                String sql = "SELECT cooldown_until FROM lc_cooldowns WHERE player_uuid = ? AND chest_type = ?";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setString(1, playerUUID.toString());
                    stmt.setString(2, chestType);
                    ResultSet rs = stmt.executeQuery();
                    
                    if (rs.next()) {
                        return rs.getLong("cooldown_until");
                    }
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to get cooldown: " + e.getMessage());
                e.printStackTrace();
            }
            
            return 0L;
        });
    }
    
    /**
     * Remove expired cooldowns
     */
    public CompletableFuture<Void> cleanupCooldownsAsync() {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = getConnection()) {
                String sql = "DELETE FROM lc_cooldowns WHERE cooldown_until < ?";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setLong(1, System.currentTimeMillis());
                    int removed = stmt.executeUpdate();
                    if (removed > 0) {
                        logger.info("&7Cleaned up &e" + removed + " &7expired cooldowns.");
                    }
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to cleanup cooldowns: " + e.getMessage());
                e.printStackTrace();
            }
        });
    }
    
    // ================================
    // UTILITY OPERATIONS
    // ================================
    
    /**
     * Get next available chest ID
     */
    public CompletableFuture<Integer> getNextChestIdAsync() {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = getConnection()) {
                String sql = "SELECT COALESCE(MAX(id), 0) + 1 as next_id FROM lc_chests";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    ResultSet rs = stmt.executeQuery();
                    if (rs.next()) {
                        return rs.getInt("next_id");
                    }
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to get next chest ID: " + e.getMessage());
                e.printStackTrace();
            }
            
            return 1;
        });
    }
    
    /**
     * Get total chest count
     */
    public CompletableFuture<Integer> getTotalChestCountAsync() {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = getConnection()) {
                String sql = "SELECT COUNT(*) as count FROM lc_chests";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    ResultSet rs = stmt.executeQuery();
                    if (rs.next()) {
                        return rs.getInt("count");
                    }
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to get chest count: " + e.getMessage());
                e.printStackTrace();
            }
            
            return 0;
        });
    }
    
    /**
     * Get all players with statistics
     */
    public CompletableFuture<List<PlayerStats>> getAllPlayersAsync(int limit, int offset) {
        return CompletableFuture.supplyAsync(() -> {
            List<PlayerStats> players = new ArrayList<>();
            
            try (Connection connection = getConnection()) {
                String sql = "SELECT * FROM lc_player_stats ORDER BY total_opens DESC LIMIT ? OFFSET ?";
                try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                    stmt.setInt(1, limit);
                    stmt.setInt(2, offset);
                    ResultSet rs = stmt.executeQuery();
                    
                    while (rs.next()) {
                        PlayerStats stats = new PlayerStats(
                            UUID.fromString(rs.getString("uuid")),
                            rs.getString("username")
                        );
                        stats.setTotalOpens(rs.getInt("total_opens"));
                        stats.setCommonOpens(rs.getInt("common_opens"));
                        stats.setRareOpens(rs.getInt("rare_opens"));
                        stats.setEpicOpens(rs.getInt("epic_opens"));
                        stats.setLegendaryOpens(rs.getInt("legendary_opens"));
                        stats.setMythicOpens(rs.getInt("mythic_opens"));
                        stats.setTotalMoneySpent(rs.getDouble("total_money_spent"));
                        stats.setLastReward(rs.getString("last_reward"));
                        
                        Timestamp lastOpen = rs.getTimestamp("last_open");
                        if (lastOpen != null) {
                            stats.setLastOpen(lastOpen.toLocalDateTime());
                        }
                        
                        players.add(stats);
                    }
                }
            } catch (SQLException e) {
                logger.severe("&cFailed to get all players: " + e.getMessage());
                e.printStackTrace();
            }
            
            return players;
        });
    }
    
    /**
     * Database cleanup - remove old entries
     */
    public CompletableFuture<Integer> cleanupOldDataAsync(int days) {
        return CompletableFuture.supplyAsync(() -> {
            int totalRemoved = 0;
            
            try (Connection connection = getConnection()) {
                // Calculate cutoff date
                long cutoffTime = System.currentTimeMillis() - (days * 24 * 60 * 60 * 1000L);
                Timestamp cutoffTimestamp = new Timestamp(cutoffTime);
                
                // Clean reward history
                String historySQL = "DELETE FROM lc_reward_history WHERE timestamp < ?";
                try (PreparedStatement stmt = connection.prepareStatement(historySQL)) {
                    stmt.setTimestamp(1, cutoffTimestamp);
                    int removed = stmt.executeUpdate();
                    totalRemoved += removed;
                    if (removed > 0) {
                        logger.info("&7Cleaned up &e" + removed + " &7old reward history entries.");
                    }
                }
                
                // Clean expired cooldowns
                String cooldownSQL = "DELETE FROM lc_cooldowns WHERE cooldown_until < ?";
                try (PreparedStatement stmt = connection.prepareStatement(cooldownSQL)) {
                    stmt.setLong(1, System.currentTimeMillis());
                    int removed = stmt.executeUpdate();
                    totalRemoved += removed;
                    if (removed > 0) {
                        logger.info("&7Cleaned up &e" + removed + " &7expired cooldowns.");
                    }
                }
                
                // Clean player stats with no activity
                String statsSQL = "DELETE FROM lc_player_stats WHERE last_open < ? AND total_opens = 0";
                try (PreparedStatement stmt = connection.prepareStatement(statsSQL)) {
                    stmt.setTimestamp(1, cutoffTimestamp);
                    int removed = stmt.executeUpdate();
                    totalRemoved += removed;
                    if (removed > 0) {
                        logger.info("&7Cleaned up &e" + removed + " &7inactive player statistics.");
                    }
                }
                
            } catch (SQLException e) {
                logger.severe("&cFailed to cleanup old data: " + e.getMessage());
                e.printStackTrace();
            }
            
            return totalRemoved;
        });
    }
    
    /**
     * Get database statistics
     */
    public CompletableFuture<DatabaseStats> getDatabaseStatsAsync() {
        return CompletableFuture.supplyAsync(() -> {
            DatabaseStats stats = new DatabaseStats();
            
            try (Connection connection = getConnection()) {
                // Get chest count
                try (PreparedStatement stmt = connection.prepareStatement("SELECT COUNT(*) as count FROM lc_chests")) {
                    ResultSet rs = stmt.executeQuery();
                    if (rs.next()) {
                        stats.setTotalChests(rs.getInt("count"));
                    }
                }
                
                // Get player count
                try (PreparedStatement stmt = connection.prepareStatement("SELECT COUNT(*) as count FROM lc_player_stats")) {
                    ResultSet rs = stmt.executeQuery();
                    if (rs.next()) {
                        stats.setTotalPlayers(rs.getInt("count"));
                    }
                }
                
                // Get reward history count
                try (PreparedStatement stmt = connection.prepareStatement("SELECT COUNT(*) as count FROM lc_reward_history")) {
                    ResultSet rs = stmt.executeQuery();
                    if (rs.next()) {
                        stats.setTotalRewards(rs.getInt("count"));
                    }
                }
                
                // Get cooldown count
                try (PreparedStatement stmt = connection.prepareStatement("SELECT COUNT(*) as count FROM lc_cooldowns WHERE cooldown_until > ?")) {
                    stmt.setLong(1, System.currentTimeMillis());
                    ResultSet rs = stmt.executeQuery();
                    if (rs.next()) {
                        stats.setActiveCooldowns(rs.getInt("count"));
                    }
                }
                
            } catch (SQLException e) {
                logger.severe("&cFailed to get database stats: " + e.getMessage());
                e.printStackTrace();
            }
            
            return stats;
        });
    }
    
    /**
     * Close database connection
     */
    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            // Clear statement cache
            for (PreparedStatement stmt : statementCache.values()) {
                try {
                    stmt.close();
                } catch (SQLException e) {
                    logger.warn("&cFailed to close cached statement: " + e.getMessage());
                }
            }
            statementCache.clear();
            
            // Close data source
            dataSource.close();
            logger.info("&7Database connection closed successfully!");
        }
    }
    
    /**
     * Database type enumeration
     */
    public enum DatabaseType {
        SQLITE, MYSQL
    }
    
    /**
     * Database statistics holder
     */
    public static class DatabaseStats {
        private int totalChests;
        private int totalPlayers;
        private int totalRewards;
        private int activeCooldowns;
        
        // Getters and setters
        public int getTotalChests() { return totalChests; }
        public void setTotalChests(int totalChests) { this.totalChests = totalChests; }
        
        public int getTotalPlayers() { return totalPlayers; }
        public void setTotalPlayers(int totalPlayers) { this.totalPlayers = totalPlayers; }
        
        public int getTotalRewards() { return totalRewards; }
        public void setTotalRewards(int totalRewards) { this.totalRewards = totalRewards; }
        
        public int getActiveCooldowns() { return activeCooldowns; }
        public void setActiveCooldowns(int activeCooldowns) { this.activeCooldowns = activeCooldowns; }
    }
}