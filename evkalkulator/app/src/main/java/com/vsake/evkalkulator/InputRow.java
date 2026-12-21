package com.vsake.evkalkulator;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Wiersz z liczbą: etykieta, wartość z jednostką, rząd szybkich wartości i linia pod spodem. */
public class InputRow extends LinearLayout {
    interface Listener { void onChange(boolean typed); }

    final EditText edit;
    private final TextView unitTv, labelTv;
    private final LinearLayout chipsBox;
    private final View rule;
    private final boolean optional;
    private Listener listener;
    private boolean silent;

    public InputRow(Context c, String label, String unit, boolean optional) {
        super(c);
        this.optional = optional;
        setOrientation(VERTICAL);

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, T.dp(c, 14), 0, 0);
        addView(top, new LayoutParams(-1, -2));

        LinearLayout lab = new LinearLayout(c);
        lab.setOrientation(VERTICAL);
        labelTv = T.text(c, label, 15, T.TXT, T.REG);
        lab.addView(labelTv);
        TextView tag = T.text(c, optional ? "opcjonalnie" : "wymagane", 11.5f, optional ? T.FAINT : T.SUB, T.REG);
        tag.setPadding(0, T.dp(c, 4), 0, 0);
        lab.addView(tag);
        top.addView(lab, new LayoutParams(0, -2, 1));

        edit = new EditText(c);
        edit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        edit.setTextColor(T.TXT);
        edit.setHintTextColor(T.FAINT);
        edit.setTextSize(26);
        edit.setTypeface(T.COND_B);
        edit.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        edit.setBackground(null);
        edit.setPadding(0, 0, 0, 0);
        edit.setMinWidth(T.dp(c, 48));
        edit.setMaxLines(1);
        edit.setHorizontallyScrolling(false);
        edit.setSelectAllOnFocus(true);
        edit.setHint(optional ? "brak" : "");
        edit.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            public void onTextChanged(CharSequence s, int a, int b, int d) {}
            public void afterTextChanged(Editable s) {
                refreshChips();
                if (!silent && listener != null) listener.onChange(true);
            }
        });
        top.addView(edit, new LayoutParams(-2, -2));

        unitTv = T.text(c, unit, 15, T.SUB, T.COND);
        unitTv.setPadding(T.dp(c, 6), T.dp(c, 6), 0, 0);
        top.addView(unitTv);

        top.setOnClickListener(v -> {
            edit.requestFocus();
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT);
        });

        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(OVER_SCROLL_NEVER);
        chipsBox = new LinearLayout(c);
        hs.addView(chipsBox);
        LayoutParams lp = new LayoutParams(-1, -2);
        lp.topMargin = T.dp(c, 12);
        addView(hs, lp);

        rule = new View(c);
        rule.setBackgroundColor(T.LINE);
        LayoutParams rl = new LayoutParams(-1, Math.max(1, T.dp(c, 1)));
        rl.topMargin = T.dp(c, 14);
        addView(rule, rl);
        edit.setOnFocusChangeListener((v, has) -> rule.setBackgroundColor(has ? T.ACCENT : T.LINE));
    }

    void setListener(Listener l) { listener = l; }

    String get() { return edit.getText().toString(); }

    double value() {
        try { return Double.parseDouble(get().trim().replace(',', '.')); } catch (Exception e) { return 0; }
    }

    void set(String s, boolean notify) {
        silent = !notify;
        edit.setText(s);
        silent = false;
    }

    void setUnit(String u) { unitTv.setText(u); }

    void setLabel(String s) { labelTv.setText(s); }

    void setHint(String h) { edit.setHint(h); }

    void setChips(double[] values) {
        Context c = getContext();
        chipsBox.removeAllViews();
        if (optional) chipsBox.addView(chip(c, "brak", -1));
        for (double v : values) chipsBox.addView(chip(c, T.smart(v), v));
        refreshChips();
    }

    private TextView chip(Context c, String label, double v) {
        TextView t = T.text(c, label, 14, T.SUB, T.COND_B);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(T.dp(c, 44));
        t.setPadding(T.dp(c, 12), T.dp(c, 8), T.dp(c, 12), T.dp(c, 8));
        t.setTag(v);
        LayoutParams lp = new LayoutParams(-2, -2);
        lp.rightMargin = T.dp(c, 6);
        t.setLayoutParams(lp);
        t.setOnClickListener(x -> {
            x.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            edit.clearFocus();
            silent = true;
            edit.setText(v < 0 ? "" : T.smart(v));
            silent = false;
            if (listener != null) listener.onChange(false);
        });
        return t;
    }

    private void refreshChips() {
        double cur = value();
        boolean emptyNow = get().trim().isEmpty();
        Context c = getContext();
        for (int i = 0; i < chipsBox.getChildCount(); i++) {
            TextView t = (TextView) chipsBox.getChildAt(i);
            double v = (Double) t.getTag();
            boolean on = v < 0 ? emptyNow : (!emptyNow && Math.abs(v - cur) < 1e-9);
            t.setTextColor(on ? T.ON_ACCENT : T.SUB);
            t.setBackground(T.pressable(c, on ? T.box(c, T.ACCENT, 0) : T.box(c, 0x00000000, T.LINE)));
        }
    }
}
