package com.gathin.parentalcontrol;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Reusable D-pad friendly numeric PIN keypad (4 or 6 digits).
 */
final class PinPadView extends LinearLayout {

    interface Listener {
        void onPinEntered(String pin);
        void onCancel();
    }

    private final int pinLength;
    private final Listener listener;
    private final StringBuilder entered = new StringBuilder();
    private final TextView dotsView;
    private final TextView errorView;
    private Button firstKey;

    PinPadView(Context context, String title, String subtitle, int pinLength, Listener listener) {
        super(context);
        this.pinLength = pinLength;
        this.listener = listener;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);

        int pad = dp(28);
        setPadding(pad, pad, pad, pad);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(0xF00F172A);
        cardBg.setCornerRadius(dp(18));
        cardBg.setStroke(dp(2), 0x5538BDF8);
        setBackground(cardBg);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvTitle.setGravity(Gravity.CENTER);
        addView(tvTitle);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView tvSub = new TextView(context);
            tvSub.setText(subtitle);
            tvSub.setTextColor(0xFF94A3B8);
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tvSub.setGravity(Gravity.CENTER);
            LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(6);
            addView(tvSub, lp);
        }

        dotsView = new TextView(context);
        dotsView.setTextColor(0xFF38BDF8);
        dotsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        dotsView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        dotsView.setGravity(Gravity.CENTER);
        LayoutParams dotLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        dotLp.topMargin = dp(16);
        dotLp.bottomMargin = dp(6);
        addView(dotsView, dotLp);

        errorView = new TextView(context);
        errorView.setTextColor(0xFFF87171);
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        errorView.setGravity(Gravity.CENTER);
        errorView.setVisibility(View.INVISIBLE);
        LayoutParams errLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        errLp.bottomMargin = dp(12);
        addView(errorView, errLp);

        GridLayout grid = new GridLayout(context);
        grid.setColumnCount(3);
        grid.setRowCount(4);

        String[] labels = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "OK"};
        for (int i = 0; i < labels.length; i++) {
            String lbl = labels[i];
            Button btn = makeKey(context, lbl);
            if (i == 0) firstKey = btn;
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = dp(82);
            glp.height = dp(52);
            glp.setMargins(dp(5), dp(5), dp(5), dp(5));
            grid.addView(btn, glp);
        }
        addView(grid);

        Button cancelBtn = makeKey(context, "Back / Cancel");
        LayoutParams clp = new LayoutParams(dp(266), dp(46));
        clp.topMargin = dp(10);
        cancelBtn.setOnClickListener(v -> listener.onCancel());
        addView(cancelBtn, clp);

        updateDots();
    }

    void focusFirstKey() {
        if (firstKey != null) {
            firstKey.post(firstKey::requestFocus);
        }
    }

    void showError(String msg) {
        entered.setLength(0);
        updateDots();
        errorView.setText(msg);
        errorView.setVisibility(View.VISIBLE);
    }

    private Button makeKey(Context context, String label) {
        Button b = new Button(context);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        b.setTextColor(Color.WHITE);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        styleKey(b, false);
        b.setOnFocusChangeListener((v, hasFocus) -> styleKey(b, hasFocus));
        b.setOnClickListener(v -> onKeyClick(label));
        return b;
    }

    private void onKeyClick(String label) {
        errorView.setVisibility(View.INVISIBLE);
        if ("⌫".equals(label)) {
            if (entered.length() > 0) {
                entered.deleteCharAt(entered.length() - 1);
                updateDots();
            }
        } else if ("OK".equals(label)) {
            if (entered.length() == pinLength) {
                listener.onPinEntered(entered.toString());
            } else {
                errorView.setText("Enter " + pinLength + " digits");
                errorView.setVisibility(View.VISIBLE);
            }
        } else if (entered.length() < pinLength) {
            entered.append(label);
            updateDots();
            if (entered.length() == pinLength) {
                listener.onPinEntered(entered.toString());
            }
        }
    }

    private void updateDots() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pinLength; i++) {
            if (i > 0) sb.append("  ");
            sb.append(i < entered.length() ? "●" : "○");
        }
        dotsView.setText(sb.toString());
    }

    private void styleKey(Button b, boolean focused) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(10));
        d.setColor(focused ? 0xFF38BDF8 : 0xFF1E293B);
        d.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : 0x44FFFFFF);
        b.setBackground(d);
        b.setTextColor(focused ? 0xFF0F172A : Color.WHITE);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
