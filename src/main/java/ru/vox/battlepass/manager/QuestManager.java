package ru.vox.battlepass.manager;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import ru.vox.battlepass.VOXBattlePassPlugin;
import ru.vox.battlepass.model.PlayerData;
import ru.vox.battlepass.model.QuestDefinition;
import ru.vox.battlepass.model.QuestProgress;

import java.util.*;

public final class QuestManager {
    private final VOXBattlePassPlugin plugin;
    private final Map<String, QuestDefinition> dailyPool = new LinkedHashMap<>();
    private final Map<String, QuestDefinition> weeklyPool = new LinkedHashMap<>();

    public QuestManager(VOXBattlePassPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        dailyPool.clear();
        weeklyPool.clear();
        readPool(plugin.getQuestsConfig().getConfigurationSection("daily"), dailyPool);
        readPool(plugin.getQuestsConfig().getConfigurationSection("weekly"), weeklyPool);
        if (dailyPool.size() < 3 || weeklyPool.size() < 5) {
            plugin.getLogger().warning("В quests.yml должно быть не менее 3 daily и 5 weekly заданий.");
        }
    }

    private void readPool(ConfigurationSection section, Map<String, QuestDefinition> target) {
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            ConfigurationSection q = section.getConfigurationSection(id);
            if (q == null) continue;
            QuestDefinition definition = new QuestDefinition(
                    id,
                    q.getString("title", id),
                    q.getString("description", ""),
                    q.getString("icon", "quest"),
                    q.getString("stat", ""),
                    Math.max(1, q.getDouble("goal", 1)),
                    Math.max(0, q.getInt("xp", 0))
            );
            target.put(id, definition);
        }
    }

    public void ensureCurrent(PlayerData data) {
        if (!plugin.getSeasonManager().isRunning()) return;
        long dailyCycle = plugin.getSeasonManager().getDailyCycle();
        long weeklyCycle = plugin.getSeasonManager().getWeeklyCycle();
        if (data.getDailyCycle() != dailyCycle || data.getDailyQuests().isEmpty()) {
            data.clearDailyQuests(dailyCycle);
            for (QuestDefinition q : select(data.getUuid(), dailyCycle, dailyPool, 3)) {
                data.putDailyQuest(new QuestProgress(q.id(), 0));
            }
        }
        if (data.getWeeklyCycle() != weeklyCycle || data.getWeeklyQuests().isEmpty()) {
            data.clearWeeklyQuests(weeklyCycle);
            for (QuestDefinition q : select(data.getUuid(), weeklyCycle, weeklyPool, 5)) {
                data.putWeeklyQuest(new QuestProgress(q.id(), 0));
            }
        }
        plugin.markDirty(data);
    }

    private List<QuestDefinition> select(UUID uuid, long cycle, Map<String, QuestDefinition> pool, int amount) {
        List<QuestDefinition> candidates = new ArrayList<>(pool.values());
        long seed = uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits() ^ (cycle * 0x9E3779B97F4A7C15L);
        Collections.shuffle(candidates, new Random(seed));
        return candidates.subList(0, Math.min(amount, candidates.size()));
    }

    public void addProgress(Player player, PlayerData data, String stat, double amount) {
        if (amount <= 0 || !plugin.getSeasonManager().isRunning()) return;
        ensureCurrent(data);
        updatePeriod(player, data, data.getDailyQuests(), dailyPool, stat, amount, false);
        updatePeriod(player, data, data.getWeeklyQuests(), weeklyPool, stat, amount, true);
    }

    private void updatePeriod(Player player, PlayerData data, Map<String, QuestProgress> active,
                              Map<String, QuestDefinition> pool, String stat, double amount, boolean weekly) {
        for (QuestProgress progress : active.values()) {
            QuestDefinition definition = pool.get(progress.getQuestId());
            if (definition == null || !definition.stat().equals(stat) || progress.getProgress() >= definition.goal()) continue;
            double before = progress.getProgress();
            progress.add(amount);
            if (before < definition.goal() && progress.getProgress() >= definition.goal()) {
                data.addStat(weekly ? "weekly_completed" : "daily_completed", 1);
                plugin.getXpManager().addXp(player, data, definition.xp(), definition.title());
                player.sendMessage(plugin.msg("quest-completed")
                        .replace("%quest%", definition.title())
                        .replace("%xp%", String.valueOf(definition.xp())));
            }
        }
        plugin.markDirty(data);
    }

    public QuestDefinition getDefinition(String id, boolean weekly) {
        return (weekly ? weeklyPool : dailyPool).get(id);
    }

    public List<QuestProgress> getActive(PlayerData data, boolean weekly) {
        return new ArrayList<>((weekly ? data.getWeeklyQuests() : data.getDailyQuests()).values());
    }

    public boolean isComplete(QuestProgress progress, boolean weekly) {
        QuestDefinition q = getDefinition(progress.getQuestId(), weekly);
        return q != null && progress.getProgress() >= q.goal();
    }
}
