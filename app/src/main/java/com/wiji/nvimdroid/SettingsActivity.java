package com.wiji.nvimdroid;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** GUI settings for Neo Android (persisted to SharedPreferences + neo_settings.lua). */
public class SettingsActivity extends Activity {

    private static final int BG = MainActivity.C_BG;
    private static final int FG = MainActivity.C_FG;
    private static final int MUTE = MainActivity.C_MUTE;
    private static final int ACCENT = MainActivity.C_ACCENT;
    private static final int CARD = MainActivity.C_SURFACE;

    private SharedPreferences.Editor mEdit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        mEdit = Prefs.get(this).edit();

        float d = getResources().getDisplayMetrics().density;
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Math.round(20 * d), Math.round(20 * d), Math.round(20 * d), Math.round(32 * d));
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        title(root, "settings", "Neo Android · LazyVim", d);
        section(root, "TERMINAL", d);

        int px = Math.round(16 * d);
        final TextView fontLabel = label(root, "font size", Prefs.fontSize(this) + " sp", d);
        SeekBar font = new SeekBar(this);
        font.setMin(8);
        font.setMax(24);
        font.setProgress(Prefs.fontSize(this));
        font.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean fromUser) {
                int size = Math.max(8, v);
                fontLabel.setText("font size · " + size + " sp");
                mEdit.putInt(Prefs.FONT_SIZE, size).apply();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(font, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        toggle(root, "line wrap", Prefs.wrap(this), d, (v, on) -> mEdit.putBoolean(Prefs.WRAP, on).apply());
        toggle(root, "line numbers", Prefs.numbers(this), d, (v, on) -> mEdit.putBoolean(Prefs.NUMBERS, on).apply());

        section(root, "KEYBOARD", d);
        toggle(root, "use system keyboard", Prefs.systemKeyboard(this), d,
                (v, on) -> mEdit.putBoolean(Prefs.SYSTEM_KEYBOARD, on).apply());
        toggle(root, "show keybar", Prefs.showKeybar(this), d,
                (v, on) -> mEdit.putBoolean(Prefs.SHOW_KEYBAR, on).apply());
        toggle(root, "show shortcuts", Prefs.showActions(this), d,
                (v, on) -> mEdit.putBoolean(Prefs.SHOW_ACTIONS, on).apply());

        section(root, "COLORSCHEME", d);
        String cur = Prefs.theme(this);
        for (String[] t : new String[][] {
                { "tokyonight-night", "Tokyonight Night" },
                { "tokyonight-storm", "Tokyonight Storm" },
                { "tokyonight-day", "Tokyonight Day" },
                { "habamax", "Habamax (built-in)" }
        }) {
            Button b = button(t[1], cur.equals(t[0]) ? ACCENT : CARD, d);
            b.setOnClickListener(v -> {
                mEdit.putString(Prefs.THEME, t[0]).apply();
                Prefs.writeLuaSettings(this);
                for (int i = 0; i < root.getChildCount(); i++) {
                    View c = root.getChildAt(i);
                    if (c instanceof Button && c.getTag() instanceof String) {
                        boolean sel = t[0].equals(c.getTag());
                        ((Button) c).setBackground(MainActivity.rounded(
                                sel ? ACCENT : CARD, sel ? ACCENT : MainActivity.C_BORDER, d, 10));
                    }
                }
            });
            b.setTag(t[0]);
            root.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        Button done = button("done  ·  back to Neovim", ACCENT, d);
        done.setOnClickListener(v -> { mEdit.commit(); Prefs.writeLuaSettings(this); finish(); });
        root.addView(done, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    interface ToggleListener { void onToggle(View v, boolean on); }

    private void title(LinearLayout root, String h, String sub, float d) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView badge = new TextView(this);
        badge.setText("⚙");
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(18);
        badge.setGravity(android.view.Gravity.CENTER);
        badge.setBackground(MainActivity.rounded(ACCENT, 0, d, 10));
        int sz = Math.round(42 * d);
        head.addView(badge, new LinearLayout.LayoutParams(sz, sz));
        TextView t = new TextView(this);
        t.setText(h);
        t.setTextColor(FG);
        t.setTextSize(28);
        t.setPadding(Math.round(12 * d), 0, 0, 0);
        head.addView(t);
        root.addView(head);
        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(MUTE);
        s.setTextSize(12);
        s.setPadding(0, 0, 0, Math.round(18 * d));
        root.addView(s);
    }

    private void section(LinearLayout root, String name, float d) {
        TextView t = new TextView(this);
        t.setText("▸  " + name);
        t.setTextColor(MUTE);
        t.setTextSize(11);
        t.setLetterSpacing(0.14f);
        t.setPadding(0, Math.round(20 * d), 0, Math.round(8 * d));
        root.addView(t);
    }

    private TextView label(LinearLayout root, String name, String value, float d) {
        TextView t = new TextView(this);
        t.setText(name + " · " + value);
        t.setTextColor(FG);
        t.setTextSize(14);
        t.setPadding(0, Math.round(6 * d), 0, Math.round(4 * d));
        root.addView(t);
        return t;
    }

    private void toggle(LinearLayout root, String name, boolean initial, float d, ToggleListener cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setBackground(MainActivity.rounded(CARD, MainActivity.C_BORDER, d, 10));
        row.setPadding(Math.round(14 * d), Math.round(10 * d), Math.round(14 * d), Math.round(10 * d));
        TextView t = new TextView(this);
        t.setText(name);
        t.setTextColor(FG);
        t.setTextSize(14);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.rgb(235, 235, 235)));
        sw.setTrackTintList(android.content.res.ColorStateList.valueOf(
                initial ? ACCENT : Color.rgb(80, 80, 88)));
        sw.setOnCheckedChangeListener((b, on) -> {
            sw.setTrackTintList(android.content.res.ColorStateList.valueOf(
                    on ? ACCENT : Color.rgb(80, 80, 88)));
            cb.onToggle(b, on);
        });
        row.addView(sw);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(6 * d);
        root.addView(row, lp);
    }

    private Button button(String text, int bg, float d) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(FG);
        b.setBackground(MainActivity.rounded(bg, bg == ACCENT ? ACCENT : MainActivity.C_BORDER, d, 10));
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setPadding(Math.round(14 * d), Math.round(10 * d), Math.round(14 * d), Math.round(10 * d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(6 * d);
        return b;
    }
}
