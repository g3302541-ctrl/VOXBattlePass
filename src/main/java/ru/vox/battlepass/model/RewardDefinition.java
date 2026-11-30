package ru.vox.battlepass.model;

public record RewardDefinition(
        int level,
        String track,
        String id,
        String type,
        String name,
        int amount,
        String icon
) { }
