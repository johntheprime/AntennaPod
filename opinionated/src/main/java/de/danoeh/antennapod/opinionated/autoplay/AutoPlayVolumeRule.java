package de.danoeh.antennapod.opinionated.autoplay;

public final class AutoPlayVolumeRule {
    public static final int SUPPRESS = -1;
    private final int startMinutes;
    private final int endMinutes;
    private final int volumePercent;

    public AutoPlayVolumeRule(int startMinutes, int endMinutes, int volumePercent) {
        this.startMinutes = startMinutes;
        this.endMinutes = endMinutes;
        this.volumePercent = volumePercent;
    }

    public int getStartMinutes() {
        return startMinutes;
    }

    public int getEndMinutes() {
        return endMinutes;
    }

    public int getVolumePercent() {
        return volumePercent;
    }

    public boolean isSuppressPlayback() {
        return volumePercent == SUPPRESS;
    }

    public boolean matches(int minuteOfDay) {
        if (startMinutes == endMinutes) {
            return true;
        }
        if (startMinutes < endMinutes) {
            return minuteOfDay >= startMinutes && minuteOfDay < endMinutes;
        }
        return minuteOfDay >= startMinutes || minuteOfDay < endMinutes;
    }
}
