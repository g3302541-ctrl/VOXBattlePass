package ru.vox.battlepass.model;

public record QuestDefinition(
        String id,
        String title,
        String description,
        String icon,
        String stat,
        double goal,
        int xp
) { }
