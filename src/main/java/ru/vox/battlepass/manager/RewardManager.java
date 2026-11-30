package ru.vox.battlepass.manager;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import ru.vox.battlepass.VOXBattlePassPlugin;
import ru.vox.battlepass.model.PlayerData;
import ru.vox.battlepass.model.RewardDefinition;

import java.sql.SQLException;
import java.util.*;

public final class RewardManager {
    public enum ClaimResult { SUCCESS, LOCKED, PAUSED, ALREADY_CLAIMED, NOT_CONFIGURED, COMMAND_FAILED, ERROR }

    private final VOXBattlePassPlugin plugin;
    private final Map<Integer, RewardDefinition> freeRewards = new TreeMap<>();
    private final Map<Integer, RewardDefinition> premiumRewards = new TreeMap<>();

    public RewardManager(VOXBattlePassPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        freeRewards.clear();
        premiumRewards.clear();
        ConfigurationSection tiers = plugin.getRewardsConfig().getConfigurationSection("tiers");
        if (tiers == null) return;
        for (String levelKey : tiers.getKeys(false)) {
            int level;
            try { level = Integer.parseInt(levelKey); } catch (NumberFormatException ignored) { continue; }
            ConfigurationSection section = tiers.getConfigurationSection(levelKey);
            if (section == null) continue;
            readReward(level, "free", section.getConfigurationSection("free"), freeRewards);
            readReward(level, "premium", section.getConfigurationSection("premium"), premiumRewards);
        }
    }

    private void readReward(int level, String track, ConfigurationSection section, Map<Integer, RewardDefinition> target) {
        if (section == null) return;
        target.put(level, new RewardDefinition(
                level,
                track,
                section.getString("id", track + "-" + level),
                section.getString("type", ""),
                section.getString("name", "Награда"),
                Math.max(1, section.getInt("amount", 1)),
                section.getString("icon", "premium")
        ));
    }

    public List<RewardDefinition> getFreeRewards() { return new ArrayList<>(freeRewards.values()); }
    public List<RewardDefinition> getPremiumRewards() { return new ArrayList<>(premiumRewards.values()); }
    public RewardDefinition getReward(String track, int level) {
        return "premium".equalsIgnoreCase(track) ? premiumRewards.get(level) : freeRewards.get(level);
    }

    public boolean isClaimed(PlayerData data, RewardDefinition reward) {
        try {
            return plugin.getDatabase().hasClaimed(data.getUuid(), data.getSeasonNumber(), reward.track(), reward.level());
        } catch (SQLException exception) {
            plugin.getLogger().severe("Не удалось проверить полученную награду: " + exception.getMessage());
            return false;
        }
    }

    public ClaimResult claim(Player player, PlayerData data, RewardDefinition reward) {
        if (!plugin.getSeasonManager().isRunning()) return ClaimResult.PAUSED;
        if (reward == null || data.getLevel() < reward.level() || ("premium".equals(reward.track()) && !data.hasPremium())) {
            return ClaimResult.LOCKED;
        }
        if (isClaimed(data, reward)) return ClaimResult.ALREADY_CLAIMED;

        List<String> commands = getCommands(reward);
        if (commands.isEmpty()) return ClaimResult.NOT_CONFIGURED;

        for (String raw : commands) {
            if (raw == null || raw.isBlank()) continue;
            String command = raw
                    .replace("%player%", player.getName())
                    .replace("%uuid%", player.getUniqueId().toString())
                    .replace("%amount%", String.valueOf(reward.amount()))
                    .replace("%level%", String.valueOf(reward.level()))
                    .replace("%track%", reward.track())
                    .replace("%reward_id%", reward.id())
                    .replace("%reward_name%", reward.name());
            boolean accepted;
            try {
                accepted = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
            } catch (RuntimeException exception) {
                plugin.getLogger().severe("Ошибка команды награды " + reward.id() + ": " + exception.getMessage());
                return ClaimResult.COMMAND_FAILED;
            }
            if (!accepted) {
                plugin.getLogger().warning("Команда награды вернула false: " + command);
                return ClaimResult.COMMAND_FAILED;
            }
        }

        try {
            if (!plugin.getDatabase().tryClaim(data.getUuid(), data.getSeasonNumber(), reward.track(), reward.level(), System.currentTimeMillis())) {
                return ClaimResult.ALREADY_CLAIMED;
            }
        } catch (SQLException exception) {
            plugin.getLogger().severe("Команды награды были выполнены, но не удалось записать claim: " + exception.getMessage());
            player.sendMessage("§cВНИМАНИЕ: команда награды выполнена, но запись в БД не удалась. Сообщи администрации: " + reward.id());
            return ClaimResult.ERROR;
        }
        player.sendMessage(plugin.msg("reward-claimed"));
        return ClaimResult.SUCCESS;
    }

    private List<String> getCommands(RewardDefinition reward) {
        List<String> byId = plugin.getIntegrationsConfig().getStringList("reward-commands." + reward.id());
        if (!byId.isEmpty()) return byId.stream().filter(s -> s != null && !s.isBlank()).toList();
        return plugin.getIntegrationsConfig().getStringList("rewards." + reward.type()).stream().filter(s -> s != null && !s.isBlank()).toList();
    }
}
