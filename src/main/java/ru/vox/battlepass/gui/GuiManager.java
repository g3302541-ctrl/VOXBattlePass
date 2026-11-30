package ru.vox.battlepass.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.ChatColor;
import ru.vox.battlepass.VOXBattlePassPlugin;
import ru.vox.battlepass.manager.RewardManager;
import ru.vox.battlepass.model.PlayerData;
import ru.vox.battlepass.model.QuestDefinition;
import ru.vox.battlepass.model.QuestProgress;
import ru.vox.battlepass.model.RewardDefinition;
import ru.vox.battlepass.model.SeasonState;

import java.text.DecimalFormat;
import java.util.*;

public final class GuiManager {
    private static final int[] FREE_SLOTS = {10, 11, 12, 13, 14, 15};
    private static final int[] PREMIUM_SLOTS = {37, 38, 39, 40, 41, 42};
    private static final int[] QUEST_SLOTS = {10, 12, 14, 16, 19, 21, 23, 25};
    private static final Set<String> CUSTOM_MODELS = Set.of("fan-tickets", "kit-key", "egg", "kit-case", "kit-case-blue", "donat-case", "fantiki-case", "health-elixir", "elytra", "boot", "jump", "gold-ore", "swords", "vip", "mvp", "premium");
    private final VOXBattlePassPlugin plugin;
    private final DecimalFormat numberFormat = new DecimalFormat("#,##0.##");

    public GuiManager(VOXBattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        PlayerData data = plugin.getPlayerDataManager().get(player);
        BPMenuHolder holder = new BPMenuHolder();
        Inventory inventory = Bukkit.createInventory(holder, 54, ChatColor.translateAlternateColorCodes('&', plugin.getConfig().getString("ui.title", "§0✦ §5VOX §6BATTLE PASS")));
        holder.setInventory(inventory);
        player.openInventory(inventory);
        render(player, holder, data);
    }

    public void refreshIfOpen(Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof BPMenuHolder holder) {
            PlayerData data = plugin.getPlayerDataManager().get(player);
            render(player, holder, data);
        }
    }

    public void render(Player player, BPMenuHolder holder, PlayerData data) {
        Inventory inventory = holder.getInventory();
        if (inventory == null) return;
        inventory.clear();
        holder.clearRewardSlots();
        paintFrame(inventory);
        renderHeader(inventory, holder);
        switch (holder.getTab()) {
            case PASS -> renderPass(player, inventory, holder, data);
            case QUESTS -> renderQuests(inventory, holder, data);
            case STATS -> renderStats(inventory, data);
            case INFO -> renderInfo(inventory, data);
        }
        player.updateInventory();
    }

    private void paintFrame(Inventory inventory) {
        ItemStack background = item(Material.PURPLE_STAINED_GLASS_PANE, "§0.", List.of());
        ItemStack border = item(Material.BLACK_STAINED_GLASS_PANE, "§0.", List.of());
        for (int slot = 0; slot < 54; slot++) inventory.setItem(slot, background);
        for (int slot = 0; slot < 9; slot++) inventory.setItem(slot, border);
        for (int slot = 45; slot < 54; slot++) inventory.setItem(slot, border);
        int[] sides = {9, 17, 18, 26, 27, 35, 36, 44};
        for (int slot : sides) inventory.setItem(slot, border);
    }

    private void renderHeader(Inventory inventory, BPMenuHolder holder) {
        inventory.setItem(0, icon("premium", Material.NETHER_STAR, "§d✦ VOX §6BATTLE PASS", List.of("§7Сезон №" + plugin.getSeasonManager().getState().getNumber())));
        inventory.setItem(2, tabItem(holder.getTab() == BPMenuHolder.Tab.PASS, Material.GOLD_INGOT, "§6Пропуск", "PASS"));
        inventory.setItem(3, tabItem(holder.getTab() == BPMenuHolder.Tab.QUESTS, Material.IRON_SWORD, "§dЗадания", "QUESTS"));
        inventory.setItem(4, tabItem(holder.getTab() == BPMenuHolder.Tab.STATS, Material.BOOK, "§bСтатистика", "STATS"));
        inventory.setItem(5, tabItem(holder.getTab() == BPMenuHolder.Tab.INFO, Material.CLOCK, "§fИнформация", "INFO"));

        SeasonState season = plugin.getSeasonManager().getState();
        String status = season.getStatus() == SeasonState.Status.RUNNING ? "§aАКТИВЕН" : season.getStatus() == SeasonState.Status.PAUSED ? "§cСЕЗОН НА ПАУЗЕ" : "§4ЗАВЕРШЁН";
        List<String> lore = new ArrayList<>();
        lore.add(status);
        lore.add("§7До конца: §e" + formatTime(season.getRemainingMillis()));
        inventory.setItem(8, icon("premium", Material.CLOCK, "§6Сезон №" + season.getNumber(), lore));
    }

    private ItemStack tabItem(boolean selected, Material material, String name, String tab) {
        return item(selected ? Material.YELLOW_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE,
                (selected ? "§6✦ " : "§7") + name,
                List.of("§8Вкладка: " + tab, selected ? "§aОткрыта" : "§eНажми для перехода"));
    }

    private void renderPass(Player player, Inventory inventory, BPMenuHolder holder, PlayerData data) {
        if (holder.getSelectedReward() != null) {
            renderRewardDetail(inventory, holder, data, holder.getSelectedReward());
            return;
        }
        if (!plugin.getSeasonManager().isRunning()) {
            inventory.setItem(34, item(Material.BARRIER, plugin.getSeasonManager().getState().getStatus() == SeasonState.Status.ENDED ? "§4СЕЗОН ЗАВЕРШЁН" : "§cСЕЗОН НА ПАУЗЕ", List.of("§7Получение XP и наград временно остановлено.")));
        }
        int startLevel = holder.getPage() * 6 + 1;
        for (int i = 0; i < 6; i++) {
            int level = startLevel + i;
            RewardDefinition freeReward = plugin.getRewardManager().getReward("free", level);
            if (freeReward != null) {
                inventory.setItem(FREE_SLOTS[i], rewardCard(data, freeReward));
                holder.getRewardSlots().put(FREE_SLOTS[i], freeReward);
            } else {
                inventory.setItem(FREE_SLOTS[i], item(Material.GRAY_STAINED_GLASS_PANE, "§8Уровень " + level, List.of("§7На этом уровне нет награды.")));
            }
            RewardDefinition premiumReward = plugin.getRewardManager().getReward("premium", level);
            if (premiumReward != null) {
                inventory.setItem(PREMIUM_SLOTS[i], rewardCard(data, premiumReward));
                holder.getRewardSlots().put(PREMIUM_SLOTS[i], premiumReward);
            } else {
                inventory.setItem(PREMIUM_SLOTS[i], item(Material.GRAY_STAINED_GLASS_PANE, "§8Уровень " + level, List.of("§7На этом уровне нет награды.")));
            }
        }

        inventory.setItem(9, item(Material.GREEN_STAINED_GLASS_PANE, "§aFREE REWARDS", List.of("§7Бесплатная ветка доступна всем.")));
        inventory.setItem(36, item(Material.ORANGE_STAINED_GLASS_PANE, "§6PREMIUM REWARDS", List.of(data.hasPremium() ? "§aPremium активен" : "§cНужен Premium")));
        renderProgress(inventory, data);

        int pages = Math.max(1, (plugin.getXpManager().getMaxLevel() + 5) / 6);
        inventory.setItem(45, item(holder.getPage() > 0 ? Material.ARROW : Material.GRAY_DYE,
                "§e← Предыдущие награды", List.of("§7Страница " + (holder.getPage() + 1) + "/" + pages)));
        inventory.setItem(49, item(Material.NETHER_STAR, "§dVOX Battle Pass", List.of(
                "§7Сезон: §f" + plugin.getSeasonManager().getState().getNumber(),
                "§7Уровень: §6" + data.getLevel() + "§7/§f" + plugin.getXpManager().getMaxLevel(),
                "§7Получено XP: §e" + numberFormat.format(data.getTotalXp()),
                "§7Нажми на награду, чтобы открыть описание"
        )));
        inventory.setItem(53, item(holder.getPage() < pages - 1 ? Material.ARROW : Material.GRAY_DYE,
                "§eСледующие награды →", List.of("§7Страница " + (holder.getPage() + 1) + "/" + pages)));
        inventory.setItem(47, item(Material.GOLD_INGOT, "§6Premium: " + plugin.getConfig().getString("premium.price", "99") + " " + plugin.getConfig().getString("premium.currency-label", "НЕ НАСТРОЕНО"),
                List.of(data.hasPremium() ? "§aPremium уже активирован" : "§7Покупка подключается через донат-систему сервера", "§8Плагин не списывает валюту самовольно")));
    }

    private void renderProgress(Inventory inventory, PlayerData data) {
        inventory.setItem(19, icon("vip", Material.GOLDEN_HELMET, "§6УРОВЕНЬ " + data.getLevel(), List.of("§7Максимум: 60")));
        int filled = data.getLevel() >= plugin.getXpManager().getMaxLevel() ? 7 :
                (int) Math.floor((data.getXpIntoLevel() / (double) Math.max(1, data.getXpForNextLevel())) * 7.0);
        filled = Math.max(0, Math.min(7, filled));
        for (int i = 0; i < 7; i++) {
            inventory.setItem(20 + i, item(i < filled ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE,
                    i < filled ? "§a■" : "§8■", List.of()));
        }
        inventory.setItem(28, item(Material.EXPERIENCE_BOTTLE, "§e" + numberFormat.format(data.getXpIntoLevel()) + " / " + numberFormat.format(data.getXpForNextLevel()) + " XP",
                List.of("§7Всего XP: §f" + numberFormat.format(data.getTotalXp()), data.getLevel() >= 60 ? "§6Максимальный уровень" : "§7До следующего уровня: §e" + Math.max(0, data.getXpForNextLevel() - data.getXpIntoLevel()))));
        inventory.setItem(29, item(Material.GOLD_INGOT, "§6Уровень " + data.getLevel(), List.of("§7Текущий уровень Battle Pass")));
    }

    private ItemStack rewardCard(PlayerData data, RewardDefinition reward) {
        boolean claimed = plugin.getRewardManager().isClaimed(data, reward);
        boolean locked = reward.track().equals("premium") && !data.hasPremium();
        boolean available = !claimed && !locked && data.getLevel() >= reward.level() && plugin.getSeasonManager().isRunning();
        List<String> lore = new ArrayList<>();
        lore.add("§7Уровень: §f" + reward.level());
        lore.add("§7Количество: §f" + reward.amount());
        if (claimed) lore.add("§a✔ Получено");
        else if (locked) lore.add("§c🔒 Требуется Premium");
        else if (data.getLevel() < reward.level()) lore.add("§7Откроется на уровне §e" + reward.level());
        else if (!plugin.getSeasonManager().isRunning()) lore.add("§cСезон не активен");
        else lore.add("§aНажми, чтобы посмотреть и забрать");
        if (available) lore.add("§6✦ ДОСТУПНО");
        String name = (claimed ? "§a✔ " : locked ? "§8🔒 " : available ? "§6✦ " : "§f") + reward.name();
        return locked ? item(Material.BARRIER, name, lore) : icon(reward.icon(), Material.PAPER, name, lore);
    }

    private void renderRewardDetail(Inventory inventory, BPMenuHolder holder, PlayerData data, RewardDefinition reward) {
        inventory.setItem(22, icon(reward.icon(), Material.PAPER, "§6" + reward.name(), List.of(
                "§7Линия: " + (reward.track().equals("free") ? "§aFREE" : "§6PREMIUM"),
                "§7Требуемый уровень: §e" + reward.level(),
                "§7Количество: §f" + reward.amount(),
                "§7Тип: §f" + reward.type()
        )));
        boolean claimed = plugin.getRewardManager().isClaimed(data, reward);
        boolean locked = reward.track().equals("premium") && !data.hasPremium();
        boolean levelLocked = data.getLevel() < reward.level();
        inventory.setItem(30, item(claimed ? Material.LIME_STAINED_GLASS_PANE : locked || levelLocked ? Material.RED_STAINED_GLASS_PANE : Material.YELLOW_STAINED_GLASS_PANE,
                claimed ? "§a✔ Награда получена" : locked ? "§c🔒 Требуется Premium" : levelLocked ? "§cНужен уровень " + reward.level() : "§eСтатус: доступна",
                List.of("§7Сезон №" + plugin.getSeasonManager().getState().getNumber())));
        if (claimed) {
            inventory.setItem(31, item(Material.LIME_STAINED_GLASS_PANE, "§aУЖЕ ПОЛУЧЕНО", List.of("§7Повторная выдача невозможна.")));
        } else if (locked || levelLocked || !plugin.getSeasonManager().isRunning()) {
            inventory.setItem(31, item(Material.BARRIER, "§cЗАБРАТЬ НЕЛЬЗЯ", List.of(locked ? "§7Активируй Premium." : levelLocked ? "§7Прокачай Battle Pass." : "§7Сезон на паузе или завершён.")));
        } else {
            inventory.setItem(31, item(Material.EMERALD, "§aЗАБРАТЬ НАГРАДУ", List.of("§7Нажми, чтобы получить награду.")));
        }
        inventory.setItem(49, item(Material.ARROW, "§e← Назад к пропуску", List.of("§7Вернуться к наградам")));
    }

    private void renderQuests(Inventory inventory, BPMenuHolder holder, PlayerData data) {
        boolean weekly = holder.isWeeklyQuests();
        List<QuestProgress> active = plugin.getQuestManager().getActive(data, weekly);
        for (int i = 0; i < active.size() && i < QUEST_SLOTS.length; i++) {
            QuestProgress progress = active.get(i);
            QuestDefinition quest = plugin.getQuestManager().getDefinition(progress.getQuestId(), weekly);
            if (quest == null) continue;
            double ratio = Math.min(1.0, progress.getProgress() / quest.goal());
            String status = ratio >= 1 ? "§a✔ Выполнено" : "§e" + numberFormat.format(progress.getProgress()) + " / " + numberFormat.format(quest.goal());
            List<String> lore = List.of(
                    "§7" + quest.description(),
                    "§7Прогресс: " + status,
                    "§7" + progressBar(ratio, 10),
                    "§7Награда: §e+" + quest.xp() + " XP",
                    progress.getProgress() >= quest.goal() ? "§aЗадание выполнено" : "§8Выполняй действия на сервере"
            );
            inventory.setItem(QUEST_SLOTS[i], icon(quest.icon(), questMaterial(quest.icon()), (ratio >= 1 ? "§a✔ " : "§f") + quest.title(), lore));
        }
        inventory.setItem(8, item(Material.CLOCK, "§6Обновление через", List.of("§e" + formatTime(weekly ? plugin.getSeasonManager().getWeeklyRemainingMillis() : plugin.getSeasonManager().getDailyRemainingMillis()))));
        inventory.setItem(45, item(Material.PAPER, "§dЕЖЕДНЕВНЫЕ", List.of("§7Активных заданий: 3", !weekly ? "§aВыбрано" : "§eНажми для выбора")));
        inventory.setItem(53, item(Material.WRITABLE_BOOK, "§6ЕЖЕНЕДЕЛЬНЫЕ", List.of("§7Активных заданий: 5", weekly ? "§aВыбрано" : "§eНажми для выбора")));
        inventory.setItem(49, item(Material.NETHER_STAR, weekly ? "§6Еженедельные задания" : "§dЕжедневные задания", List.of("§7XP начисляется один раз за каждое задание.")));
    }

    private void renderStats(Inventory inventory, PlayerData data) {
        inventory.setItem(10, stat(Material.GOLD_INGOT, "§6Уровень", String.valueOf(data.getLevel()) + "/" + plugin.getXpManager().getMaxLevel()));
        inventory.setItem(12, stat(Material.EXPERIENCE_BOTTLE, "§eВсего XP", numberFormat.format(data.getTotalXp())));
        inventory.setItem(14, stat(Material.IRON_SWORD, "§cУбийства игроков", numberFormat.format(data.getStat("kills"))));
        inventory.setItem(16, stat(Material.CLOCK, "§bАктивное время", formatTime((long) data.getStat("active_seconds") * 1000L)));
        inventory.setItem(19, stat(Material.ELYTRA, "§9Путь на элитрах", numberFormat.format(data.getStat("elytra_distance")) + " блоков"));
        inventory.setItem(21, stat(Material.LEATHER_BOOTS, "§6Пеший путь", numberFormat.format(data.getStat("walk_distance")) + " блоков"));
        inventory.setItem(23, stat(Material.FEATHER, "§fПрыжки", numberFormat.format(data.getStat("jumps"))));
        inventory.setItem(25, stat(Material.GOLD_ORE, "§6Золотая руда", numberFormat.format(data.getStat("gold_ore"))));
        inventory.setItem(28, stat(Material.DIAMOND_ORE, "§bАлмазы", numberFormat.format(data.getStat("diamonds"))));
        inventory.setItem(30, stat(Material.EMERALD_ORE, "§aИзумруды", numberFormat.format(data.getStat("emerald_ore"))));
        inventory.setItem(32, stat(Material.OBSIDIAN, "§5Обсидиан", numberFormat.format(data.getStat("obsidian"))));
        inventory.setItem(34, stat(Material.GOLDEN_APPLE, "§eЗолотые яблоки", numberFormat.format(data.getStat("golden_apples"))));
        inventory.setItem(37, stat(Material.ENCHANTED_GOLDEN_APPLE, "§dЗачарованные яблоки", numberFormat.format(data.getStat("enchanted_apples"))));
        inventory.setItem(39, stat(Material.ANCIENT_DEBRIS, "§8Древние обломки", numberFormat.format(data.getStat("ancient_debris"))));
        inventory.setItem(41, stat(Material.RAW_GOLD, "§6Особая золотая руда", numberFormat.format(data.getStat("special_gold_ore"))));
        inventory.setItem(43, stat(Material.BOOK, "§aВыполнено заданий", "§f" + numberFormat.format(data.getStat("daily_completed")) + "§7 / §f" + numberFormat.format(data.getStat("weekly_completed"))));
    }



    private String progressBar(double ratio, int length) {
        int filled = Math.max(0, Math.min(length, (int) Math.floor(ratio * length)));
        return "§a" + "■".repeat(filled) + "§8" + "■".repeat(length - filled);
    }

    private Material questMaterial(String icon) {
        return switch (icon) {
            case "swords" -> Material.IRON_SWORD;
            case "clock" -> Material.CLOCK;
            case "elytra" -> Material.ELYTRA;
            case "boot" -> Material.LEATHER_BOOTS;
            case "jump" -> Material.NETHER_STAR;
            case "gold-ore" -> Material.GOLD_ORE;
            case "diamond" -> Material.DIAMOND_ORE;
            case "emerald" -> Material.EMERALD_ORE;
            case "obsidian" -> Material.OBSIDIAN;
            case "apple" -> Material.GOLDEN_APPLE;
            case "ancient-debris" -> Material.ANCIENT_DEBRIS;
            default -> Material.BOOK;
        };
    }

    private ItemStack stat(Material material, String title, String value) {
        return item(material, title, List.of("§7" + value));
    }

    private void renderInfo(Inventory inventory, PlayerData data) {
        SeasonState state = plugin.getSeasonManager().getState();
        inventory.setItem(20, item(Material.CLOCK, "§6Информация о сезоне", List.of(
                "§7Сезон: §f#" + state.getNumber(),
                "§7Статус: " + (state.getStatus() == SeasonState.Status.RUNNING ? "§aАКТИВЕН" : state.getStatus() == SeasonState.Status.PAUSED ? "§cПАУЗА" : "§4ЗАВЕРШЁН"),
                "§7До конца: §e" + formatTime(state.getRemainingMillis()),
                "§7Длительность: §f60 дней активного времени"
        )));
        inventory.setItem(22, icon("vip", Material.GOLDEN_HELMET, "§6Прогресс Battle Pass", List.of(
                "§7Уровень: §e" + data.getLevel() + "/60",
                "§7XP: §f" + numberFormat.format(data.getTotalXp()),
                "§7Наград в каждой линии: §f30"
        )));
        inventory.setItem(24, icon("premium", Material.NETHER_STAR, "§dPremium", List.of(
                data.hasPremium() ? "§aPremium активен в этом сезоне" : "§cPremium ещё не активирован",
                "§7Цена: §e" + plugin.getConfig().getString("premium.price", "99"),
                "§7Валюта: §f" + plugin.getConfig().getString("premium.currency-label", "НЕ НАСТРОЕНО"),
                "§8Платёжный API не найден в переданных файлах"
        )));
        inventory.setItem(31, item(Material.BOOK, "§bО системе", List.of(
                "§7FREE и PREMIUM ветки наград",
                "§7Ежедневные и еженедельные задания",
                "§7Прогресс сохраняется в SQLite",
                "§7При STOP сезонные таймеры замораживаются"
        )));
        inventory.setItem(49, item(Material.ARROW, "§e← К пропуску", List.of("§7Вернуться на главную страницу")));
    }

    private ItemStack icon(String model, Material fallback, String title, List<String> lore) {
        ItemStack stack = new ItemStack(fallback);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (CUSTOM_MODELS.contains(model)) {
                try { meta.setItemModel(new NamespacedKey("vox_battlepass", model)); }
                catch (IllegalArgumentException ignored) { }
            }
            meta.setDisplayName(title);
            meta.setLore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack item(Material material, String title, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(title);
            meta.setLore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private String formatTime(long millis) {
        long totalMinutes = Math.max(0, millis) / 60_000L;
        long days = totalMinutes / (24 * 60);
        long hours = (totalMinutes % (24 * 60)) / 60;
        long minutes = totalMinutes % 60;
        return days + "д. " + hours + "ч. " + minutes + "м.";
    }


    private void requestPremiumPurchase(Player player) {
        String raw = plugin.getIntegrationsConfig().getString("premium-purchase.request-command", "").trim();
        if (raw.isEmpty()) {
            player.sendMessage("§eПокупка Premium пока не подключена. Используй магазин сервера или обратись к администрации.");
            return;
        }
        String command = raw.replace("%player%", player.getName())
                .replace("%uuid%", player.getUniqueId().toString())
                .replace("%price%", String.valueOf(plugin.getConfig().getInt("premium.price", 99)))
                .replace("%currency%", plugin.getConfig().getString("premium.currency-label", "НЕ НАСТРОЕНО"));
        if (command.startsWith("/")) command = command.substring(1);
        try {
            if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) {
                player.sendMessage("§aЗапрос на покупку Premium отправлен. Подписка активируется только после подтверждения оплаты платёжной системой.");
            } else {
                player.sendMessage("§cНе удалось отправить запрос в платёжную систему. Обратись к администрации.");
            }
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Ошибка команды покупки Premium: " + exception.getMessage());
            player.sendMessage("§cОшибка платёжной интеграции. Обратись к администрации.");
        }
    }

    public void handleClick(Player player, BPMenuHolder holder, int slot) {
        PlayerData data = plugin.getPlayerDataManager().get(player);
        if (slot == 2) holder.setTab(BPMenuHolder.Tab.PASS);
        else if (slot == 3) holder.setTab(BPMenuHolder.Tab.QUESTS);
        else if (slot == 4) holder.setTab(BPMenuHolder.Tab.STATS);
        else if (slot == 5) holder.setTab(BPMenuHolder.Tab.INFO);
        else if (holder.getTab() == BPMenuHolder.Tab.PASS) {
            if (holder.getSelectedReward() != null) {
                if (slot == 49) holder.setSelectedReward(null);
                else if (slot == 31) {
                    RewardManager.ClaimResult result = plugin.getRewardManager().claim(player, data, holder.getSelectedReward());
                    switch (result) {
                        case NOT_CONFIGURED -> player.sendMessage(plugin.msg("reward-not-configured"));
                        case LOCKED -> player.sendMessage(plugin.msg("reward-locked"));
                        case PAUSED -> player.sendMessage(plugin.msg("reward-paused"));
                        case ALREADY_CLAIMED -> player.sendMessage(plugin.msg("reward-already-claimed"));
                        case COMMAND_FAILED, ERROR -> player.sendMessage("§cНе удалось выдать награду. Администрация должна проверить консоль.");
                        case SUCCESS -> { }
                    }
                }
            } else if (slot == 45 && holder.getPage() > 0) {
                holder.setPage(holder.getPage() - 1);
            } else if (slot == 53) {
                int pages = Math.max(1, (plugin.getXpManager().getMaxLevel() + 5) / 6);
                holder.setPage(Math.min(pages - 1, holder.getPage() + 1));
            } else if (slot == 47) {
                requestPremiumPurchase(player);
            } else if (holder.getRewardSlots().containsKey(slot)) {
                holder.setSelectedReward(holder.getRewardSlots().get(slot));
            }
        } else if (holder.getTab() == BPMenuHolder.Tab.QUESTS) {
            if (slot == 45) holder.setWeeklyQuests(false);
            else if (slot == 53) holder.setWeeklyQuests(true);
        } else if (holder.getTab() == BPMenuHolder.Tab.INFO && slot == 49) {
            holder.setTab(BPMenuHolder.Tab.PASS);
        }
        render(player, holder, data);
    }
}
