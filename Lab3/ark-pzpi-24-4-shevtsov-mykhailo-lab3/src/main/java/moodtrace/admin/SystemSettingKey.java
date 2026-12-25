package moodtrace.admin;

/** Параметри бізнес-логіки, які адміністратор змінює без перезапуску сервера. */
public enum SystemSettingKey {
    CORRELATION_MIN_DAYS(14, 14, 90),
    MIN_QUALITY_WINDOWS(360, 1, 1440),
    RESEARCH_MIN_PARTICIPANTS(3, 3, 100),
    ANOMALY_THRESHOLD_X10(35, 20, 60),
    TAG_MIN_GROUP(5, 3, 50),
    MOVING_AVERAGE_DAYS(7, 2, 30),
    RAW_RETENTION_DAYS(30, 1, 30),
    BACKUP_RETENTION_DAYS(7, 1, 30);

    private final int defaultValue;
    private final int min;
    private final int max;

    SystemSettingKey(int defaultValue, int min, int max) {
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
    }

    public int defaultValue() { return defaultValue; }
    public int min() { return min; }
    public int max() { return max; }

    public boolean accepts(int value) {
        return value >= min && value <= max;
    }
}
