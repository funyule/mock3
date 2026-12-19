package cn.zaink.mock3.application.consts;

/**
 * Shared enable flag for projects, APIs, and responses.
 * 1 = enabled. Any other stored value is treated as disabled.
 */
public final class EnableFlag {

    public static final int ENABLED = 1;
    public static final int DISABLED = 0;

    private EnableFlag() {
    }

    public static boolean isEnabled(Integer value) {
        return value != null && value == ENABLED;
    }

    public static int normalize(Integer value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        return value == ENABLED ? ENABLED : DISABLED;
    }
}
