package ru.vox.battlepass.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import ru.vox.battlepass.model.RewardDefinition;

import java.util.HashMap;
import java.util.Map;

public final class BPMenuHolder implements InventoryHolder {
    public enum Tab { PASS, QUESTS, STATS, INFO }

    private Inventory inventory;
    private Tab tab = Tab.PASS;
    private int page;
    private boolean weeklyQuests;
    private RewardDefinition selectedReward;
    private final Map<Integer, RewardDefinition> rewardSlots = new HashMap<>();

    public void setInventory(Inventory inventory) { this.inventory = inventory; }
    public Tab getTab() { return tab; }
    public void setTab(Tab tab) { this.tab = tab; selectedReward = null; }
    public int getPage() { return page; }
    public void setPage(int page) { this.page = Math.max(0, page); }
    public boolean isWeeklyQuests() { return weeklyQuests; }
    public void setWeeklyQuests(boolean weeklyQuests) { this.weeklyQuests = weeklyQuests; }
    public RewardDefinition getSelectedReward() { return selectedReward; }
    public void setSelectedReward(RewardDefinition selectedReward) { this.selectedReward = selectedReward; }
    public Map<Integer, RewardDefinition> getRewardSlots() { return rewardSlots; }
    public void clearRewardSlots() { rewardSlots.clear(); }

    @Override public Inventory getInventory() { return inventory; }
}
