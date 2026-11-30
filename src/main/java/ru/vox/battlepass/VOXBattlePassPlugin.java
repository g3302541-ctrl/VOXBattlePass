package ru.vox.battlepass;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import ru.vox.battlepass.command.BPCommand;
import ru.vox.battlepass.data.Database;
import ru.vox.battlepass.gui.GuiManager;
import ru.vox.battlepass.listener.BPListener;
import ru.vox.battlepass.manager.*;
import ru.vox.battlepass.model.PlayerData;

import java.io.File;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class VOXBattlePassPlugin extends JavaPlugin {
    private FileConfiguration messagesConfig;
    private FileConfiguration rewardsConfig;
    private FileConfiguration questsConfig;
    private FileConfiguration integrationsConfig;

    private Database database;
    private SeasonManager seasonManager;
    private XPManager xpManager;
    private QuestManager questManager;
    private RewardManager rewardManager;
    private PlayerDataManager playerDataManager;
    private GuiManager guiManager;
    private final Map<UUID, Long> lastActivity = new ConcurrentHashMap<>();
    private BukkitTask ticker;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveBundledConfig("messages.yml");
        saveBundledConfig("rewards.yml");
        saveBundledConfig("quests.yml");
        saveBundledConfig("integrations.yml");
        reloadAllConfigs();

        try {
            String databaseName = getConfig().getString("database.file", "battlepass.db");
            database = new Database(this, new File(getDataFolder(), databaseName));
            seasonManager = new SeasonManager(this, database);
        } catch (SQLException exception) {
            getLogger().severe("Не удалось запустить SQLite: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        xpManager = new XPManager(this);
        questManager = new QuestManager(this);
        rewardManager = new RewardManager(this);
        playerDataManager = new PlayerDataManager(this, database);
        guiManager = new GuiManager(this);

        getServer().getPluginManager().registerEvents(new BPListener(this), this);
        BPCommand command = new BPCommand(this);
        if (getCommand("bpm") != null) {
            getCommand("bpm").setExecutor(command);
            getCommand("bpm").setTabCompleter(command);
        } else {
            getLogger().severe("Команда bpm отсутствует в plugin.yml.");
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            clearActivity(player.getUniqueId());
            playerDataManager.get(player);
        }
        startTicker();
        getLogger().info("VOXBattlePass включён. Сезон #" + seasonManager.getState().getNumber()
                + ", состояние: " + seasonManager.getState().getStatus()
                + ", остаток активного времени: " + seasonManager.getState().getRemainingMillis() / 1000 + " сек.");
    }

    private void saveBundledConfig(String name) {
        File file = new File(getDataFolder(), name);
        if (!file.exists()) saveResource(name, false);
    }

    public void reloadAllConfigs() {
        reloadConfig();
        messagesConfig = loadYaml("messages.yml");
        rewardsConfig = loadYaml("rewards.yml");
        questsConfig = loadYaml("quests.yml");
        integrationsConfig = loadYaml("integrations.yml");
        if (questManager != null) questManager.reload();
        if (rewardManager != null) rewardManager.reload();
    }

    private FileConfiguration loadYaml(String fileName) {
        return YamlConfiguration.loadConfiguration(new File(getDataFolder(), fileName));
    }

    private void startTicker() {
        ticker = Bukkit.getScheduler().runTaskTimer(this, () -> {
            seasonManager.tickSecond();
            if (seasonManager.isRunning()) {
                long now = System.currentTimeMillis();
                long afkMillis = Math.max(30, getConfig().getLong("tracking.afk-timeout-seconds", 300)) * 1000L;
                for (Player player : Bukkit.getOnlinePlayers()) {
                    long last = lastActivity.getOrDefault(player.getUniqueId(), 0L);
                    if (now - last <= afkMillis) {
                        PlayerData data = playerDataManager.get(player);
                        data.addStat("active_seconds", 1);
                        questManager.addProgress(player, data, "active_seconds", 1);
                    }
                }
            }
            if (seasonManager.getState().getTickCounter() % 5 == 0) playerDataManager.flushDirty();
            if (seasonManager.getState().getTickCounter() % 5 == 0) {
                for (Player player : Bukkit.getOnlinePlayers()) guiManager.refreshIfOpen(player);
            }
        }, 20L, 20L);
    }

    @Override
    public void onDisable() {
        if (ticker != null) ticker.cancel();
        if (playerDataManager != null) playerDataManager.saveAll();
        if (seasonManager != null) seasonManager.save();
        if (database != null) {
            try { database.close(); }
            catch (SQLException exception) { getLogger().severe("Ошибка закрытия SQLite: " + exception.getMessage()); }
        }
    }

    public void recordActivity(Player player) {
        lastActivity.put(player.getUniqueId(), System.currentTimeMillis());
    }

    public void clearActivity(UUID uuid) { lastActivity.remove(uuid); }

    public String msg(String key) {
        String prefix = messagesConfig == null ? "§5[VOX BP] §r" : messagesConfig.getString("prefix", "§5[VOX BP] §r");
        String message = messagesConfig == null ? key : messagesConfig.getString(key, key);
        return prefix + message;
    }

    public void markDirty(PlayerData data) {
        if (playerDataManager != null) playerDataManager.markDirty(data);
    }

    public FileConfiguration getMessagesConfig() { return messagesConfig; }
    public FileConfiguration getRewardsConfig() { return rewardsConfig; }
    public FileConfiguration getQuestsConfig() { return questsConfig; }
    public FileConfiguration getIntegrationsConfig() { return integrationsConfig; }
    public Database getDatabase() { return database; }
    public SeasonManager getSeasonManager() { return seasonManager; }
    public XPManager getXpManager() { return xpManager; }
    public QuestManager getQuestManager() { return questManager; }
    public RewardManager getRewardManager() { return rewardManager; }
    public PlayerDataManager getPlayerDataManager() { return playerDataManager; }
    public GuiManager getGuiManager() { return guiManager; }
}
