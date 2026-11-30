package ru.vox.battlepass.manager;

import org.bukkit.configuration.file.FileConfiguration;
import ru.vox.battlepass.VOXBattlePassPlugin;
import ru.vox.battlepass.data.Database;
import ru.vox.battlepass.model.SeasonState;

import java.sql.SQLException;

public final class SeasonManager {
    private static final long DAY_MS = 86_400_000L;
    private static final long WEEK_MS = 7L * DAY_MS;
    private final VOXBattlePassPlugin plugin;
    private final Database database;
    private SeasonState state;

    public SeasonManager(VOXBattlePassPlugin plugin, Database database) throws SQLException {
        this.plugin = plugin;
        this.database = database;
        FileConfiguration config = plugin.getConfig();
        int number = Math.max(1, config.getInt("season.number", 1));
        long duration = Math.max(1, config.getLong("season.duration-days", 60)) * DAY_MS;
        SeasonState.Status defaultStatus;
        try {
            defaultStatus = SeasonState.Status.valueOf(config.getString("season.default-state", "RUNNING").toUpperCase());
        } catch (IllegalArgumentException ex) {
            defaultStatus = SeasonState.Status.RUNNING;
        }
        state = database.loadOrCreateSeason(number, duration, System.currentTimeMillis(), defaultStatus);
        if (state.getRemainingMillis() <= 0) state.setStatus(SeasonState.Status.ENDED);
        save();
    }

    public SeasonState getState() { return state; }
    public boolean isRunning() { return state.isRunning() && state.getRemainingMillis() > 0; }
    public long getDailyCycle() { return state.getActiveElapsedMillis() / DAY_MS; }
    public long getWeeklyCycle() { return state.getActiveElapsedMillis() / WEEK_MS; }
    public long getDailyRemainingMillis() { return DAY_MS - (state.getActiveElapsedMillis() % DAY_MS); }
    public long getWeeklyRemainingMillis() { return WEEK_MS - (state.getActiveElapsedMillis() % WEEK_MS); }

    public void tickSecond() {
        long now = System.currentTimeMillis();
        boolean justEnded = false;
        if (state.isRunning()) {
            state.addActiveMillis(1_000L);
            if (state.getRemainingMillis() <= 0) {
                state.setStatus(SeasonState.Status.ENDED);
                justEnded = true;
                plugin.getLogger().info("Сезон " + state.getNumber() + " завершён.");
            }
        }
        state.setLastWallClockMillis(now);
        state.tick();
        if (state.getTickCounter() % 30 == 0 || justEnded) save();
    }

    public boolean pause() {
        if (state.getStatus() == SeasonState.Status.PAUSED) return false;
        if (state.getStatus() == SeasonState.Status.ENDED) return false;
        state.setStatus(SeasonState.Status.PAUSED);
        state.setLastWallClockMillis(System.currentTimeMillis());
        save();
        return true;
    }

    public boolean resume() {
        if (state.getStatus() == SeasonState.Status.RUNNING) return false;
        if (state.getStatus() == SeasonState.Status.ENDED) return false;
        state.setStatus(SeasonState.Status.RUNNING);
        state.setLastWallClockMillis(System.currentTimeMillis());
        save();
        return true;
    }


    public boolean startNewSeason(int number) {
        if (state.getStatus() != SeasonState.Status.ENDED || number <= state.getNumber()) return false;
        long duration = Math.max(1, plugin.getConfig().getLong("season.duration-days", 60)) * DAY_MS;
        state = new SeasonState(number, SeasonState.Status.RUNNING, duration, 0, System.currentTimeMillis());
        save();
        return true;
    }

    public void save() {
        try {
            database.saveSeason(state);
        } catch (SQLException exception) {
            plugin.getLogger().severe("Не удалось сохранить состояние сезона: " + exception.getMessage());
        }
    }
}
