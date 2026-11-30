package ru.vox.battlepass.manager;

import ru.vox.battlepass.VOXBattlePassPlugin;
import ru.vox.battlepass.model.PlayerData;
import org.bukkit.entity.Player;

public final class XPManager {
    private final VOXBattlePassPlugin plugin;

    public XPManager(VOXBattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    public int getMaxLevel() {
        return Math.max(1, plugin.getConfig().getInt("levels.max-level", 60));
    }

    public long getXpForLevel(int level) {
        int base = Math.max(1, plugin.getConfig().getInt("levels.xp-per-level", 1000));
        int configured = plugin.getConfig().getInt("levels.overrides." + level, base);
        return Math.max(1, configured);
    }

    public void recalculate(PlayerData data) {
        int max = getMaxLevel();
        long remaining = data.getTotalXp();
        int level = 1;
        while (level < max) {
            long need = getXpForLevel(level);
            if (remaining < need) {
                data.setLevelProgress(level, remaining, need);
                return;
            }
            remaining -= need;
            level++;
        }
        data.setLevelProgress(max, 0, 0);
    }

    public long getXpNeededForLevel(int targetLevel) {
        int max = getMaxLevel();
        int clamped = Math.max(1, Math.min(max, targetLevel));
        long total = 0;
        for (int level = 1; level < clamped; level++) {
            total = saturatingAdd(total, getXpForLevel(level));
        }
        return total;
    }

    public boolean addXp(Player player, PlayerData data, long amount, String source) {
        if (amount <= 0 || !plugin.getSeasonManager().isRunning()) return false;
        int oldLevel = data.getLevel();
        data.addXp(amount);
        recalculate(data);
        plugin.markDirty(data);
        plugin.getPlayerDataManager().save(data);
        if (data.getLevel() > oldLevel) {
            player.sendMessage(plugin.msg("level-up").replace("%level%", String.valueOf(data.getLevel())));
            plugin.getGuiManager().refreshIfOpen(player);
        }
        return true;
    }

    public void setLevel(PlayerData data, int level) {
        long xp = getXpNeededForLevel(level);
        data.setTotalXp(xp);
        recalculate(data);
        plugin.markDirty(data);
        plugin.getPlayerDataManager().save(data);
    }

    private long saturatingAdd(long a, long b) {
        if (Long.MAX_VALUE - a < b) return Long.MAX_VALUE;
        return a + b;
    }
}
