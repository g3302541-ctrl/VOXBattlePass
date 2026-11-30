package ru.vox.battlepass.model;

import java.util.*;

public final class PlayerData {
    public static final List<String> STAT_KEYS = List.of(
            "kills", "active_seconds", "elytra_distance", "walk_distance", "jumps",
            "gold_ore", "special_gold_ore", "diamonds", "emerald_ore", "obsidian",
            "golden_apples", "enchanted_apples", "ancient_debris", "daily_completed", "weekly_completed"
    );

    private final UUID uuid;
    private String lastName;
    private long totalXp;
    private int level = 1;
    private long xpIntoLevel;
    private long xpForNextLevel;
    private boolean premium;
    private int seasonNumber;
    private final Map<String, Double> stats = new HashMap<>();
    private final Map<String, QuestProgress> dailyQuests = new LinkedHashMap<>();
    private final Map<String, QuestProgress> weeklyQuests = new LinkedHashMap<>();
    private long dailyCycle = -1;
    private long weeklyCycle = -1;
    private boolean dirty;

    public PlayerData(UUID uuid, String lastName, int seasonNumber) {
        this.uuid = uuid;
        this.lastName = lastName;
        this.seasonNumber = seasonNumber;
        for (String key : STAT_KEYS) stats.put(key, 0D);
    }

    public UUID getUuid() { return uuid; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; dirty = true; }
    public long getTotalXp() { return totalXp; }
    public void setTotalXp(long totalXp) { this.totalXp = Math.max(0, totalXp); dirty = true; }
    public void addXp(long amount) { if (amount > 0) { totalXp = Math.max(0, totalXp + amount); dirty = true; } }
    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = Math.max(1, level); }
    public long getXpIntoLevel() { return xpIntoLevel; }
    public long getXpForNextLevel() { return xpForNextLevel; }
    public void setLevelProgress(int level, long xpIntoLevel, long xpForNextLevel) {
        this.level = Math.max(1, level);
        this.xpIntoLevel = Math.max(0, xpIntoLevel);
        this.xpForNextLevel = Math.max(0, xpForNextLevel);
    }
    public boolean hasPremium() { return premium; }
    public void setPremium(boolean premium) { this.premium = premium; dirty = true; }
    public int getSeasonNumber() { return seasonNumber; }
    public void setSeasonNumber(int seasonNumber) { this.seasonNumber = seasonNumber; dirty = true; }
    public double getStat(String key) { return stats.getOrDefault(key, 0D); }
    public void setStat(String key, double value) { if (STAT_KEYS.contains(key)) { stats.put(key, Math.max(0, value)); dirty = true; } }
    public void addStat(String key, double value) { if (STAT_KEYS.contains(key) && value > 0) { stats.merge(key, value, Double::sum); dirty = true; } }
    public Map<String, Double> getStats() { return Collections.unmodifiableMap(stats); }
    public Map<String, QuestProgress> getDailyQuests() { return dailyQuests; }
    public Map<String, QuestProgress> getWeeklyQuests() { return weeklyQuests; }
    public long getDailyCycle() { return dailyCycle; }
    public long getWeeklyCycle() { return weeklyCycle; }
    public void setDailyCycle(long cycle) { dailyCycle = cycle; dirty = true; }
    public void setWeeklyCycle(long cycle) { weeklyCycle = cycle; dirty = true; }
    public void clearDailyQuests(long cycle) { dailyQuests.clear(); dailyCycle = cycle; dirty = true; }
    public void clearWeeklyQuests(long cycle) { weeklyQuests.clear(); weeklyCycle = cycle; dirty = true; }
    public void putDailyQuest(QuestProgress progress) { dailyQuests.put(progress.getQuestId(), progress); dirty = true; }
    public void putWeeklyQuest(QuestProgress progress) { weeklyQuests.put(progress.getQuestId(), progress); dirty = true; }
    public boolean isDirty() { return dirty; }
    public void setDirty(boolean dirty) { this.dirty = dirty; }
}
