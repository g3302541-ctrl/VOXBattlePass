package ru.vox.battlepass.data;

import org.bukkit.plugin.java.JavaPlugin;
import ru.vox.battlepass.model.PlayerData;
import ru.vox.battlepass.model.QuestProgress;
import ru.vox.battlepass.model.SeasonState;

import java.io.File;
import java.sql.*;
import java.util.*;

public final class Database implements AutoCloseable {
    private final JavaPlugin plugin;
    private Connection connection;

    public Database(JavaPlugin plugin, File file) throws SQLException {
        this.plugin = plugin;
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new SQLException("Не удалось создать каталог базы данных: " + parent);
        }
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException exception) {
            throw new SQLException("SQLite JDBC driver отсутствует в jar", exception);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("PRAGMA foreign_keys=ON");
            statement.execute("PRAGMA busy_timeout=5000");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS season_state (
                      singleton INTEGER PRIMARY KEY CHECK(singleton = 1),
                      season_number INTEGER NOT NULL,
                      status TEXT NOT NULL,
                      duration_ms INTEGER NOT NULL,
                      active_elapsed_ms INTEGER NOT NULL,
                      last_wall_ms INTEGER NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS players (
                      uuid TEXT PRIMARY KEY,
                      name TEXT NOT NULL,
                      total_xp INTEGER NOT NULL DEFAULT 0,
                      premium INTEGER NOT NULL DEFAULT 0,
                      season_number INTEGER NOT NULL DEFAULT 1,
                      daily_cycle INTEGER NOT NULL DEFAULT -1,
                      weekly_cycle INTEGER NOT NULL DEFAULT -1,
                      daily_blob TEXT NOT NULL DEFAULT '',
                      weekly_blob TEXT NOT NULL DEFAULT '',
                      kills REAL NOT NULL DEFAULT 0,
                      active_seconds REAL NOT NULL DEFAULT 0,
                      elytra_distance REAL NOT NULL DEFAULT 0,
                      walk_distance REAL NOT NULL DEFAULT 0,
                      jumps REAL NOT NULL DEFAULT 0,
                      gold_ore REAL NOT NULL DEFAULT 0,
                      special_gold_ore REAL NOT NULL DEFAULT 0,
                      diamonds REAL NOT NULL DEFAULT 0,
                      emerald_ore REAL NOT NULL DEFAULT 0,
                      obsidian REAL NOT NULL DEFAULT 0,
                      golden_apples REAL NOT NULL DEFAULT 0,
                      enchanted_apples REAL NOT NULL DEFAULT 0,
                      ancient_debris REAL NOT NULL DEFAULT 0,
                      daily_completed REAL NOT NULL DEFAULT 0,
                      weekly_completed REAL NOT NULL DEFAULT 0
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS claimed_rewards (
                      uuid TEXT NOT NULL,
                      season_number INTEGER NOT NULL,
                      track TEXT NOT NULL,
                      level INTEGER NOT NULL,
                      claimed_at INTEGER NOT NULL,
                      PRIMARY KEY(uuid, season_number, track, level)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS kill_guard (
                      killer_uuid TEXT NOT NULL,
                      victim_uuid TEXT NOT NULL,
                      last_kill_ms INTEGER NOT NULL,
                      PRIMARY KEY(killer_uuid, victim_uuid)
                    )
                    """);
        }
    }

    public synchronized SeasonState loadOrCreateSeason(int configuredNumber, long durationMs, long now, SeasonState.Status defaultStatus) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement("SELECT season_number,status,duration_ms,active_elapsed_ms,last_wall_ms FROM season_state WHERE singleton=1");
             ResultSet rs = query.executeQuery()) {
            if (rs.next()) {
                SeasonState state = new SeasonState(
                        rs.getInt("season_number"),
                        SeasonState.Status.valueOf(rs.getString("status")),
                        rs.getLong("duration_ms"),
                        rs.getLong("active_elapsed_ms"),
                        rs.getLong("last_wall_ms")
                );
                if (state.isRunning()) {
                    long offline = Math.max(0, now - state.getLastWallClockMillis());
                    state.addActiveMillis(offline);
                    state.setLastWallClockMillis(now);
                    if (state.getRemainingMillis() <= 0) state.setStatus(SeasonState.Status.ENDED);
                } else {
                    state.setLastWallClockMillis(now);
                }
                saveSeason(state);
                return state;
            }
        }
        SeasonState created = new SeasonState(configuredNumber, defaultStatus, durationMs, 0, now);
        if (created.getRemainingMillis() <= 0) created.setStatus(SeasonState.Status.ENDED);
        saveSeason(created);
        return created;
    }

    public synchronized void saveSeason(SeasonState state) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO season_state(singleton,season_number,status,duration_ms,active_elapsed_ms,last_wall_ms)
                VALUES(1,?,?,?,?,?)
                ON CONFLICT(singleton) DO UPDATE SET
                  season_number=excluded.season_number,
                  status=excluded.status,
                  duration_ms=excluded.duration_ms,
                  active_elapsed_ms=excluded.active_elapsed_ms,
                  last_wall_ms=excluded.last_wall_ms
                """)) {
            ps.setInt(1, state.getNumber());
            ps.setString(2, state.getStatus().name());
            ps.setLong(3, state.getDurationMillis());
            ps.setLong(4, state.getActiveElapsedMillis());
            ps.setLong(5, state.getLastWallClockMillis());
            ps.executeUpdate();
        }
    }

    public synchronized PlayerData loadPlayer(UUID uuid, String name, int seasonNumber) throws SQLException {
        String sql = "SELECT * FROM players WHERE uuid=?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int storedSeason = rs.getInt("season_number");
                    if (storedSeason != seasonNumber) {
                        PlayerData fresh = new PlayerData(uuid, name, seasonNumber);
                        savePlayer(fresh);
                        return fresh;
                    }
                    PlayerData data = new PlayerData(uuid, name, seasonNumber);
                    data.setTotalXp(rs.getLong("total_xp"));
                    data.setPremium(rs.getInt("premium") == 1);
                    data.setDailyCycle(rs.getLong("daily_cycle"));
                    data.setWeeklyCycle(rs.getLong("weekly_cycle"));
                    data.setDirty(false);
                    for (String key : PlayerData.STAT_KEYS) data.setStat(key, rs.getDouble(key));
                    data.setDirty(false);
                    parseQuests(rs.getString("daily_blob"), data.getDailyQuests());
                    parseQuests(rs.getString("weekly_blob"), data.getWeeklyQuests());
                    data.setDirty(false);
                    return data;
                }
            }
        }
        PlayerData created = new PlayerData(uuid, name, seasonNumber);
        savePlayer(created);
        return created;
    }

    public synchronized void savePlayer(PlayerData data) throws SQLException {
        String sql = """
                INSERT INTO players(uuid,name,total_xp,premium,season_number,daily_cycle,weekly_cycle,daily_blob,weekly_blob,
                  kills,active_seconds,elytra_distance,walk_distance,jumps,gold_ore,special_gold_ore,diamonds,emerald_ore,
                  obsidian,golden_apples,enchanted_apples,ancient_debris,daily_completed,weekly_completed)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT(uuid) DO UPDATE SET
                  name=excluded.name,total_xp=excluded.total_xp,premium=excluded.premium,season_number=excluded.season_number,
                  daily_cycle=excluded.daily_cycle,weekly_cycle=excluded.weekly_cycle,daily_blob=excluded.daily_blob,weekly_blob=excluded.weekly_blob,
                  kills=excluded.kills,active_seconds=excluded.active_seconds,elytra_distance=excluded.elytra_distance,
                  walk_distance=excluded.walk_distance,jumps=excluded.jumps,gold_ore=excluded.gold_ore,
                  special_gold_ore=excluded.special_gold_ore,diamonds=excluded.diamonds,emerald_ore=excluded.emerald_ore,
                  obsidian=excluded.obsidian,golden_apples=excluded.golden_apples,enchanted_apples=excluded.enchanted_apples,
                  ancient_debris=excluded.ancient_debris,daily_completed=excluded.daily_completed,weekly_completed=excluded.weekly_completed
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            int i = 1;
            ps.setString(i++, data.getUuid().toString());
            ps.setString(i++, data.getLastName() == null ? "" : data.getLastName());
            ps.setLong(i++, data.getTotalXp());
            ps.setInt(i++, data.hasPremium() ? 1 : 0);
            ps.setInt(i++, data.getSeasonNumber());
            ps.setLong(i++, data.getDailyCycle());
            ps.setLong(i++, data.getWeeklyCycle());
            ps.setString(i++, serializeQuests(data.getDailyQuests()));
            ps.setString(i++, serializeQuests(data.getWeeklyQuests()));
            for (String key : PlayerData.STAT_KEYS) ps.setDouble(i++, data.getStat(key));
            ps.executeUpdate();
            data.setDirty(false);
        }
    }

    private String serializeQuests(Map<String, QuestProgress> quests) {
        StringJoiner joiner = new StringJoiner(";");
        for (QuestProgress progress : quests.values()) {
            joiner.add(progress.getQuestId() + "=" + progress.getProgress());
        }
        return joiner.toString();
    }

    private void parseQuests(String blob, Map<String, QuestProgress> target) {
        target.clear();
        if (blob == null || blob.isBlank()) return;
        for (String token : blob.split(";")) {
            int split = token.indexOf('=');
            if (split <= 0) continue;
            try {
                String id = token.substring(0, split);
                double progress = Double.parseDouble(token.substring(split + 1));
                target.put(id, new QuestProgress(id, progress));
            } catch (NumberFormatException ignored) {
                plugin.getLogger().warning("Пропущен некорректный прогресс задания: " + token);
            }
        }
    }

    public synchronized boolean hasClaimed(UUID uuid, int seasonNumber, String track, int level) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT 1 FROM claimed_rewards WHERE uuid=? AND season_number=? AND track=? AND level=?")) {
            ps.setString(1, uuid.toString());
            ps.setInt(2, seasonNumber);
            ps.setString(3, track);
            ps.setInt(4, level);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    public synchronized boolean tryClaim(UUID uuid, int seasonNumber, String track, int level, long claimedAt) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("INSERT OR IGNORE INTO claimed_rewards(uuid,season_number,track,level,claimed_at) VALUES(?,?,?,?,?)")) {
            ps.setString(1, uuid.toString());
            ps.setInt(2, seasonNumber);
            ps.setString(3, track);
            ps.setInt(4, level);
            ps.setLong(5, claimedAt);
            return ps.executeUpdate() == 1;
        }
    }

    public synchronized boolean isKillFarm(UUID killer, UUID victim, long now, long cooldownMs) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT last_kill_ms FROM kill_guard WHERE killer_uuid=? AND victim_uuid=?")) {
            ps.setString(1, killer.toString());
            ps.setString(2, victim.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && now - rs.getLong(1) < cooldownMs) return true;
            }
        }
        try (PreparedStatement ps = connection.prepareStatement("INSERT INTO kill_guard(killer_uuid,victim_uuid,last_kill_ms) VALUES(?,?,?) ON CONFLICT(killer_uuid,victim_uuid) DO UPDATE SET last_kill_ms=excluded.last_kill_ms")) {
            ps.setString(1, killer.toString());
            ps.setString(2, victim.toString());
            ps.setLong(3, now);
            ps.executeUpdate();
        }
        return false;
    }

    public synchronized void flush() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            try (Statement statement = connection.createStatement()) { statement.execute("PRAGMA wal_checkpoint(PASSIVE)"); }
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        if (connection != null && !connection.isClosed()) connection.close();
    }
}
