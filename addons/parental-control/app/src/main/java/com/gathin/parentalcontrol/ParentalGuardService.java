package com.gathin.parentalcontrol;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Monitors foreground app switches offline via AccessibilityService:
 * - Shows a 5-second top-right remaining-time pill when a protected app opens
 * - Warns at 5 min and 1 min remaining
 * - Turns off TV (GLOBAL_ACTION_LOCK_SCREEN) or returns Home when timer reaches 0
 * - Blocks protected apps behind a Parent PIN + Quick Add Time overlay when remaining == 0
 */
public final class ParentalGuardService extends AccessibilityService {

    static final String ACTION_REFRESH = "com.gathin.parentalcontrol.ACTION_REFRESH";

    private static final Set<String> IGNORED_PACKAGES = new HashSet<>(Arrays.asList(
            "com.gathin.parentalcontrol",
            "com.android.systemui",
            "com.google.android.inputmethod.latin"
    ));

    private static final Set<String> SETTINGS_PACKAGES = new HashSet<>(Arrays.asList(
            "com.android.settings",
            "com.android.tv.settings"
    ));

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;

    private TextView cornerPillView;
    private FrameLayout gateOverlay;

    private String currentPkg = "";
    private boolean tickRunning = false;
    private int ticksSinceSave = 0;
    private long settingsUnlockedUntilMs = 0L;
    private boolean gateShowingForSettings = false;

    private final Runnable hidePillTask = this::hideCornerPill;

    private final Runnable tickTask = new Runnable() {
        @Override
        public void run() {
            if (!tickRunning || !ParentalStore.isEnabled(ParentalGuardService.this)) {
                stopTick();
                return;
            }
            if (!ParentalStore.getProtectedPackages(ParentalGuardService.this).contains(currentPkg)) {
                stopTick();
                return;
            }

            int rem = ParentalStore.getRemainingSeconds(ParentalGuardService.this);
            if (rem <= 0) {
                stopTick();
                onTimeExpired();
                return;
            }

            rem--;
            ParentalStore.setRemainingSeconds(ParentalGuardService.this, rem);
            ticksSinceSave++;

            if (rem == 300 && !ParentalStore.isWarned5Min(ParentalGuardService.this)) {
                ParentalStore.setWarned5Min(ParentalGuardService.this, true);
                boolean goHome = ParentalStore.getTimeoutAction(ParentalGuardService.this) == ParentalStore.ACTION_GO_HOME;
                showCornerPill(
                        goHome ? "⏱ 5 min left — returning Home soon" : "⏱ 5 min left — TV will turn off",
                        0xFFD97706, 6500);
            } else if (rem == 60 && !ParentalStore.isWarned1Min(ParentalGuardService.this)) {
                ParentalStore.setWarned1Min(ParentalGuardService.this, true);
                boolean goHome = ParentalStore.getTimeoutAction(ParentalGuardService.this) == ParentalStore.ACTION_GO_HOME;
                showCornerPill(
                        goHome ? "⏱ 1 min left — returning Home" : "⏱ 1 min left — TV turning off",
                        0xFFDC2626, 6500);
            } else if (rem <= 10 && rem > 0) {
                showCornerPill("⏱ " + rem + "s left", 0xFFDC2626, 2000);
            }

            if (rem <= 0) {
                stopTick();
                onTimeExpired();
                return;
            }
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_REFRESH.equals(intent.getAction())) {
            if (!ParentalStore.isEnabled(this)) {
                stopTick();
                hideCornerPill();
                hideGateOverlay();
            } else if (!currentPkg.isEmpty()) {
                evaluateForegroundPackage(currentPkg, true);
            }
        }
        return super.onStartCommand(intent, flags, startId);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();
        if (IGNORED_PACKAGES.contains(pkg)) return;

        boolean pkgChanged = !pkg.equals(currentPkg);
        currentPkg = pkg;
        evaluateForegroundPackage(pkg, pkgChanged);
    }

    private void evaluateForegroundPackage(String pkg, boolean pkgChanged) {
        if (!ParentalStore.isEnabled(this)) {
            stopTick();
            hideCornerPill();
            hideGateOverlay();
            return;
        }

        if (ParentalStore.isLockSettings(this) && SETTINGS_PACKAGES.contains(pkg)) {
            if (System.currentTimeMillis() > settingsUnlockedUntilMs) {
                stopTick();
                hideCornerPill();
                showPinGate(true);
            }
            return;
        }

        Set<String> protectedPkgs = ParentalStore.getProtectedPackages(this);
        if (protectedPkgs.contains(pkg)) {
            int rem = ParentalStore.getRemainingSeconds(this);
            if (rem <= 0) {
                stopTick();
                hideCornerPill();
                showPinGate(false);
            } else {
                hideGateOverlay();
                if (pkgChanged || !tickRunning) {
                    showCornerPill("⏱ " + ParentalStore.formatRemainingCompact(rem) + " left", 0xDD0F172A, 5000);
                }
                startTick();
            }
        } else {
            stopTick();
            hideCornerPill();
            hideGateOverlay();
        }
    }

    private void startTick() {
        if (tickRunning) return;
        tickRunning = true;
        ticksSinceSave = 0;
        handler.removeCallbacks(tickTask);
        handler.postDelayed(tickTask, 1000L);
    }

    private void stopTick() {
        tickRunning = false;
        handler.removeCallbacks(tickTask);
    }

    private void onTimeExpired() {
        ParentalStore.setRemainingSeconds(this, 0);
        showCornerPill("⏱ Time's up", 0xFFDC2626, 2000);
        int action = ParentalStore.getTimeoutAction(this);
        handler.postDelayed(() -> {
            hideCornerPill();
            if (action == ParentalStore.ACTION_GO_HOME) {
                performGlobalAction(GLOBAL_ACTION_HOME);
            } else {
                if (!performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)) {
                    performGlobalAction(GLOBAL_ACTION_HOME);
                }
            }
        }, 1400L);
    }

    private void showCornerPill(String text, int bgColor, long durationMs) {
        if (!Settings.canDrawOverlays(this) || wm == null) return;
        handler.removeCallbacks(hidePillTask);

        if (cornerPillView == null) {
            cornerPillView = new TextView(this);
            cornerPillView.setTextColor(Color.WHITE);
            cornerPillView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            cornerPillView.setTypeface(Typeface.DEFAULT_BOLD);
            int px = dp(16);
            int py = dp(9);
            cornerPillView.setPadding(px, py, px, py);

            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            lp.gravity = Gravity.TOP | Gravity.END;
            lp.x = dp(28);
            lp.y = dp(24);
            try {
                wm.addView(cornerPillView, lp);
            } catch (Exception ignored) {
                cornerPillView = null;
                return;
            }
        }

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), 0x55FFFFFF);
        cornerPillView.setBackground(bg);
        cornerPillView.setText(text);
        cornerPillView.setVisibility(View.VISIBLE);

        handler.postDelayed(hidePillTask, durationMs);
    }

    private void hideCornerPill() {
        handler.removeCallbacks(hidePillTask);
        if (cornerPillView != null && wm != null) {
            try {
                wm.removeView(cornerPillView);
            } catch (Exception ignored) {}
            cornerPillView = null;
        }
    }

    private void showPinGate(boolean forSettings) {
        if (!Settings.canDrawOverlays(this) || wm == null) {
            performGlobalAction(GLOBAL_ACTION_HOME);
            return;
        }
        if (gateOverlay != null && gateShowingForSettings == forSettings) {
            return;
        }
        hideGateOverlay();
        gateShowingForSettings = forSettings;

        gateOverlay = new FrameLayout(this) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                    hideGateOverlay();
                    performGlobalAction(GLOBAL_ACTION_HOME);
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
        };
        gateOverlay.setBackgroundColor(0xE6020617);

        String title = forSettings ? "Settings Locked" : "Time's Up";
        String sub = forSettings
                ? "Enter Parent PIN to open TV Settings"
                : "No screen time left · Enter Parent PIN to add time";
        int pinLen = ParentalStore.getPinLength(this);

        final PinPadView[] padRef = new PinPadView[1];
        padRef[0] = new PinPadView(this, title, sub, pinLen, new PinPadView.Listener() {
            @Override
            public void onPinEntered(String pin) {
                if (pin.equals(ParentalStore.getPin(ParentalGuardService.this))) {
                    if (forSettings) {
                        settingsUnlockedUntilMs = System.currentTimeMillis() + 5 * 60_000L;
                        hideGateOverlay();
                    } else {
                        showQuickAddTimeCard();
                    }
                } else {
                    padRef[0].showError("Incorrect PIN");
                }
            }

            @Override
            public void onCancel() {
                hideGateOverlay();
                performGlobalAction(GLOBAL_ACTION_HOME);
            }
        });

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
        );
        gateOverlay.addView(padRef[0], flp);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        try {
            wm.addView(gateOverlay, lp);
            padRef[0].focusFirstKey();
        } catch (Exception ignored) {
            gateOverlay = null;
            performGlobalAction(GLOBAL_ACTION_HOME);
        }
    }

    private void showQuickAddTimeCard() {
        if (gateOverlay == null) return;
        gateOverlay.removeAllViews();

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        int pad = dp(28);
        card.setPadding(pad, pad, pad, pad);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xEE18181B);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0x44FFFFFF);
        card.setBackground(bg);

        TextView title = new TextView(this);
        title.setText("Add Screen Time");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Grant extra time for selected apps");
        sub.setTextColor(0xFF94A3B8);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        slp.bottomMargin = dp(18);
        card.addView(sub, slp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        int[] mins = {15, 30, 60, 120};
        String[] labels = {"+15 min", "+30 min", "+1 hr", "+2 hrs"};
        Button firstBtn = null;
        for (int i = 0; i < mins.length; i++) {
            int addM = mins[i];
            Button b = makeActionBtn(labels[i], v -> {
                ParentalStore.addTimeMinutes(this, addM);
                hideGateOverlay();
                evaluateForegroundPackage(currentPkg, true);
            });
            if (i == 0) firstBtn = b;
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(110), dp(50));
            blp.setMargins(dp(6), 0, dp(6), 0);
            row.addView(b, blp);
        }
        card.addView(row);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r2lp.topMargin = dp(14);

        Button openSettingsBtn = makeActionBtn("Parental Settings", v -> {
            hideGateOverlay();
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.putExtra(MainActivity.EXTRA_PRE_UNLOCKED, true);
            startActivity(intent);
        });
        LinearLayout.LayoutParams oslp = new LinearLayout.LayoutParams(dp(200), dp(46));
        oslp.setMargins(dp(6), 0, dp(6), 0);
        row2.addView(openSettingsBtn, oslp);

        Button homeBtn = makeActionBtn("Return Home", v -> {
            hideGateOverlay();
            performGlobalAction(GLOBAL_ACTION_HOME);
        });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(160), dp(46));
        hlp.setMargins(dp(6), 0, dp(6), 0);
        row2.addView(homeBtn, hlp);

        card.addView(row2, r2lp);

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        gateOverlay.addView(card, flp);

        if (firstBtn != null) {
            firstBtn.post(firstBtn::requestFocus);
        }
    }

    private Button makeActionBtn(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        styleActionBtn(b, false);
        b.setOnFocusChangeListener((v, hasFocus) -> styleActionBtn(b, hasFocus));
        b.setOnClickListener(click);
        return b;
    }

    private void styleActionBtn(Button b, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(10));
        d.setColor(focused ? 0xFFF59E0B : 0xFF27272A);
        d.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : 0x33FFFFFF);
        b.setBackground(d);
        b.setTextColor(focused ? 0xFF18181B : Color.WHITE);
    }

    private void hideGateOverlay() {
        if (gateOverlay != null && wm != null) {
            try {
                wm.removeView(gateOverlay);
            } catch (Exception ignored) {}
            gateOverlay = null;
        }
    }

    @Override
    public void onInterrupt() {
        stopTick();
        hideCornerPill();
        hideGateOverlay();
    }

    @Override
    public void onDestroy() {
        stopTick();
        hideCornerPill();
        hideGateOverlay();
        super.onDestroy();
    }

    static boolean isServiceEnabled(Context c) {
        String enabled = Settings.Secure.getString(
                c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        String target = c.getPackageName() + "/" + ParentalGuardService.class.getName();
        String shortTarget = c.getPackageName() + "/." + ParentalGuardService.class.getSimpleName();
        return enabled.contains(target) || enabled.contains(shortTarget);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
