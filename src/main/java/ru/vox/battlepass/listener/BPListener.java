package ru.vox.battlepass.listener;

import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import ru.vox.battlepass.VOXBattlePassPlugin;
import ru.vox.battlepass.gui.BPMenuHolder;
import ru.vox.battlepass.model.PlayerData;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class BPListener implements Listener {
    private final VOXBattlePassPlugin plugin;

    public BPListener(VOXBattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        plugin.clearActivity(event.getPlayer().getUniqueId());
        plugin.getPlayerDataManager().get(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        plugin.getPlayerDataManager().unload(event.getPlayer().getUniqueId());
        plugin.clearActivity(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        plugin.recordActivity(player);
        if (!(event.getView().getTopInventory().getHolder() instanceof BPMenuHolder holder)) return;
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= holder.getInventory().getSize()) return;
        plugin.getGuiManager().handleClick(player, holder, event.getRawSlot());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player) plugin.recordActivity(player);
        if (event.getView().getTopInventory().getHolder() instanceof BPMenuHolder) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId()) || isNpc(victim) || isNpc(killer)) return;
        if (!plugin.getSeasonManager().isRunning()) return;
        try {
            long now = System.currentTimeMillis();
            long cooldown = plugin.getConfig().getLong("tracking.kill-repeat-cooldown-seconds", 600) * 1000L;
            if (plugin.getDatabase().isKillFarm(killer.getUniqueId(), victim.getUniqueId(), now, cooldown)) return;
            PlayerData data = plugin.getPlayerDataManager().get(killer);
            data.addStat("kills", 1);
            plugin.getQuestManager().addProgress(killer, data, "kills", 1);
            plugin.markDirty(data);
            plugin.recordActivity(killer);
        } catch (SQLException exception) {
            plugin.getLogger().warning("Не удалось проверить повторное убийство: " + exception.getMessage());
        }
    }

    private boolean isNpc(Player player) {
        if (player.hasMetadata("NPC") || player.hasMetadata("npc")) return true;
        for (String tag : player.getScoreboardTags()) {
            if (tag.equalsIgnoreCase("NPC") || tag.toLowerCase(Locale.ROOT).startsWith("npc:")) return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent) return;
        if (event.getTo() == null || !event.getFrom().getWorld().equals(event.getTo().getWorld())) return;
        double distance = event.getFrom().distance(event.getTo());
        if (distance < 0.02) return;
        double max = Math.max(1.0, plugin.getConfig().getDouble("tracking.max-counted-move-distance", 8.0));
        if (distance > max) return;
        Player player = event.getPlayer();
        plugin.recordActivity(player);
        if (!plugin.getSeasonManager().isRunning()) return;
        PlayerData data = plugin.getPlayerDataManager().get(player);
        if (player.isGliding()) {
            data.addStat("elytra_distance", distance);
            plugin.getQuestManager().addProgress(player, data, "elytra_distance", distance);
        } else if (player.isOnGround() && !player.isInsideVehicle() && !player.isFlying()) {
            data.addStat("walk_distance", distance);
            plugin.getQuestManager().addProgress(player, data, "walk_distance", distance);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onJump(PlayerJumpEvent event) {
        Player player = event.getPlayer();
        plugin.recordActivity(player);
        if (!plugin.getSeasonManager().isRunning()) return;
        PlayerData data = plugin.getPlayerDataManager().get(player);
        data.addStat("jumps", 1);
        plugin.getQuestManager().addProgress(player, data, "jumps", 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        plugin.recordActivity(player);
        if (!plugin.getSeasonManager().isRunning() || player.getGameMode().name().equals("CREATIVE")) return;
        Block block = event.getBlock();
        Material type = block.getType();
        PlayerData data = plugin.getPlayerDataManager().get(player);
        boolean changed = false;
        if (type == Material.GOLD_ORE || type == Material.DEEPSLATE_GOLD_ORE || type == Material.NETHER_GOLD_ORE) {
            data.addStat("gold_ore", 1);
            plugin.getQuestManager().addProgress(player, data, "gold_ore", 1);
            changed = true;
        }
        if (type == Material.EMERALD_ORE || type == Material.DEEPSLATE_EMERALD_ORE) {
            data.addStat("emerald_ore", 1);
            plugin.getQuestManager().addProgress(player, data, "emerald_ore", 1);
            changed = true;
        }
        if (type == Material.OBSIDIAN) {
            data.addStat("obsidian", 1);
            plugin.getQuestManager().addProgress(player, data, "obsidian", 1);
            changed = true;
        }
        if (type == Material.ANCIENT_DEBRIS) {
            data.addStat("ancient_debris", 1);
            plugin.getQuestManager().addProgress(player, data, "ancient_debris", 1);
            changed = true;
        }
        List<String> specialMaterials = plugin.getConfig().getStringList("tracking.special-gold-ore-materials");
        for (String materialName : specialMaterials) {
            Material customMaterial = Material.matchMaterial(materialName);
            if (customMaterial != null && customMaterial == type) {
                data.addStat("special_gold_ore", 1);
                plugin.getQuestManager().addProgress(player, data, "special_gold_ore", 1);
                changed = true;
                break;
            }
        }
        if (changed) plugin.markDirty(data);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        Material source = event.getBlockState().getType();
        if (source != Material.DIAMOND_ORE && source != Material.DEEPSLATE_DIAMOND_ORE) return;
        Player player = event.getPlayer();
        if (!plugin.getSeasonManager().isRunning()) return;
        int diamonds = 0;
        for (org.bukkit.entity.Item drop : event.getItems()) {
            if (drop.getItemStack().getType() == Material.DIAMOND) diamonds += drop.getItemStack().getAmount();
        }
        if (diamonds <= 0) return;
        PlayerData data = plugin.getPlayerDataManager().get(player);
        data.addStat("diamonds", diamonds);
        plugin.getQuestManager().addProgress(player, data, "diamonds", diamonds);
        plugin.markDirty(data);
        plugin.recordActivity(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        plugin.recordActivity(player);
        if (!plugin.getSeasonManager().isRunning()) return;
        ItemStack item = event.getItem();
        PlayerData data = plugin.getPlayerDataManager().get(player);
        if (item.getType() == Material.GOLDEN_APPLE) {
            data.addStat("golden_apples", 1);
            plugin.getQuestManager().addProgress(player, data, "golden_apples", 1);
        } else if (item.getType() == Material.ENCHANTED_GOLDEN_APPLE) {
            data.addStat("enchanted_apples", 1);
            plugin.getQuestManager().addProgress(player, data, "enchanted_apples", 1);
        }
        plugin.markDirty(data);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) { plugin.recordActivity(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnimation(PlayerAnimationEvent event) { plugin.recordActivity(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) { plugin.recordActivity(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Player player) plugin.recordActivity(player);
    }
}
