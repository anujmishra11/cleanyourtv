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
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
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
 * Translucent floating-card TV setup & Parent Control panel over the Home screen.
 * Preserves D-pad focus on in-place edits and renders visual app icon cards without package paths.
 */
public final class MainActivity extends Activity {

    static final String EXTRA_PRE_UNLOCKED = "pre_unlocked";
    private static final String LAUNCHER_PKG = "com.gathin.tvhome";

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
    private Button modeChip;
    private Button appsBtn;
    private Button pinBtn;
    private Button advToggleBtn;
    private LinearLayout advContainer;
    private Button advActionBtn;
    private Button advPinLenBtn;
    private Button advLockSettingsBtn;
    private Button saveBtn;
    private final List<Button> timeChips = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        root = new FrameLayout(this);
        root.setBackgroundColor(0x8A040812);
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
        timeChips.clear();

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setPadding(dp(40), dp(26), dp(40), dp(26));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(28), dp(22), dp(28), dp(22));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(0xE00F172A);
        cardBg.setCornerRadius(dp(22));
        cardBg.setStroke(dp(1), 0x44F59E0B);
        card.setBackground(cardBg);

        // Header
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
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusBadge.setTypeface(Typeface.DEFAULT_BOLD);
        statusBadge.setPadding(dp(14), dp(6), dp(14), dp(6));
        header.addView(statusBadge);
        card.addView(header, hlp);

        // Permission banners if missing
        if (!Settings.canDrawOverlays(this)) {
            card.addView(makeAlertPill("⚠  Grant 'Display over other apps' permission", v -> openOverlaySettings()));
        }
        if (!ParentalGuardService.isServiceEnabled(this)) {
            card.addView(makeAlertPill("⚠  Enable 'Parental Control Guard' in Accessibility", v -> openAccessibilitySettings()));
        }

        // Top control row: Mode + Apps + PIN
        LinearLayout topControls = new LinearLayout(this);
        topControls.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tclp.bottomMargin = dp(16);

        modeChip = makeCardButton("", v -> {
            draftEnabled = !draftEnabled;
            refreshStatusAndLabels();
        });
        LinearLayout.LayoutParams mclp = new LinearLayout.LayoutParams(0, dp(58), 1f);
        mclp.rightMargin = dp(10);
        topControls.addView(modeChip, mclp);

        appsBtn = makeCardButton("", v -> showAppPickerScreen());
        LinearLayout.LayoutParams aclp = new LinearLayout.LayoutParams(0, dp(58), 1.2f);
        aclp.rightMargin = dp(10);
        topControls.addView(appsBtn, aclp);

        pinBtn = makeCardButton("", v -> showSetPinScreen());
        LinearLayout.LayoutParams pclp = new LinearLayout.LayoutParams(0, dp(58), 1f);
        topControls.addView(pinBtn, pclp);
        card.addView(topControls, tclp);

        // Screen time chip bar
        TextView timeLabel = new TextView(this);
        timeLabel.setText("SCREEN TIME");
        timeLabel.setTextColor(0xFF94A3B8);
        timeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        timeLabel.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tllp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tllp.bottomMargin = dp(8);
        card.addView(timeLabel, tllp);

        HorizontalScrollView hScroll = new HorizontalScrollView(this);
        hScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int min : ParentalStore.TIME_PRESETS_MIN) {
            Button chip = makeTimeChip(min);
            timeChips.add(chip);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(42));
            clp.rightMargin = dp(8);
            chipRow.addView(chip, clp);
        }
        hScroll.addView(chipRow);
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hslp.bottomMargin = dp(14);
        card.addView(hScroll, hslp);

        // Quick Add row when active
        if (ParentalStore.isEnabled(this)) {
            LinearLayout quickRow = new LinearLayout(this);
            quickRow.setOrientation(LinearLayout.HORIZONTAL);
            quickRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView qLbl = new TextView(this);
            qLbl.setText("Quick add:");
            qLbl.setTextColor(0xFF94A3B8);
            qLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            LinearLayout.LayoutParams qllp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            qllp.rightMargin = dp(10);
            quickRow.addView(qLbl, qllp);

            for (int addM : new int[]{15, 30, 60}) {
                Button qb = makeSmallChip("+ " + ParentalStore.formatMinutesLabel(addM), v -> {
                    ParentalStore.addTimeMinutes(this, addM);
                    Toast.makeText(this, "Added " + ParentalStore.formatMinutesLabel(addM), Toast.LENGTH_SHORT).show();
                    refreshStatusAndLabels();
                });
                LinearLayout.LayoutParams qblp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp(38));
                qblp.rightMargin = dp(8);
                quickRow.addView(qb, qblp);
            }
            LinearLayout.LayoutParams qrlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            qrlp.bottomMargin = dp(14);
            card.addView(quickRow, qrlp);
        }

        // Collapsible Advanced
        advToggleBtn = makeSmallChip("", v -> {
            showAdvanced = !showAdvanced;
            advContainer.setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
            refreshStatusAndLabels();
        });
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
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, dp(48), 1f);
        a1.rightMargin = dp(8);
        advContainer.addView(advActionBtn, a1);

        advPinLenBtn = makeCardButton("", v -> {
            draftPinLength = (draftPinLength == 4) ? 6 : 4;
            if (draftPin.length() != draftPinLength) draftPin = "";
            refreshStatusAndLabels();
        });
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, dp(48), 0.8f);
        a2.rightMargin = dp(8);
        advContainer.addView(advPinLenBtn, a2);

        advLockSettingsBtn = makeCardButton("", v -> {
            draftLockSettings = !draftLockSettings;
            refreshStatusAndLabels();
        });
        advContainer.addView(advLockSettingsBtn, new LinearLayout.LayoutParams(0, dp(48), 1f));
        card.addView(advContainer, aclp2);

        // Footer Save + Close
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);

        Button closeBtn = makeSmallChip("Close", v -> finish());
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(dp(110), dp(46));
        cblp.rightMargin = dp(12);
        footer.addView(closeBtn, cblp);

        saveBtn = makePrimaryButton("", v -> saveAndApply());
        footer.addView(saveBtn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(46)));
        card.addView(footer);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(dp(780), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        wrapper.addView(card, cardLp);
        scroll.addView(wrapper);
        root.addView(scroll);

        refreshStatusAndLabels();
        modeChip.post(modeChip::requestFocus);
    }

    private void refreshStatusAndLabels() {
        int remSec = ParentalStore.getRemainingSeconds(this);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(14));
        if (ParentalStore.isEnabled(this)) {
            statusBadge.setText("ACTIVE · " + ParentalStore.formatRemainingCompact(remSec) + " left");
            statusBadge.setTextColor(remSec > 0 ? 0xFF34D399 : 0xFFF87171);
            badgeBg.setColor(remSec > 0 ? 0x2234D399 : 0x22F87171);
        } else {
            statusBadge.setText("OFF");
            statusBadge.setTextColor(0xFF94A3B8);
            badgeBg.setColor(0x2294A3B8);
        }
        statusBadge.setBackground(badgeBg);

        modeChip.setText("Parental Mode\n" + (draftEnabled ? "ON" : "OFF"));
        styleCardButton(modeChip, modeChip.hasFocus(), draftEnabled);

        appsBtn.setText("Protected Apps\n" + (draftApps.isEmpty() ? "Tap to pick" : draftApps.size() + " selected"));
        styleCardButton(appsBtn, appsBtn.hasFocus(), !draftApps.isEmpty());

        String pinTxt = draftPin.length() >= 4 ? "Set (" + draftPin.length() + " digits)" : "Not set";
        pinBtn.setText("Parent PIN\n" + pinTxt);
        styleCardButton(pinBtn, pinBtn.hasFocus(), draftPin.length() >= 4);

        for (int i = 0; i < timeChips.size(); i++) {
            Button chip = timeChips.get(i);
            int min = ParentalStore.TIME_PRESETS_MIN[i];
            styleTimeChip(chip, chip.hasFocus(), min == draftMinutes);
        }

        advToggleBtn.setText(showAdvanced ? "Hide Advanced ▴" : "Advanced Options ▾");
        styleSmallChip(advToggleBtn, advToggleBtn.hasFocus());

        advActionBtn.setText("On Time Up: " + (draftAction == ParentalStore.ACTION_TURN_OFF_TV ? "Turn off TV" : "Go Home"));
        styleCardButton(advActionBtn, advActionBtn.hasFocus(), draftAction == ParentalStore.ACTION_TURN_OFF_TV);

        advPinLenBtn.setText("PIN: " + draftPinLength + " digits");
        styleCardButton(advPinLenBtn, advPinLenBtn.hasFocus(), draftPinLength == 6);

        advLockSettingsBtn.setText("Lock Settings: " + (draftLockSettings ? "ON" : "OFF"));
        styleCardButton(advLockSettingsBtn, advLockSettingsBtn.hasFocus(), draftLockSettings);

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

    private void showAppPickerScreen() {
        root.setTag("apps");
        root.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setPadding(dp(40), dp(26), dp(40), dp(26));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(28), dp(22), dp(28), dp(22));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(0xE00F172A);
        cardBg.setCornerRadius(dp(22));
        cardBg.setStroke(dp(1), 0x44F59E0B);
        card.setBackground(cardBg);

        TextView title = new TextView(this);
        title.setText("Pick Protected Apps (" + draftApps.size() + " selected)");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = dp(14);
        card.addView(title, tlp);

        List<AppItem> apps = loadInstalledTvApps();
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);

        View firstCard = null;
        for (int i = 0; i < apps.size(); i++) {
            AppItem item = apps.get(i);
            View tile = makeAppTileCard(item, title);
            if (i == 0) firstCard = tile;
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = dp(185);
            glp.height = dp(108);
            glp.setMargins(dp(7), dp(7), dp(7), dp(7));
            grid.addView(tile, glp);
        }
        card.addView(grid);

        // Done button at the bottom
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(16);

        Button doneBtn = makePrimaryButton("Done", v -> showSettingsScreen());
        footer.addView(doneBtn, new LinearLayout.LayoutParams(dp(140), dp(46)));
        card.addView(footer, flp);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        wrapper.addView(card, cardLp);
        scroll.addView(wrapper);
        root.addView(scroll);

        View target = firstCard != null ? firstCard : doneBtn;
        target.post(target::requestFocus);
    }

    private View makeAppTileCard(AppItem item, TextView headerTitle) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(10), dp(10), dp(10), dp(10));
        tile.setFocusable(true);
        tile.setFocusableInTouchMode(true);
        tile.setClickable(true);

        ImageView iconView = new ImageView(this);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (item.icon != null) {
            iconView.setImageDrawable(item.icon);
        }
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(84), dp(46));
        ilp.bottomMargin = dp(8);
        tile.addView(iconView, ilp);

        TextView nameTv = new TextView(this);
        nameTv.setTextColor(Color.WHITE);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        nameTv.setTypeface(Typeface.DEFAULT_BOLD);
        nameTv.setGravity(Gravity.CENTER);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(nameTv);

        Runnable updateTile = () -> {
            boolean selected = draftApps.contains(item.pkg);
            nameTv.setText((selected ? "🛡 " : "") + item.label);
            styleAppTile(tile, tile.hasFocus(), selected);
        };
        updateTile.run();

        tile.setOnFocusChangeListener((v, hasFocus) -> {
            tile.animate().scaleX(hasFocus ? 1.05f : 1.0f).scaleY(hasFocus ? 1.05f : 1.0f).setDuration(100).start();
            updateTile.run();
        });
        tile.setOnClickListener(v -> {
            if (draftApps.contains(item.pkg)) {
                draftApps.remove(item.pkg);
            } else {
                draftApps.add(item.pkg);
            }
            headerTitle.setText("Pick Protected Apps (" + draftApps.size() + " selected)");
            updateTile.run();
        });
        return tile;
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

    private Button makeTimeChip(int minutes) {
        Button b = new Button(this);
        b.setText(ParentalStore.formatMinutesLabel(minutes));
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setOnFocusChangeListener((v, hasFocus) -> styleTimeChip(b, hasFocus, minutes == draftMinutes));
        b.setOnClickListener(v -> {
            draftMinutes = minutes;
            refreshStatusAndLabels();
        });
        return b;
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
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setPadding(dp(14), 0, dp(14), 0);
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
        d.setColor(focused ? 0xFF1E3A5F : (active ? 0x33F59E0B : 0xFF1E293B));
        d.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : (active ? 0xFFF59E0B : 0x33FFFFFF));
        b.setBackground(d);
        b.setTextColor(Color.WHITE);
    }

    private void styleTimeChip(Button b, boolean focused, boolean selected) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(20));
        if (focused) {
            d.setColor(0xFFF59E0B);
            d.setStroke(dp(2), Color.WHITE);
            b.setTextColor(0xFF0B1120);
        } else if (selected) {
            d.setColor(0x33F59E0B);
            d.setStroke(dp(2), 0xFFF59E0B);
            b.setTextColor(0xFFFBBF24);
        } else {
            d.setColor(0xFF1E293B);
            d.setStroke(dp(1), 0x33FFFFFF);
            b.setTextColor(Color.WHITE);
        }
        b.setBackground(d);
    }

    private void styleAppTile(View tile, boolean focused, boolean selected) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(14));
        d.setColor(focused ? 0xFF1E3A5F : (selected ? 0x33F59E0B : 0xFF1E293B));
        d.setStroke(dp(focused ? 2 : (selected ? 2 : 1)),
                focused ? Color.WHITE : (selected ? 0xFFF59E0B : 0x22FFFFFF));
        tile.setBackground(d);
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
        d.setColor(focused ? 0xFF334155 : 0xFF1E293B);
        d.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : 0x33FFFFFF);
        b.setBackground(d);
        b.setTextColor(Color.WHITE);
    }

    private void stylePrimary(Button b, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(12));
        d.setColor(focused ? 0xFFFCD34D : 0xFFF59E0B);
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
        final Drawable icon;

        AppItem(String pkg, String label, Drawable icon) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
        }
    }
}
