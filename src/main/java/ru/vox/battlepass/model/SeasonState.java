package ru.vox.battlepass.model;

public final class SeasonState {
    public enum Status { RUNNING, PAUSED, ENDED }

    private int number;
    private Status status;
    private long durationMillis;
    private long activeElapsedMillis;
    private long lastWallClockMillis;
    private long tickCounter;

    public SeasonState(int number, Status status, long durationMillis, long activeElapsedMillis, long lastWallClockMillis) {
        this.number = number;
        this.status = status;
        this.durationMillis = durationMillis;
        this.activeElapsedMillis = activeElapsedMillis;
        this.lastWallClockMillis = lastWallClockMillis;
    }

    public int getNumber() { return number; }
    public Status getStatus() { return status; }
    public long getDurationMillis() { return durationMillis; }
    public long getActiveElapsedMillis() { return activeElapsedMillis; }
    public long getLastWallClockMillis() { return lastWallClockMillis; }
    public long getTickCounter() { return tickCounter; }

    public void setStatus(Status status) { this.status = status; }
    public void setLastWallClockMillis(long value) { lastWallClockMillis = value; }
    public void setActiveElapsedMillis(long value) { activeElapsedMillis = Math.max(0, value); }
    public void addActiveMillis(long value) { activeElapsedMillis = Math.max(0, activeElapsedMillis + value); }
    public void tick() { tickCounter++; }

    public long getRemainingMillis() { return Math.max(0L, durationMillis - activeElapsedMillis); }
    public boolean isRunning() { return status == Status.RUNNING; }
}
