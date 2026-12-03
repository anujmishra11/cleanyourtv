package com.gathin.parentalcontrol;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Persists Parental Control configuration and remaining session time offline.
 * Disabled by default until a parent selects apps, sets time, and configures a PIN.
 */
final class ParentalStore {

    static final int ACTION_TURN_OFF_TV = 0;
    static final int ACTION_GO_HOME = 1;

    static final int[] TIME_PRESETS_MIN = {
            15, 30, 45, 60, 90, 120, 180, 240, 300, 360, 420, 480
    };

    private static final String PREFS = "parental_control_prefs";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_PIN = "pin";
    private static final String KEY_PIN_LEN = "pin_len";
    private static final String KEY_APPS = "protected_apps";
    private static final String KEY_ALLOCATED_MIN = "allocated_min";
    private static final String KEY_REMAINING_SEC = "remaining_sec";
    private static final String KEY_ACTION = "timeout_action";
    private static final String KEY_LOCK_SETTINGS = "lock_settings";
    private static final String KEY_WARNED_5M = "warned_5m";
    private static final String KEY_WARNED_1M = "warned_1m";

    private ParentalStore() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isEnabled(Context c) {
        return prefs(c).getBoolean(KEY_ENABLED, false);
    }

    static void setEnabled(Context c, boolean enabled) {
        prefs(c).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    static String getPin(Context c) {
        return prefs(c).getString(KEY_PIN, "");
    }

    static void setPin(Context c, String pin) {
        prefs(c).edit().putString(KEY_PIN, pin == null ? "" : pin).apply();
    }

    static boolean hasPin(Context c) {
        String p = getPin(c);
        return p.length() >= 4;
    }

    static int getPinLength(Context c) {
        int len = prefs(c).getInt(KEY_PIN_LEN, 4);
        return len == 6 ? 6 : 4;
    }

    static void setPinLength(Context c, int len) {
        prefs(c).edit().putInt(KEY_PIN_LEN, len == 6 ? 6 : 4).apply();
    }

    static Set<String> getProtectedPackages(Context c) {
        Set<String> s = prefs(c).getStringSet(KEY_APPS, Collections.emptySet());
        return new HashSet<>(s);
    }

    static void setProtectedPackages(Context c, Set<String> pkgs) {
        prefs(c).edit().putStringSet(KEY_APPS, new HashSet<>(pkgs)).apply();
    }

    static int getAllocatedMinutes(Context c) {
        return prefs(c).getInt(KEY_ALLOCATED_MIN, 60);
    }

    static void setAllocatedMinutes(Context c, int minutes) {
        prefs(c).edit().putInt(KEY_ALLOCATED_MIN, minutes).apply();
    }

    static int getRemainingSeconds(Context c) {
        return Math.max(0, prefs(c).getInt(KEY_REMAINING_SEC, 0));
    }

    static void setRemainingSeconds(Context c, int seconds) {
        prefs(c).edit().putInt(KEY_REMAINING_SEC, Math.max(0, seconds)).apply();
    }

    static void resetRemainingToAllocated(Context c) {
        int sec = getAllocatedMinutes(c) * 60;
        prefs(c).edit()
                .putInt(KEY_REMAINING_SEC, sec)
                .putBoolean(KEY_WARNED_5M, false)
                .putBoolean(KEY_WARNED_1M, false)
                .apply();
    }

    static void addTimeMinutes(Context c, int minutes) {
        int next = Math.min(8 * 3600, getRemainingSeconds(c) + minutes * 60);
        prefs(c).edit()
                .putInt(KEY_REMAINING_SEC, next)
                .putBoolean(KEY_WARNED_5M, next <= 300)
                .putBoolean(KEY_WARNED_1M, next <= 60)
                .apply();
    }

    static int getTimeoutAction(Context c) {
        return prefs(c).getInt(KEY_ACTION, ACTION_TURN_OFF_TV);
    }

    static void setTimeoutAction(Context c, int action) {
        prefs(c).edit().putInt(KEY_ACTION, action == ACTION_GO_HOME ? ACTION_GO_HOME : ACTION_TURN_OFF_TV).apply();
    }

    static boolean isLockSettings(Context c) {
        return prefs(c).getBoolean(KEY_LOCK_SETTINGS, true);
    }

    static void setLockSettings(Context c, boolean lock) {
        prefs(c).edit().putBoolean(KEY_LOCK_SETTINGS, lock).apply();
    }

    static boolean isWarned5Min(Context c) {
        return prefs(c).getBoolean(KEY_WARNED_5M, false);
    }

    static void setWarned5Min(Context c, boolean v) {
        prefs(c).edit().putBoolean(KEY_WARNED_5M, v).apply();
    }

    static boolean isWarned1Min(Context c) {
        return prefs(c).getBoolean(KEY_WARNED_1M, false);
    }

    static void setWarned1Min(Context c, boolean v) {
        prefs(c).edit().putBoolean(KEY_WARNED_1M, v).apply();
    }

    static String formatMinutesLabel(int minutes) {
        if (minutes < 60) {
            return minutes + " min";
        }
        int h = minutes / 60;
        int m = minutes % 60;
        return m == 0 ? (h + (h == 1 ? " hr" : " hrs")) : (h + "h " + m + "m");
    }

    static String formatRemainingCompact(int totalSec) {
        int s = Math.max(0, totalSec);
        int h = s / 3600;
        int m = (s % 3600) / 60;
        int sec = s % 60;
        if (h > 0) {
            return String.format(Locale.US, "%02dh %02dm", h, m);
        }
        return String.format(Locale.US, "%02dm %02ds", m, sec);
    }
}
