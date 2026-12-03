package com.gathin.parentalcontrol;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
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
 * Translucent neutral-gray floating-card TV setup & Parent Control panel over the Home screen.
 * Features a pill toggle switch for Parental Mode and a compact vertical app picker inside the same card.
 */
public final class MainActivity extends Activity {

    static final String EXTRA_PRE_UNLOCKED = "pre_unlocked";
    private static final String LAUNCHER_PKG = "com.gathin.tvhome";
    private static final int MAX_MINUTES = 8 * 60;

    private FrameLayout root;
    private boolean unlocked = false;

    private boolean draftEnabled;
    private Set<String> draftApps;
    private int draftMinutes;
    private int draftPinLength;
    private String draftPin;
    private int draftAction;
    private boolean draftLockSettings;
    private boolean showAdvanced = false;

    private TextView statusBadge;
    private LinearLayout modeToggleRow;
    private FrameLayout toggleTrack;
    private View toggleKnob;
    private TextView modeStateText;
    private Button appsBtn;
    private Button pinBtn;
    private TextView timeValueView;
    private Button add15Btn;
    private Button add60Btn;
    private Button resetTimeBtn;
    private Button advToggleBtn;
    private LinearLayout advContainer;
    private Button advActionBtn;
    private Button advPinLenBtn;
    private Button advLockSettingsBtn;
    private Button closeBtn;
    private Button saveBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        root = new FrameLayout(this);
        root.setBackgroundColor(0x78000000);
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
        if (unlocked && "settings".equals(root.getTag())) {
            refreshStatusAndLabels();
        }
    }

    @Override
    public void onBackPressed() {
        Object tag = root.getTag();
        if ("apps".equals(tag) || "setpin".equals(tag)) {
            showSettingsScreen();
            return;
        }
        super.onBackPressed();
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
                "Enter Parent PIN",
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
        scroll.setVerticalScrollBarEnabled(false);

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setPadding(dp(40), dp(24), dp(40), dp(24));

        LinearLayout card = makeFloatingCard();

        // Header with Shield + Title + Pill Toggle
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(16);

        TextView title = new TextView(this);
        title.setText("🛡  Parental Control");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        statusBadge = new TextView(this);
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusBadge.setTypeface(Typeface.DEFAULT_BOLD);
        statusBadge.setPadding(dp(12), dp(5), dp(12), dp(5));
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sblp.rightMargin = dp(12);
        header.addView(statusBadge, sblp);

        // Real Pill Toggle Switch
        modeToggleRow = buildPillToggle();
        modeToggleRow.setId(View.generateViewId());
        header.addView(modeToggleRow);
        card.addView(header, hlp);

        // Permission banners if missing
        if (!Settings.canDrawOverlays(this)) {
            card.addView(makeAlertPill("⚠  Grant 'Display over other apps' permission", v -> openOverlaySettings()));
        }
        if (!ParentalGuardService.isServiceEnabled(this)) {
            card.addView(makeAlertPill("⚠  Enable 'Parental Control Guard' in Accessibility", v -> openAccessibilitySettings()));
        }

        // Control row: Protected Apps + Parent PIN
        LinearLayout topControls = new LinearLayout(this);
        topControls.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tclp.bottomMargin = dp(16);

        appsBtn = makeCardButton("", v -> showAppPickerScreen());
        appsBtn.setId(View.generateViewId());
        LinearLayout.LayoutParams aclp = new LinearLayout.LayoutParams(0, dp(56), 1.2f);
        aclp.rightMargin = dp(12);
        topControls.addView(appsBtn, aclp);

        pinBtn = makeCardButton("", v -> showSetPinScreen());
        pinBtn.setId(View.generateViewId());
        LinearLayout.LayoutParams pclp = new LinearLayout.LayoutParams(0, dp(56), 1f);
        topControls.addView(pinBtn, pclp);
        card.addView(topControls, tclp);

        // Screen time row: [00h 00m] [+ 15 min] [+ 1 hr] [Reset]
        TextView timeLabel = new TextView(this);
        timeLabel.setText("SCREEN TIME");
        timeLabel.setTextColor(0xFFA1A1AA);
        timeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        timeLabel.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tllp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tllp.bottomMargin = dp(8);
        card.addView(timeLabel, tllp);

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trlp.bottomMargin = dp(14);

        timeValueView = new TextView(this);
        timeValueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        timeValueView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        timeValueView.setGravity(Gravity.CENTER);
        timeValueView.setPadding(dp(18), dp(8), dp(18), dp(8));
        LinearLayout.LayoutParams tvlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(44));
        tvlp.rightMargin = dp(12);
        timeRow.addView(timeValueView, tvlp);

        add15Btn = makeSmallChip("+ 15 min", v -> {
            draftMinutes = Math.min(MAX_MINUTES, draftMinutes + 15);
            refreshStatusAndLabels();
        });
        add15Btn.setId(View.generateViewId());
        LinearLayout.LayoutParams a15lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(44));
        a15lp.rightMargin = dp(10);
        timeRow.addView(add15Btn, a15lp);

        add60Btn = makeSmallChip("+ 1 hr", v -> {
            draftMinutes = Math.min(MAX_MINUTES, draftMinutes + 60);
            refreshStatusAndLabels();
        });
        add60Btn.setId(View.generateViewId());
        LinearLayout.LayoutParams a60lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(44));
        a60lp.rightMargin = dp(10);
        timeRow.addView(add60Btn, a60lp);

        resetTimeBtn = makeSmallChip("Reset", v -> {
            draftMinutes = 0;
            refreshStatusAndLabels();
        });
        resetTimeBtn.setId(View.generateViewId());
        timeRow.addView(resetTimeBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)));
        card.addView(timeRow, trlp);

        // Collapsible Advanced
        advToggleBtn = makeSmallChip("", v -> {
            showAdvanced = !showAdvanced;
            advContainer.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
            refreshStatusAndLabels();
        });
        advToggleBtn.setId(View.generateViewId());
        LinearLayout.LayoutParams atlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(38));
        atlp.bottomMargin = dp(10);
        card.addView(advToggleBtn, atlp);

        advContainer = new LinearLayout(this);
        advContainer.setOrientation(LinearLayout.HORIZONTAL);
        advContainer.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams aclp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        aclp2.bottomMargin = dp(14);

        advActionBtn = makeCardButton("", v -> {
            draftAction = draftAction == ParentalStore.ACTION_TURN_OFF_TV
                    ? ParentalStore.ACTION_GO_HOME
                    : ParentalStore.ACTION_TURN_OFF_TV;
            refreshStatusAndLabels();
        });
        advActionBtn.setId(View.generateViewId());
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, dp(48), 1f);
        a1.rightMargin = dp(8);
        advContainer.addView(advActionBtn, a1);

        advPinLenBtn = makeCardButton("", v -> {
            draftPinLength = (draftPinLength == 4) ? 6 : 4;
            if (draftPin.length() != draftPinLength) draftPin = "";
            refreshStatusAndLabels();
        });
        advPinLenBtn.setId(View.generateViewId());
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, dp(48), 0.8f);
        a2.rightMargin = dp(8);
        advContainer.addView(advPinLenBtn, a2);

        advLockSettingsBtn = makeCardButton("", v -> {
            draftLockSettings = !draftLockSettings;
            refreshStatusAndLabels();
        });
        advLockSettingsBtn.setId(View.generateViewId());
        advContainer.addView(advLockSettingsBtn, new LinearLayout.LayoutParams(0, dp(48), 1f));
        card.addView(advContainer, aclp2);

        // Footer Save + Close
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);

        closeBtn = makeSmallChip("Close", v -> finish());
        closeBtn.setId(View.generateViewId());
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(dp(110), dp(46));
        cblp.rightMargin = dp(12);
        footer.addView(closeBtn, cblp);

        saveBtn = makePrimaryButton("", v -> saveAndApply());
        saveBtn.setId(View.generateViewId());
        footer.addView(saveBtn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(46)));
        card.addView(footer);

        // Deterministic D-pad navigation
        modeToggleRow.setNextFocusDownId(pinBtn.getId());
        appsBtn.setNextFocusUpId(modeToggleRow.getId());
        pinBtn.setNextFocusUpId(modeToggleRow.getId());
        appsBtn.setNextFocusDownId(add15Btn.getId());
        pinBtn.setNextFocusDownId(add60Btn.getId());

        add15Btn.setNextFocusUpId(appsBtn.getId());
        add60Btn.setNextFocusUpId(appsBtn.getId());
        resetTimeBtn.setNextFocusUpId(pinBtn.getId());
        add15Btn.setNextFocusDownId(advToggleBtn.getId());
        add60Btn.setNextFocusDownId(advToggleBtn.getId());
        resetTimeBtn.setNextFocusDownId(advToggleBtn.getId());

        advToggleBtn.setNextFocusUpId(add15Btn.getId());
        advActionBtn.setNextFocusUpId(advToggleBtn.getId());
        advPinLenBtn.setNextFocusUpId(advToggleBtn.getId());
        advLockSettingsBtn.setNextFocusUpId(advToggleBtn.getId());
        advActionBtn.setNextFocusDownId(closeBtn.getId());
        advPinLenBtn.setNextFocusDownId(closeBtn.getId());
        advLockSettingsBtn.setNextFocusDownId(saveBtn.getId());

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(dp(740), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        wrapper.addView(card, cardLp);
        scroll.addView(wrapper);
        root.addView(scroll);

        refreshStatusAndLabels();
        modeToggleRow.post(modeToggleRow::requestFocus);
    }

    private LinearLayout buildPillToggle() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(8), dp(14), dp(8));
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setClickable(true);

        modeStateText = new TextView(this);
        modeStateText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        modeStateText.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ml.rightMargin = dp(10);
        row.addView(modeStateText, ml);

        toggleTrack = new FrameLayout(this);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(dp(48), dp(26));
        row.addView(toggleTrack, trLp);

        toggleKnob = new View(this);
        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(dp(20), dp(20));
        klp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        klp.leftMargin = dp(3);
        toggleTrack.addView(toggleKnob, klp);

        row.setOnFocusChangeListener((v, hasFocus) -> refreshStatusAndLabels());
        row.setOnClickListener(v -> {
            draftEnabled = !draftEnabled;
            refreshStatusAndLabels();
        });
        return row;
    }

    private void stylePillToggle(boolean focused, boolean on) {
        GradientDrawable rowBg = new GradientDrawable();
        rowBg.setCornerRadius(dp(18));
        rowBg.setColor(focused ? 0xFF3F3F46 : 0xFF27272A);
        rowBg.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : 0x33FFFFFF);
        modeToggleRow.setBackground(rowBg);

        modeStateText.setText(on ? "ON" : "OFF");
        modeStateText.setTextColor(on ? 0xFF4ADE80 : 0xFFA1A1AA);

        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(13));
        trackBg.setColor(on ? 0xFF22C55E : 0xFF52525B);
        toggleTrack.setBackground(trackBg);

        GradientDrawable knobBg = new GradientDrawable();
        knobBg.setShape(GradientDrawable.OVAL);
        knobBg.setColor(Color.WHITE);
        toggleKnob.setBackground(knobBg);

        FrameLayout.LayoutParams klp = (FrameLayout.LayoutParams) toggleKnob.getLayoutParams();
        klp.gravity = Gravity.CENTER_VERTICAL | (on ? Gravity.END : Gravity.START);
        klp.leftMargin = on ? 0 : dp(3);
        klp.rightMargin = on ? dp(3) : 0;
        toggleKnob.setLayoutParams(klp);
    }

    private void refreshStatusAndLabels() {
        int remSec = ParentalStore.getRemainingSeconds(this);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(14));
        if (ParentalStore.isEnabled(this)) {
            statusBadge.setText(ParentalStore.formatRemainingCompact(remSec) + " left");
            statusBadge.setTextColor(remSec > 0 ? 0xFF4ADE80 : 0xFFF87171);
            badgeBg.setColor(remSec > 0 ? 0x2222C55E : 0x22EF4444);
        } else {
            statusBadge.setText("Inactive");
            statusBadge.setTextColor(0xFFA1A1AA);
            badgeBg.setColor(0x22A1A1AA);
        }
        statusBadge.setBackground(badgeBg);

        stylePillToggle(modeToggleRow.hasFocus(), draftEnabled);

        appsBtn.setText("Protected Apps\n" + (draftApps.isEmpty() ? "Tap to pick" : draftApps.size() + " selected"));
        styleCardButton(appsBtn, appsBtn.hasFocus(), !draftApps.isEmpty());

        String pinTxt = draftPin.length() >= 4 ? "Set (" + draftPin.length() + " digits)" : "Not set";
        pinBtn.setText("Parent PIN\n" + pinTxt);
        styleCardButton(pinBtn, pinBtn.hasFocus(), draftPin.length() >= 4);

        timeValueView.setText(ParentalStore.formatMinutesLabel(draftMinutes));
        GradientDrawable tvBg = new GradientDrawable();
        tvBg.setCornerRadius(dp(12));
        tvBg.setColor(0xFF27272A);
        tvBg.setStroke(dp(1), draftMinutes > 0 ? 0xFFF59E0B : 0x33FFFFFF);
        timeValueView.setBackground(tvBg);
        timeValueView.setTextColor(draftMinutes > 0 ? 0xFFFBBF24 : 0xFFA1A1AA);

        styleSmallChip(add15Btn, add15Btn.hasFocus());
        styleSmallChip(add60Btn, add60Btn.hasFocus());
        styleSmallChip(resetTimeBtn, resetTimeBtn.hasFocus());

        advToggleBtn.setText(showAdvanced ? "Hide Advanced ▴" : "Advanced Options ▾");
        styleSmallChip(advToggleBtn, advToggleBtn.hasFocus());

        advActionBtn.setText("On Time Up: " + (draftAction == ParentalStore.ACTION_TURN_OFF_TV ? "Turn off TV" : "Go Home"));
        styleCardButton(advActionBtn, advActionBtn.hasFocus(), draftAction == ParentalStore.ACTION_TURN_OFF_TV);

        advPinLenBtn.setText("PIN: " + draftPinLength + " digits");
        styleCardButton(advPinLenBtn, advPinLenBtn.hasFocus(), draftPinLength == 6);

        advLockSettingsBtn.setText("Lock Settings: " + (draftLockSettings ? "ON" : "OFF"));
        styleCardButton(advLockSettingsBtn, advLockSettingsBtn.hasFocus(), draftLockSettings);

        styleSmallChip(closeBtn, closeBtn.hasFocus());
        saveBtn.setText(draftEnabled
                ? "Save & Start (" + ParentalStore.formatMinutesLabel(draftMinutes) + ")"
                : "Save Settings");
        stylePrimary(saveBtn, saveBtn.hasFocus());
    }

    private void openOverlaySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            Toast.makeText(this, "Grant via ADB: appops set " + getPackageName() + " SYSTEM_ALERT_WINDOW allow", Toast.LENGTH_LONG).show();
        }
    }

    private void openAccessibilitySettings() {
        Intent[] candidates = new Intent[]{
                new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                new Intent().setComponent(new ComponentName("com.android.tv.settings", "com.android.tv.settings.system.AccessibilityActivity")),
                new Intent(Settings.ACTION_SETTINGS)
        };
        for (Intent i : candidates) {
            try {
                if (i.resolveActivity(getPackageManager()) != null) {
                    startActivity(i);
                    return;
                }
            } catch (ActivityNotFoundException ignored) {}
        }
        Toast.makeText(this, "Open TV Settings → Device Preferences → Accessibility → Parental Control Guard", Toast.LENGTH_LONG).show();
    }

    private void saveAndApply() {
        if (draftEnabled) {
            if (draftApps.isEmpty()) {
                Toast.makeText(this, "Pick at least 1 protected app first", Toast.LENGTH_SHORT).show();
                return;
            }
            if (draftMinutes <= 0) {
                Toast.makeText(this, "Add screen time (+ 15 min / + 1 hr) first", Toast.LENGTH_SHORT).show();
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
                        Toast.makeText(MainActivity.this, "PIN set (press Save to apply)", Toast.LENGTH_SHORT).show();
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

    /**
     * Compact vertical app list inside the exact same 740dp floating card size.
     */
    private void showAppPickerScreen() {
        root.setTag("apps");
        root.removeAllViews();

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setPadding(dp(40), dp(24), dp(40), dp(24));

        LinearLayout card = makeFloatingCard();

        TextView title = new TextView(this);
        title.setText("Pick Protected Apps (" + draftApps.size() + " selected)");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = dp(12);
        card.addView(title, tlp);

        ScrollView listScroll = new ScrollView(this);
        listScroll.setVerticalScrollBarEnabled(true);
        LinearLayout listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);

        List<AppItem> apps = loadInstalledTvApps();
        View firstRow = null;
        for (int i = 0; i < apps.size(); i++) {
            View row = makeAppRow(apps.get(i), title);
            if (i == 0) firstRow = row;
            listCol.addView(row);
        }
        listScroll.addView(listCol);
        LinearLayout.LayoutParams lslp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(310));
        card.addView(listScroll, lslp);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(14);

        Button doneBtn = makePrimaryButton("Done", v -> showSettingsScreen());
        footer.addView(doneBtn, new LinearLayout.LayoutParams(dp(130), dp(44)));
        card.addView(footer, flp);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                dp(740), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        wrapper.addView(card, cardLp);
        root.addView(wrapper);

        View target = firstRow != null ? firstRow : doneBtn;
        target.post(target::requestFocus);
    }

    private View makeAppRow(AppItem item, TextView headerTitle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(8), dp(14), dp(8));
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setClickable(true);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        rlp.bottomMargin = dp(8);
        row.setLayoutParams(rlp);

        ImageView iconView = new ImageView(this);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (item.icon != null) {
            iconView.setImageDrawable(item.icon);
        }
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(48), dp(34));
        ilp.rightMargin = dp(14);
        row.addView(iconView, ilp);

        TextView nameTv = new TextView(this);
        nameTv.setText(item.label);
        nameTv.setTextColor(Color.WHITE);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        nameTv.setTypeface(Typeface.DEFAULT_BOLD);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(nameTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView statePill = new TextView(this);
        statePill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statePill.setTypeface(Typeface.DEFAULT_BOLD);
        statePill.setPadding(dp(12), dp(4), dp(12), dp(4));
        row.addView(statePill);

        Runnable updateRow = () -> {
            boolean selected = draftApps.contains(item.pkg);
            styleAppTile(row, row.hasFocus(), selected);
            GradientDrawable pbg = new GradientDrawable();
            pbg.setCornerRadius(dp(10));
            if (selected) {
                statePill.setText("🛡 Protected");
                statePill.setTextColor(0xFF4ADE80);
                pbg.setColor(0x2222C55E);
            } else {
                statePill.setText("Off");
                statePill.setTextColor(0xFFA1A1AA);
                pbg.setColor(0x22A1A1AA);
            }
            statePill.setBackground(pbg);
        };
        updateRow.run();

        row.setOnFocusChangeListener((v, hasFocus) -> updateRow.run());
        row.setOnClickListener(v -> {
            if (draftApps.contains(item.pkg)) {
                draftApps.remove(item.pkg);
            } else {
                draftApps.add(item.pkg);
            }
            headerTitle.setText("Pick Protected Apps (" + draftApps.size() + " selected)");
            updateRow.run();
        });
        return row;
    }

    private LinearLayout makeFloatingCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(28), dp(22), dp(28), dp(22));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(0xDD18181B);
        cardBg.setCornerRadius(dp(22));
        cardBg.setStroke(dp(1), 0x33FFFFFF);
        card.setBackground(cardBg);
        return card;
    }

    private List<AppItem> loadInstalledTvApps() {
        PackageManager pm = getPackageManager();
        Map<String, AppItem> map = new HashMap<>();
        Set<String> excluded = new HashSet<>();
        excluded.add(getPackageName());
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
                Drawable banner = null;
                try {
                    banner = ri.activityInfo.loadBanner(pm);
                } catch (Exception ignored) {}
                Drawable icon = banner != null ? banner : ri.loadIcon(pm);
                map.put(pkg, new AppItem(pkg, label, icon));
            }
        }
        List<AppItem> out = new ArrayList<>(map.values());
        Collections.sort(out, (a, b) -> {
            boolean aSel = draftApps.contains(a.pkg);
            boolean bSel = draftApps.contains(b.pkg);
            if (aSel != bSel) return aSel ? -1 : 1;
            return a.label.compareToIgnoreCase(b.label);
        });
        return out;
    }

    private Button makeCardButton(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        styleCardButton(b, false, false);
        b.setOnFocusChangeListener((v, hasFocus) -> refreshStatusAndLabels());
        b.setOnClickListener(click);
        return b;
    }

    private Button makeAlertPill(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        styleAlertPill(b, false);
        b.setOnFocusChangeListener((v, hasFocus) -> styleAlertPill(b, hasFocus));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        b.setLayoutParams(lp);
        return b;
    }

    private Button makeSmallChip(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        styleSmallChip(b, false);
        b.setOnFocusChangeListener((v, hasFocus) -> styleSmallChip(b, hasFocus));
        b.setOnClickListener(click);
        return b;
    }

    private Button makePrimaryButton(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(dp(22), 0, dp(22), 0);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        stylePrimary(b, false);
        b.setOnFocusChangeListener((v, hasFocus) -> stylePrimary(b, hasFocus));
        b.setOnClickListener(click);
        return b;
    }

    private void styleCardButton(Button b, boolean focused, boolean active) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(14));
        d.setColor(focused ? 0xFF3F3F46 : (active ? 0x33F59E0B : 0xFF27272A));
        d.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : (active ? 0xFFF59E0B : 0x33FFFFFF));
        b.setBackground(d);
        b.setTextColor(Color.WHITE);
    }

    private void styleAppTile(View row, boolean focused, boolean selected) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(12));
        d.setColor(focused ? 0xFF3F3F46 : (selected ? 0x2222C55E : 0xFF27272A));
        d.setStroke(dp(focused ? 2 : 1),
                focused ? Color.WHITE : (selected ? 0xFF22C55E : 0x22FFFFFF));
        row.setBackground(d);
    }

    private void styleAlertPill(Button b, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(12));
        d.setColor(focused ? 0xFF92400E : 0xCC451A03);
        d.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : 0xFFF59E0B);
        b.setBackground(d);
        b.setTextColor(Color.WHITE);
    }

    private void styleSmallChip(Button b, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(12));
        d.setColor(focused ? 0xFFF59E0B : 0xFF27272A);
        d.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : 0x33FFFFFF);
        b.setBackground(d);
        b.setTextColor(focused ? 0xFF18181B : Color.WHITE);
    }

    private void stylePrimary(Button b, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(12));
        d.setColor(focused ? 0xFFFCD34D : 0xFFF59E0B);
        d.setStroke(dp(focused ? 2 : 0), Color.WHITE);
        b.setBackground(d);
        b.setTextColor(0xFF18181B);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static final class AppItem {
        final String pkg;
        final String label;
        final Drawable icon;

        AppItem(String pkg, String label, Drawable icon) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
        }
    }
}
