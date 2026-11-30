package ru.vox.battlepass.model;

public final class QuestProgress {
    private final String questId;
    private double progress;

    public QuestProgress(String questId, double progress) {
        this.questId = questId;
        this.progress = Math.max(0, progress);
    }

    public String getQuestId() { return questId; }
    public double getProgress() { return progress; }
    public void add(double amount) { progress = Math.max(0, progress + amount); }
    public void setProgress(double progress) { this.progress = Math.max(0, progress); }
}
