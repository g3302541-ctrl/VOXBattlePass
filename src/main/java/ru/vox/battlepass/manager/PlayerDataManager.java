package ru.vox.battlepass.manager;

import org.bukkit.entity.Player;
import org.bukkit.Bukkit;
import java.sql.SQLException;
import ru.vox.battlepass.VOXBattlePassPlugin;
import ru.vox.battlepass.data.Database;
import ru.vox.battlepass.model.PlayerData;

import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerDataManager {
    private final VOXBattlePassPlugin plugin;
    private final Database database;
    private final Map<UUID, PlayerData> cache = new ConcurrentHashMap<>();

    public PlayerDataManager(VOXBattlePassPlugin plugin, Database database) {
        this.plugin = plugin;
        this.database = database;
    }

    public PlayerData get(Player player) {
        PlayerData data = cache.get(player.getUniqueId());
        if (data != null) {
            if (!Objects.equals(data.getLastName(), player.getName())) data.setLastName(player.getName());
            plugin.getQuestManager().ensureCurrent(data);
            return data;
        }
        try {
            data = database.loadPlayer(player.getUniqueId(), player.getName(), plugin.getSeasonManager().getState().getNumber());
            plugin.getXpManager().recalculate(data);
            plugin.getQuestManager().ensureCurrent(data);
            cache.put(player.getUniqueId(), data);
            return data;
        } catch (SQLException exception) {
            plugin.getLogger().severe("Не удалось загрузить данные " + player.getName() + ": " + exception.getMessage());
            player.sendMessage("§cНе удалось загрузить данные Battle Pass. Обратись к администрации.");
            throw new IllegalStateException("Database player load failed", exception);
        }
    }


    public PlayerData loadOffline(UUID uuid, String name) throws SQLException {
        PlayerData data = database.loadPlayer(uuid, name == null ? "" : name, plugin.getSeasonManager().getState().getNumber());
        plugin.getXpManager().recalculate(data);
        plugin.getQuestManager().ensureCurrent(data);
        return data;
    }

    public PlayerData getIfLoaded(UUID uuid) { return cache.get(uuid); }

    public void markDirty(PlayerData data) { data.setDirty(true); }

    public void save(PlayerData data) {
        if (data == null) return;
        try {
            database.savePlayer(data);
        } catch (SQLException exception) {
            plugin.getLogger().severe("Не удалось сохранить данные UUID " + data.getUuid() + ": " + exception.getMessage());
        }
    }

    public void flushDirty() {
        for (PlayerData data : cache.values()) {
            if (data.isDirty()) save(data);
        }
    }

    public void unload(UUID uuid) {
        PlayerData data = cache.remove(uuid);
        if (data != null) save(data);
    }


    public void resetLoadedPlayersForNewSeason() {
        saveAll();
        cache.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            get(player);
            plugin.getGuiManager().refreshIfOpen(player);
        }
    }

    public void saveAll() {
        for (PlayerData data : cache.values()) save(data);
        try { database.flush(); }
        catch (SQLException exception) { plugin.getLogger().warning("Ошибка checkpoint SQLite: " + exception.getMessage()); }
    }
}
