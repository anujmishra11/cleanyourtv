package com.gathin.parentalcontrol;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * D-pad settings & setup screen for Parental Control.
 * Disabled by default; requires Parent PIN to reopen once Parental Mode is enabled.
 */
public final class MainActivity extends Activity {

    static final String EXTRA_PRE_UNLOCKED = "pre_unlocked";

    private static final String LAUNCHER_PKG = "com.gathin.tvhome";

    private FrameLayout root;
    private boolean unlocked = false;

    // Draft settings edited in UI until Save & Apply
    private boolean draftEnabled;
    private Set<String> draftApps;
    private int draftMinutes;
    private int draftPinLength;
    private String draftPin;
    private int draftAction;
    private boolean draftLockSettings;
    private boolean showAdvanced = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B1120);
        setContentView(root);

        loadDraft();
        boolean preUnlocked = getIntent().getBooleanExtra(EXTRA_PRE_UNLOCKED, false);
        if (ParentalStore.isEnabled(this) && ParentalStore.hasPin(this) && !preUnlocked) {
            unlocked = false;
            showUnlockScreen();
        } else {
            unlocked = true;
            showSettingsScreen();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (unlocked && root.getChildCount() > 0 && "settings".equals(root.getTag())) {
            showSettingsScreen();
        }
    }

    private void loadDraft() {
        draftEnabled = ParentalStore.isEnabled(this);
        draftApps = ParentalStore.getProtectedPackages(this);
        draftMinutes = ParentalStore.getAllocatedMinutes(this);
        draftPinLength = ParentalStore.getPinLength(this);
        draftPin = ParentalStore.getPin(this);
        draftAction = ParentalStore.getTimeoutAction(this);
        draftLockSettings = ParentalStore.isLockSettings(this);
    }

    private void showUnlockScreen() {
        root.setTag("unlock");
        root.removeAllViews();

        final PinPadView[] padRef = new PinPadView[1];
        padRef[0] = new PinPadView(
                this,
                "Parental Control",
                "Enter Parent PIN to change settings",
                ParentalStore.getPinLength(this),
                new PinPadView.Listener() {
                    @Override
                    public void onPinEntered(String pin) {
                        if (pin.equals(ParentalStore.getPin(MainActivity.this))) {
                            unlocked = true;
                            showSettingsScreen();
                        } else {
                            padRef[0].showError("Incorrect PIN");
                        }
                    }

                    @Override
                    public void onCancel() {
                        finish();
                    }
                }
        );

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        root.addView(padRef[0], lp);
        padRef[0].focusFirstKey();
    }

    private void showSettingsScreen() {
        root.setTag("settings");
        root.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int padH = dp(64);
        int padV = dp(32);
        col.setPadding(padH, padV, padH, padV);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("Parental Control");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(title, tlp);

        TextView statusBadge = new TextView(this);
        int remSec = ParentalStore.getRemainingSeconds(this);
        if (ParentalStore.isEnabled(this)) {
            statusBadge.setText("ACTIVE · " + ParentalStore.formatRemainingCompact(remSec) + " left");
            statusBadge.setTextColor(remSec > 0 ? 0xFF34D399 : 0xFFF87171);
        } else {
            statusBadge.setText("OFF");
            statusBadge.setTextColor(0xFF94A3B8);
        }
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        statusBadge.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(statusBadge);
        col.addView(header);

        TextView subtitle = new TextView(this);
        subtitle.setText("100% offline · Pick apps, set shared screen time, and lock with a Parent PIN.");
        subtitle.setTextColor(0xFF94A3B8);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(18);
        col.addView(subtitle, subLp);

        // Permission check banner if missing
        boolean hasOverlay = Settings.canDrawOverlays(this);
        boolean hasAccess = ParentalGuardService.isServiceEnabled(this);
        if (!hasOverlay) {
            col.addView(makeWarningBtn("Grant 'Display over other apps' permission (required)", v -> {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            }));
        }
        if (!hasAccess) {
            col.addView(makeWarningBtn("Enable 'Parental Control Guard' in Accessibility Settings (required)", v -> {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }));
        }

        // Row 1: Parental Mode toggle
        Button modeBtn = makeRowButton(
                "1. Parental Mode",
                draftEnabled ? "ON (Enforced)" : "OFF (Disabled)",
                v -> {
                    draftEnabled = !draftEnabled;
                    showSettingsScreen();
                }
        );
        col.addView(modeBtn);

        // Row 2: Protected Apps
        col.addView(makeRowButton(
                "2. Protected Apps",
                draftApps.isEmpty() ? "None selected — press OK to pick apps" : draftApps.size() + " apps selected",
                v -> showAppPickerScreen()
        ));

        // Row 3: Total Shared Time
        col.addView(makeRowButton(
                "3. Total Screen Time (Shared)",
                ParentalStore.formatMinutesLabel(draftMinutes) + "  (Press OK to cycle)",
                v -> {
                    draftMinutes = nextPreset(draftMinutes);
                    showSettingsScreen();
                }
        ));

        // Quick Add Time row when active
        if (ParentalStore.isEnabled(this)) {
            LinearLayout quickRow = new LinearLayout(this);
            quickRow.setOrientation(LinearLayout.HORIZONTAL);
            quickRow.setGravity(Gravity.START);
            LinearLayout.LayoutParams qrlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            qrlp.bottomMargin = dp(10);

            int[] adds = {15, 30, 60};
            for (int m : adds) {
                Button qb = makeSmallButton("+ " + ParentalStore.formatMinutesLabel(m), v -> {
                    ParentalStore.addTimeMinutes(this, m);
                    Toast.makeText(this, "Added " + ParentalStore.formatMinutesLabel(m), Toast.LENGTH_SHORT).show();
                    showSettingsScreen();
                });
                LinearLayout.LayoutParams qblp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp(42));
                qblp.rightMargin = dp(10);
                quickRow.addView(qb, qblp);
            }
            col.addView(quickRow, qrlp);
        }

        // Row 4: Parent PIN
        String pinStatus = draftPin.length() >= 4
                ? "Set (" + draftPin.length() + " digits) — press OK to change"
                : "Not set — press OK to create PIN";
        col.addView(makeRowButton(
                "4. Parent PIN",
                pinStatus,
                v -> showSetPinScreen()
        ));

        // Advanced Toggle
        col.addView(makeRowButton(
                "Advanced Options",
                showAdvanced ? "Hide ▴" : "Timeout action, PIN length, Settings lock ▾",
                v -> {
                    showAdvanced = !showAdvanced;
                    showSettingsScreen();
                }
        ));

        if (showAdvanced) {
            col.addView(makeRowButton(
                    "   On Time Up",
                    draftAction == ParentalStore.ACTION_TURN_OFF_TV
                            ? "Turn off TV (Lock Screen)"
                            : "Return to Home screen",
                    v -> {
                        draftAction = draftAction == ParentalStore.ACTION_TURN_OFF_TV
                                ? ParentalStore.ACTION_GO_HOME
                                : ParentalStore.ACTION_TURN_OFF_TV;
                        showSettingsScreen();
                    }
            ));
            col.addView(makeRowButton(
                    "   PIN Length",
                    draftPinLength + " digits",
                    v -> {
                        draftPinLength = (draftPinLength == 4) ? 6 : 4;
                        if (draftPin.length() != draftPinLength) {
                            draftPin = "";
                        }
                        showSettingsScreen();
                    }
            ));
            col.addView(makeRowButton(
                    "   Lock Android Settings",
                    draftLockSettings ? "ON (Kids cannot disable guard)" : "OFF",
                    v -> {
                        draftLockSettings = !draftLockSettings;
                        showSettingsScreen();
                    }
            ));
        }

        // Save & Apply + Close row
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(14);

        Button saveBtn = makePrimaryButton(
                draftEnabled ? "Save & Start (" + ParentalStore.formatMinutesLabel(draftMinutes) + ")" : "Save Settings",
                v -> saveAndApply()
        );
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(52));
        sblp.rightMargin = dp(14);
        footer.addView(saveBtn, sblp);

        Button closeBtn = makeSmallButton("Close", v -> finish());
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(52));
        footer.addView(closeBtn, cblp);

        col.addView(footer, flp);
        scroll.addView(col);
        root.addView(scroll);

        modeBtn.post(modeBtn::requestFocus);
    }

    private void saveAndApply() {
        if (draftEnabled) {
            if (draftApps.isEmpty()) {
                Toast.makeText(this, "Pick at least 1 app first", Toast.LENGTH_SHORT).show();
                return;
            }
            if (draftPin.length() != draftPinLength) {
                Toast.makeText(this, "Set a " + draftPinLength + "-digit Parent PIN first", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        ParentalStore.setProtectedPackages(this, draftApps);
        ParentalStore.setAllocatedMinutes(this, draftMinutes);
        ParentalStore.setPinLength(this, draftPinLength);
        ParentalStore.setPin(this, draftPin);
        ParentalStore.setTimeoutAction(this, draftAction);
        ParentalStore.setLockSettings(this, draftLockSettings);
        ParentalStore.setEnabled(this, draftEnabled);
        if (draftEnabled) {
            ParentalStore.resetRemainingToAllocated(this);
        }

        Intent refresh = new Intent(this, ParentalGuardService.class);
        refresh.setAction(ParentalGuardService.ACTION_REFRESH);
        startService(refresh);

        Toast.makeText(this,
                draftEnabled ? "Parental Control ON (" + ParentalStore.formatMinutesLabel(draftMinutes) + ")" : "Parental Control OFF",
                Toast.LENGTH_SHORT).show();
        finish();
    }

    private void showSetPinScreen() {
        root.setTag("setpin");
        root.removeAllViews();

        PinPadView pad = new PinPadView(
                this,
                "Set Parent PIN",
                "Choose a " + draftPinLength + "-digit PIN",
                draftPinLength,
                new PinPadView.Listener() {
                    @Override
                    public void onPinEntered(String pin) {
                        draftPin = pin;
                        Toast.makeText(MainActivity.this, "PIN updated (press Save to apply)", Toast.LENGTH_SHORT).show();
                        showSettingsScreen();
                    }

                    @Override
                    public void onCancel() {
                        showSettingsScreen();
                    }
                }
        );
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        root.addView(pad, lp);
        pad.focusFirstKey();
    }

    private void showAppPickerScreen() {
        root.setTag("apps");
        root.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(64), dp(32), dp(64), dp(32));

        TextView title = new TextView(this);
        title.setText("Pick Protected Apps (" + draftApps.size() + " selected)");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = dp(14);
        col.addView(title, tlp);

        Button doneTop = makePrimaryButton("Done", v -> showSettingsScreen());
        LinearLayout.LayoutParams dtlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(46));
        dtlp.bottomMargin = dp(14);
        col.addView(doneTop, dtlp);

        List<AppItem> apps = loadInstalledTvApps();
        if (apps.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No launchable apps found.");
            empty.setTextColor(0xFF94A3B8);
            col.addView(empty);
        } else {
            for (AppItem item : apps) {
                boolean checked = draftApps.contains(item.pkg);
                Button b = makeRowButton(
                        (checked ? "☑  " : "☐  ") + item.label,
                        item.pkg,
                        v -> {
                            if (draftApps.contains(item.pkg)) {
                                draftApps.remove(item.pkg);
                            } else {
                                draftApps.add(item.pkg);
                            }
                            showAppPickerScreen();
                        }
                );
                col.addView(b);
            }
        }

        scroll.addView(col);
        root.addView(scroll);
        doneTop.post(doneTop::requestFocus);
    }

    private List<AppItem> loadInstalledTvApps() {
        PackageManager pm = getPackageManager();
        Map<String, AppItem> map = new HashMap<>();
        String selfPkg = getPackageName();
        Set<String> excluded = new HashSet<>();
        excluded.add(selfPkg);
        excluded.add(LAUNCHER_PKG);
        excluded.add("com.android.settings");
        excluded.add("com.android.tv.settings");

        Intent leanback = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        Intent standard = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);

        for (Intent q : new Intent[]{leanback, standard}) {
            List<ResolveInfo> list = pm.queryIntentActivities(q, 0);
            for (ResolveInfo ri : list) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (excluded.contains(pkg) || map.containsKey(pkg)) continue;
                CharSequence labelCs = ri.loadLabel(pm);
                String label = labelCs != null ? labelCs.toString() : pkg;
                map.put(pkg, new AppItem(pkg, label));
            }
        }
        List<AppItem> out = new ArrayList<>(map.values());
        Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    private int nextPreset(int current) {
        int[] p = ParentalStore.TIME_PRESETS_MIN;
        for (int i = 0; i < p.length; i++) {
            if (p[i] == current) {
                return p[(i + 1) % p.length];
            }
        }
        return p[0];
    }

    private Button makeRowButton(String title, String value, View.OnClickListener click) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setText(title + "    ·    " + value);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setPadding(dp(18), dp(12), dp(18), dp(12));
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        styleRowButton(b, false);
        b.setOnFocusChangeListener((v, hasFocus) -> styleRowButton(b, hasFocus));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private Button makeWarningBtn(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setText("⚠  " + text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setPadding(dp(18), dp(10), dp(18), dp(10));
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        styleWarningButton(b, false);
        b.setOnFocusChangeListener((v, hasFocus) -> styleWarningButton(b, hasFocus));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private Button makePrimaryButton(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(dp(24), dp(10), dp(24), dp(10));
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        stylePrimaryButton(b, false);
        b.setOnFocusChangeListener((v, hasFocus) -> stylePrimaryButton(b, hasFocus));
        b.setOnClickListener(click);
        return b;
    }

    private Button makeSmallButton(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setPadding(dp(18), dp(8), dp(18), dp(8));
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        styleRowButton(b, false);
        b.setOnFocusChangeListener((v, hasFocus) -> styleRowButton(b, hasFocus));
        b.setOnClickListener(click);
        return b;
    }

    private void styleRowButton(Button b, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(10));
        d.setColor(focused ? 0xFF1E3A5F : 0xFF111827);
        d.setStroke(dp(focused ? 2 : 1), focused ? 0xFF38BDF8 : 0x33FFFFFF);
        b.setBackground(d);
        b.setTextColor(Color.WHITE);
    }

    private void styleWarningButton(Button b, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(10));
        d.setColor(focused ? 0xFF92400E : 0xFF451A03);
        d.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : 0xFFF59E0B);
        b.setBackground(d);
        b.setTextColor(Color.WHITE);
    }

    private void stylePrimaryButton(Button b, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(10));
        d.setColor(focused ? 0xFF7DD3FC : 0xFF38BDF8);
        d.setStroke(dp(focused ? 2 : 0), Color.WHITE);
        b.setBackground(d);
        b.setTextColor(0xFF0B1120);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static final class AppItem {
        final String pkg;
        final String label;

        AppItem(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }
}
