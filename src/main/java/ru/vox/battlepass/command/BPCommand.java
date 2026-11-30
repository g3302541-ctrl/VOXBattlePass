package ru.vox.battlepass.command;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.OfflinePlayer;
import java.sql.SQLException;
import ru.vox.battlepass.VOXBattlePassPlugin;
import ru.vox.battlepass.model.PlayerData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class BPCommand implements CommandExecutor, TabCompleter {
    private final VOXBattlePassPlugin plugin;

    public BPCommand(VOXBattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Игрок должен открыть Battle Pass в игре: /bpm");
                return true;
            }
            plugin.recordActivity(player);
            plugin.getGuiManager().open(player);
            return true;
        }
        if (!sender.hasPermission("voxpass.admin")) {
            sender.sendMessage(plugin.msg("no-permission"));
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "stop" -> {
                if (plugin.getSeasonManager().pause()) sender.sendMessage(plugin.msg("season-stopped"));
                else sender.sendMessage(plugin.getSeasonManager().getState().getStatus().name().equals("ENDED")
                        ? plugin.msg("season-ended") : plugin.msg("season-already-paused"));
            }
            case "start" -> {
                if (plugin.getSeasonManager().resume()) sender.sendMessage(plugin.msg("season-started"));
                else sender.sendMessage(plugin.getSeasonManager().getState().getStatus().name().equals("ENDED")
                        ? plugin.msg("season-ended-cannot-start") : plugin.msg("season-already-running"));
            }
            case "reload" -> {
                plugin.reloadAllConfigs();
                sender.sendMessage("§aКонфигурации VOXBattlePass перезагружены. Состояние сезона и база данных не сброшены.");
            }
            case "xp" -> addXp(sender, args);
            case "setlevel" -> setLevel(sender, args);
            case "premium" -> premium(sender, args);
            case "status" -> sender.sendMessage("§6VOX BP §7| Сезон #" + plugin.getSeasonManager().getState().getNumber()
                    + " | " + plugin.getSeasonManager().getState().getStatus().name()
                    + " | Осталось: " + plugin.getSeasonManager().getState().getRemainingMillis() / 1000 / 60 + " мин.");
            case "newseason" -> newSeason(sender, args);
            default -> sender.sendMessage("§eКоманды: /bpm, /bpm stop, /bpm start, /bpm reload, /bpm status, /bpm newseason <номер>, /bpm xp <игрок> <кол-во>, /bpm setlevel <игрок> <уровень>, /bpm premium <grant|revoke> <игрок>");
        }
        return true;
    }


    private void newSeason(CommandSender sender, String[] args) {
        if (args.length != 2) { sender.sendMessage("§eИспользование: /bpm newseason <новый_номер>"); return; }
        int number;
        try { number = Integer.parseInt(args[1]); }
        catch (NumberFormatException ex) { sender.sendMessage("§cНомер сезона должен быть целым числом."); return; }
        if (!plugin.getSeasonManager().startNewSeason(number)) {
            sender.sendMessage("§cНовый сезон можно создать только после ENDED, с номером больше текущего.");
            return;
        }
        plugin.getPlayerDataManager().resetLoadedPlayersForNewSeason();
        sender.sendMessage("§aСезон #" + number + " создан. Прогресс игроков и Premium для нового сезона сброшены; история claims сохранена.");
    }

    private void addXp(CommandSender sender, String[] args) {
        if (args.length != 3) { sender.sendMessage("§eИспользование: /bpm xp <игрок> <количество>"); return; }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) { sender.sendMessage("§cИгрок должен быть онлайн."); return; }
        long amount;
        try { amount = Long.parseLong(args[2]); }
        catch (NumberFormatException ex) { sender.sendMessage("§cКоличество XP должно быть целым числом."); return; }
        PlayerData data = plugin.getPlayerDataManager().get(target);
        if (!plugin.getXpManager().addXp(target, data, amount, "admin")) sender.sendMessage("§cXP не начислен: сезон не активен или значение неверно.");
        else sender.sendMessage("§aИгроку " + target.getName() + " начислено " + amount + " XP.");
    }

    private void setLevel(CommandSender sender, String[] args) {
        if (args.length != 3) { sender.sendMessage("§eИспользование: /bpm setlevel <игрок> <уровень>"); return; }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) { sender.sendMessage("§cИгрок должен быть онлайн."); return; }
        int level;
        try { level = Integer.parseInt(args[2]); }
        catch (NumberFormatException ex) { sender.sendMessage("§cУровень должен быть числом."); return; }
        if (level < 1 || level > plugin.getXpManager().getMaxLevel()) { sender.sendMessage("§cУровень должен быть от 1 до " + plugin.getXpManager().getMaxLevel() + "."); return; }
        plugin.getXpManager().setLevel(plugin.getPlayerDataManager().get(target), level);
        plugin.getGuiManager().refreshIfOpen(target);
        sender.sendMessage("§aУровень игрока " + target.getName() + " установлен на " + level + ".");
    }

    private void premium(CommandSender sender, String[] args) {
        if (args.length != 3 || !(args[1].equalsIgnoreCase("grant") || args[1].equalsIgnoreCase("revoke"))) {
            sender.sendMessage("§eИспользование: /bpm premium <grant|revoke> <игрок>");
            return;
        }
        boolean grant = args[1].equalsIgnoreCase("grant");
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target != null) {
            PlayerData data = plugin.getPlayerDataManager().get(target);
            data.setPremium(grant);
            plugin.markDirty(data);
            plugin.getPlayerDataManager().save(data);
            plugin.getGuiManager().refreshIfOpen(target);
            sender.sendMessage("§aPremium для " + target.getName() + (grant ? " активирован." : " отозван."));
            target.sendMessage(grant ? "§6✦ Premium Battle Pass активирован! Теперь доступны все накопленные награды Premium." : "§cPremium Battle Pass отключён.");
            return;
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayer(args[2]);
        if (!offline.hasPlayedBefore() && offline.getName() == null) {
            sender.sendMessage("§cНе удалось найти игрока " + args[2] + ". Игрок должен хотя бы один раз заходить на сервер.");
            return;
        }
        try {
            PlayerData data = plugin.getPlayerDataManager().loadOffline(offline.getUniqueId(), offline.getName() == null ? args[2] : offline.getName());
            data.setPremium(grant);
            plugin.getPlayerDataManager().save(data);
            sender.sendMessage("§aPremium для офлайн-игрока " + args[2] + (grant ? " активирован." : " отозван."));
        } catch (SQLException exception) {
            plugin.getLogger().severe("Не удалось обновить Premium для " + args[2] + ": " + exception.getMessage());
            sender.sendMessage("§cНе удалось обновить Premium: ошибка SQLite.");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("voxpass.admin")) return List.of();
        if (args.length == 1) return filter(List.of("stop", "start", "reload", "status", "newseason", "xp", "setlevel", "premium"), args[0]);
        if (args.length == 2 && (args[0].equalsIgnoreCase("xp") || args[0].equalsIgnoreCase("setlevel"))) {
            return onlineNames(args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("premium")) return filter(List.of("grant", "revoke"), args[1]);
        if (args.length == 3 && args[0].equalsIgnoreCase("premium")) return onlineNames(args[2]);
        if (args.length == 3 && args[0].equalsIgnoreCase("setlevel")) return filter(List.of("1", "10", "20", "30", "40", "50", "60"), args[2]);
        return List.of();
    }

    private List<String> onlineNames(String prefix) {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) if (player.getName().toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) names.add(player.getName());
        return names;
    }

    private List<String> filter(List<String> values, String prefix) {
        return values.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))).toList();
    }
}
