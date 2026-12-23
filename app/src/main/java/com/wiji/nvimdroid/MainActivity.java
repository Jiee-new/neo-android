package com.wiji.nvimdroid;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Environment;
import android.system.Os;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** Standalone Neovim + LazyVim (Android) terminal app with in-app keybar and keyboard. */
public class MainActivity extends Activity
        implements TerminalSessionClient, TerminalViewClient {

    private static final String TAG = "NeoAndroid";
    private static final String ASSET_VERSION = "v6";

    private TerminalView mTerminalView;
    private TerminalSession mSession;
    private TextView mStatus;
    private LinearLayout mKeyboard;
    private HorizontalScrollView mKeyBarScroll;
    private boolean mKeyboardVisible;

    // One-shot modifiers from keybar / in-app keyboard
    private boolean mCtrlArmed;
    private boolean mAltArmed;
    private boolean mShiftOn;
    private boolean mSymbols;

    private int mFontPx;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.rgb(18, 18, 18));

        float density = getResources().getDisplayMetrics().density;
        mFontPx = Math.round(12 * density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);

        mStatus = new TextView(this);
        mStatus.setText("  Neo Android · preparing Neovim…");
        mStatus.setTextColor(Color.rgb(160, 160, 160));
        mStatus.setTextSize(11);
        mStatus.setBackgroundColor(Color.rgb(14, 14, 14));
        mStatus.setPadding(0, Math.round(3 * density), 0, Math.round(3 * density));
        root.addView(mStatus, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mTerminalView = new TerminalView(this, null);
        mTerminalView.setTerminalViewClient(this);
        mTerminalView.setTextSize(mFontPx);
        mTerminalView.setTypeface(Typeface.MONOSPACE);
        mTerminalView.setBackgroundColor(Color.BLACK);
        mTerminalView.setKeepScreenOn(true);
        root.addView(mTerminalView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Quick-action shortcuts (SAVE, WQ, UNDO, ...)
        root.addView(buildActionBar(density), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Keybar (always visible)
        mKeyBarScroll = buildKeyBar(density);
        root.addView(mKeyBarScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // In-app keyboard (toggled)
        mKeyboard = buildKeyboard(density);
        mKeyboard.setVisibility(View.GONE);
        root.addView(mKeyboard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new Thread(this::startNeovim, "neo-android-init").start();
    }

    // ---------------------------------------------------------------- runtime setup

    private void startNeovim() {
        try {
            ensureRuntime();
            refreshConfig();
            runOnUiThread(this::launchSession);
        } catch (Exception e) {
            Log.e(TAG, "init failed", e);
            runOnUiThread(() -> {
                mStatus.setText("  Init failed: " + e.getMessage());
                Toast.makeText(this, "Init failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            });
        }
    }

    private void ensureRuntime() throws IOException {
        File marker = new File(getFilesDir(), ".ready-" + ASSET_VERSION);
        if (marker.exists()) return;

        final File usr = new File(getFilesDir(), "usr");
        copyAssetDir("usr", usr);

        for (String exe : new String[] {
                "usr/bin/nvim", "usr/libexec/nvim/nvim", "usr/libexec/nvim/ex",
                "usr/libexec/nvim/view", "usr/libexec/nvim/vimdiff", "usr/libexec/nvim/vimtutor"
        }) {
            File f = new File(getFilesDir(), exe);
            if (f.exists() && !f.setExecutable(true)) Log.w(TAG, "chmod failed: " + exe);
        }

        refreshSymlinks(usr);

        new File(getFilesDir(), "home").mkdirs();
        new File(getFilesDir(), "tmp").mkdirs();
        new File(getFilesDir(), "home/.config").mkdirs();
        new File(getFilesDir(), "home/.local/share").mkdirs();
        marker.createNewFile();
    }

    private void refreshConfig() throws Exception {
        File root = getFilesDir();
        copyAssetDir("nvim", new File(new File(root, "home/.config"), "nvim"));
        File lazyRoot = new File(root, "usr/share/nvimdroid/lazyvim/plugins/lazy.nvim");
        copyAssetDir("lazyvim", new File(root, "usr/share/nvimdroid/lazyvim"));
        // lazy.nvim's lua/*.lua files are loaded as lazy.* modules; LazyVim's as lazyvim.*
        File modDir = new File(lazyRoot, "lua/lazy");
        if (!modDir.exists()) Os.symlink(".", modDir.getAbsolutePath());
        File lvDir = new File(root, "usr/share/nvimdroid/lazyvim/plugins/LazyVim/lua/lazyvim");
        if (!lvDir.exists()) Os.symlink(".", lvDir.getAbsolutePath());
        refreshSymlinks(new File(root, "usr"));
    }

    /** Recreate symlinks on every launch: nativeLibraryDir changes when APK is updated. */
    private void refreshSymlinks(File usr) {
        try {
            String links = readAsset("symlinks.txt");
            String nativeDir = getApplicationInfo().nativeLibraryDir;
            String libPrefix = usr.getAbsolutePath() + "/lib/";
            for (String line : links.split("\n")) {
                if (line.isEmpty()) continue;
                String[] kv = line.split("\\|", 2);
                if (kv.length != 2) continue;
                File link = new File(usr, kv[0]);
                File parent = link.getParentFile();
                if (parent != null) parent.mkdirs();
                String target = kv[1].replace("@PREFIX@", usr.getAbsolutePath());
                if (target.equals(usr.getAbsolutePath() + "/lib/tree_sitter")) {
                    // directory of parser symlinks -> keep inside app prefix
                } else if (target.startsWith(libPrefix)) {
                    String name = target.substring(libPrefix.length());
                    if (name.contains(".so.")) name = name.substring(0, name.indexOf(".so.")) + ".so";
                    target = nativeDir + "/" + name;
                }
                try {
                    link.delete();
                    Os.symlink(target, link.getAbsolutePath());
                } catch (Exception e) {
                    if (!link.exists()) Log.w(TAG, "symlink " + link + " -> " + target + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "symlinks.txt", e);
        }
    }

    private void copyAssetDir(String prefix, File dest) throws IOException {
        String[] items = getAssets().list(prefix);
        if (items == null) return;
        dest.mkdirs();
        for (String item : items) {
            String path = prefix + "/" + item;
            File out = new File(dest, item);
            String[] children = getAssets().list(path);
            if (children != null && children.length > 0) {
                copyAssetDir(path, out);
            } else {
                try (InputStream in = getAssets().open(path);
                     OutputStream os = new FileOutputStream(out)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                }
            }
        }
    }

    private String readAsset(String path) throws IOException {
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(getAssets().open(path), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            return sb.toString();
        }
    }

    private void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        f.delete();
    }

    private void launchSession() {
        File root = getFilesDir();
        String prefix = new File(root, "usr").getAbsolutePath();
        String home = new File(root, "home").getAbsolutePath();
        String[] env = {
                "TERM=xterm-256color",
                "COLORTERM=truecolor",
                "HOME=" + home,
                "PREFIX=" + prefix,
                "TMPDIR=" + new File(root, "tmp").getAbsolutePath(),
                "XDG_CONFIG_HOME=" + home + "/.config",
                "XDG_DATA_HOME=" + home + "/.local/share",
                "XDG_STATE_HOME=" + home + "/.local/state",
                "XDG_CACHE_HOME=" + home + "/.cache",
                "LANG=en_US.UTF-8",
                "PATH=" + prefix + "/bin:/system/bin:/system/xbin",
                "LD_LIBRARY_PATH=" + getApplicationInfo().nativeLibraryDir + ":" + prefix + "/lib",
                "LD_PRELOAD=" + getApplicationInfo().nativeLibraryDir + "/libluajit-5.1.so",
                "VIMRUNTIME=" + prefix + "/share/nvim/runtime",
                "NO_AT_BRIDGE=1",
        };
        try {
            String nativeDir = getApplicationInfo().nativeLibraryDir;
            String cmd = "export PREFIX='" + prefix + "' LD_LIBRARY_PATH='" + nativeDir + ":" + prefix + "/lib' "
                    + "LD_PRELOAD='" + nativeDir + "/libluajit-5.1.so' "
                    + "VIMRUNTIME='" + prefix + "/share/nvim/runtime" + "'; "
                    + "exec '" + nativeDir + "/libnvim_core.so' \"$@\"";
            mSession = new TerminalSession(
                    "/system/bin/sh",
                    new File(root, "home").getAbsolutePath(),
                    new String[] { "sh", "-c", cmd, "sh", "notes.lua" },
                    env,
                    null,
                    this);
            mTerminalView.attachSession(mSession);
            mTerminalView.requestFocus();
            mStatus.setText("  Neo Android · LazyVim (offline)");
        } catch (Exception e) {
            Log.e(TAG, "launch failed", e);
            mStatus.setText("  Launch failed: " + e.getMessage());
            Toast.makeText(this, "Launch failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ---------------------------------------------------------------- key bar

    private HorizontalScrollView buildActionBar(float d) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setBackgroundColor(Color.rgb(10, 10, 10));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Math.round(4 * d), Math.round(4 * d), Math.round(4 * d), Math.round(4 * d));
        for (String a : new String[] { "SAVE", "WQ", "UNDO", "REDO", "DD", "YY", "P", "EXPL", "FIND", "NEXT", "VSPLIT" }) {
            Button b = new Button(this);
            b.setText(a);
            b.setTextSize(10);
            b.setTextColor(Color.rgb(235, 235, 235));
            b.setBackgroundColor(Color.rgb(42, 42, 48));
            b.setPadding(Math.round(8 * d), Math.round(4 * d), Math.round(8 * d), Math.round(4 * d));
            b.setMinimumHeight(Math.round(30 * d));
            b.setSingleLine(true);
            b.setAllCaps(false);
            b.setOnClickListener(v -> onAction(a));
            bar.addView(b);
        }
        scroll.addView(bar);
        return scroll;
    }

    private void onAction(String a) {
        switch (a) {
            case "SAVE":   macro("w"); break;
            case "WQ":     macro("wq"); break;
            case "VSPLIT": macro("vsplit"); break;
            case "UNDO":   escThen(KeyEvent.KEYCODE_U, 0); break;
            case "REDO":   escThen(KeyEvent.KEYCODE_R, KeyEvent.META_CTRL_ON); break;
            case "DD":
                dispatch(KeyEvent.KEYCODE_ESCAPE, 0);
                dispatch(KeyEvent.KEYCODE_D, 0);
                dispatch(KeyEvent.KEYCODE_D, 0);
                break;
            case "YY":
                dispatch(KeyEvent.KEYCODE_ESCAPE, 0);
                dispatch(KeyEvent.KEYCODE_Y, 0);
                dispatch(KeyEvent.KEYCODE_Y, 0);
                break;
            case "P":      escThen(KeyEvent.KEYCODE_P, 0); break;
            case "EXPL":   leaderThen(KeyEvent.KEYCODE_E); break;
            case "FIND":   leaderThen(KeyEvent.KEYCODE_F); break;
            case "NEXT":   leaderThen(KeyEvent.KEYCODE_N); break;
        }
        mTerminalView.requestFocus();
    }

    /** Escape to normal mode, then run an Ex command (e.g. ESC : w Enter). */
    private void macro(String cmd) {
        dispatch(KeyEvent.KEYCODE_ESCAPE, 0);
        dispatch(KeyEvent.KEYCODE_SEMICOLON, KeyEvent.META_SHIFT_ON); // ':'
        for (char c : cmd.toCharArray()) {
            int[] m = charToKey(c);
            if (m != null) dispatch(m[0], m[1] == 1 ? KeyEvent.META_SHIFT_ON : 0);
        }
        dispatch(KeyEvent.KEYCODE_ENTER, 0);
        mTerminalView.requestFocus();
    }

    private void escThen(int keyCode, int meta) {
        dispatch(KeyEvent.KEYCODE_ESCAPE, 0);
        dispatch(keyCode, meta);
    }

    /** Escape + Space (LazyVim leader) + key. */
    private void leaderThen(int keyCode) {
        dispatch(KeyEvent.KEYCODE_ESCAPE, 0);
        dispatch(KeyEvent.KEYCODE_SPACE, 0);
        dispatch(keyCode, 0);
    }

    private HorizontalScrollView buildKeyBar(float d) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setBackgroundColor(Color.rgb(14, 14, 14));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Math.round(4 * d), Math.round(5 * d), Math.round(4 * d), Math.round(5 * d));

        String[] keys = { "KBD", "ESC", "CTRL", "ALT", "TAB", "↑", "↓", "←", "→", "/", ":", "LEADER", "-", "+" };
        for (String label : keys) {
            Button b = keyButton(label, d, false);
            b.setOnClickListener(v -> onBarKey(label, b));
            bar.addView(b);
        }
        scroll.addView(bar);
        return scroll;
    }

    private void onBarKey(String label, Button b) {
        switch (label) {
            case "ESC":  tapKey(KeyEvent.KEYCODE_ESCAPE); break;
            case "CTRL": mCtrlArmed = !mCtrlArmed; refreshModifiers(); break;
            case "ALT":  mAltArmed = !mAltArmed; refreshModifiers(); break;
            case "TAB":  tapKey(KeyEvent.KEYCODE_TAB); break;
            case "↑":    tapKey(KeyEvent.KEYCODE_DPAD_UP); break;
            case "↓":    tapKey(KeyEvent.KEYCODE_DPAD_DOWN); break;
            case "←":    tapKey(KeyEvent.KEYCODE_DPAD_LEFT); break;
            case "→":    tapKey(KeyEvent.KEYCODE_DPAD_RIGHT); break;
            case "/":    tapKey(KeyEvent.KEYCODE_SLASH); break;
            case ":":    tapChar(':', true); break;
            case "LEADER": tapKey(KeyEvent.KEYCODE_SPACE); break;
            case "-":    mFontPx = Math.max(18, mFontPx - 2); mTerminalView.setTextSize(mFontPx); break;
            case "+":    mFontPx = Math.min(96, mFontPx + 2); mTerminalView.setTextSize(mFontPx); break;
            case "KBD":
                mKeyboardVisible = !mKeyboardVisible;
                mKeyboard.setVisibility(mKeyboardVisible ? View.VISIBLE : View.GONE);
                break;
        }
    }

    private Button keyButton(String label, float d, boolean wide) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(11);
        b.setTextColor(Color.rgb(235, 235, 235));
        b.setBackgroundColor(Color.rgb(34, 34, 34));
        b.setPadding(Math.round(8 * d), Math.round(6 * d), Math.round(8 * d), Math.round(6 * d));
        b.setSingleLine(true);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinimumHeight(Math.round(36 * d));
        b.setAllCaps(false);
        return b;
    }

    private void refreshModifiers() {
        // Modifier visual state is reflected by toast-free background of dedicated buttons via tag
        if (mKeyBarScroll == null) return;
        LinearLayout bar = (LinearLayout) mKeyBarScroll.getChildAt(0);
        for (int i = 0; i < bar.getChildCount(); i++) {
            View v = bar.getChildAt(i);
            if (!(v instanceof Button)) continue;
            String t = ((Button) v).getText().toString();
            if ("CTRL".equals(t)) ((Button) v).setBackgroundColor(mCtrlArmed ? Color.rgb(215, 25, 33) : Color.rgb(34, 34, 34));
            if ("ALT".equals(t)) ((Button) v).setBackgroundColor(mAltArmed ? Color.rgb(215, 25, 33) : Color.rgb(34, 34, 34));
        }
    }

    // ---------------------------------------------------------------- in-app keyboard

    private LinearLayout buildKeyboard(float d) {
        LinearLayout kb = new LinearLayout(this);
        kb.setOrientation(LinearLayout.VERTICAL);
        kb.setBackgroundColor(Color.rgb(20, 20, 20));
        kb.setPadding(0, Math.round(4 * d), 0, Math.round(8 * d));

        String[] row1 = { "q","w","e","r","t","y","u","i","o","p" };
        String[] row2 = { "a","s","d","f","g","h","j","k","l","'" };
        String[] row3 = { "SHIFT","z","x","c","v","b","n","m",",",".","BS" };
        String[] row4 = { "SYM","CTRL","ALT","SPACE","ENTER","ESC" };

        kb.addView(keyRow(row1, d, false));
        kb.addView(keyRow(row2, d, false));
        kb.addView(keyRow(row3, d, false));
        kb.addView(keyRow(row4, d, true));
        return kb;
    }

    private LinearLayout keyRow(String[] keys, float d, boolean bottom) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_HORIZONTAL);
        row.setPadding(Math.round(2 * d), Math.round(2 * d), Math.round(2 * d), Math.round(2 * d));
        for (String k : keys) {
            Button b = keyButton(k, d, bottom);
            b.setOnClickListener(v -> onKeyboardKey(k));
            row.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return row;
    }

    private void onKeyboardKey(String k) {
        switch (k) {
            case "SHIFT": mShiftOn = !mShiftOn; return;
            case "SYM":   mSymbols = !mSymbols; return;
            case "CTRL":  mCtrlArmed = !mCtrlArmed; refreshModifiers(); return;
            case "ALT":   mAltArmed = !mAltArmed; refreshModifiers(); return;
            case "BS":    tapKey(KeyEvent.KEYCODE_DEL); return;
            case "ENTER": tapKey(KeyEvent.KEYCODE_ENTER); return;
            case "ESC":   tapKey(KeyEvent.KEYCODE_ESCAPE); return;
            case "SPACE": tapKey(KeyEvent.KEYCODE_SPACE); return;
        }
        if (mSymbols) {
            char c = symbolChar(k);
            if (c != 0) { tapChar(c, mShiftOn); mShiftOn = false; mSymbols = false; }
            return;
        }
        if (k.length() == 1) {
            char c = k.charAt(0);
            if (mShiftOn) { c = Character.toUpperCase(c); mShiftOn = false; }
            tapChar(c, false);
        }
    }

    private char symbolChar(String k) {
        switch (k) {
            case "q": return '/';  case "w": return ':';  case "e": return '-';
            case "r": return '+';  case "t": return '=';  case "y": return '_';
            case "u": return '(';  case "i": return ')';  case "o": return '#';
            case "p": return '@';
            case "a": return '\\'; case "s": return '"';  case "d": return '\'';
            case "f": return ';';  case "g": return '[';  case "h": return ']';
            case "j": return '{';  case "k": return '}';  case "l": return '*';
            case "z": return '<';  case "x": return '>';  case "c": return '?';
            case "v": return '!';  case "b": return '$';  case "n": return '%';
            case "m": return '&';  case ",": return '^';  case ".": return '~';
            default: return 0;
        }
    }

    private void tapChar(char c, boolean shift) {
        int[] mapping = charToKey(c);
        if (mapping == null) return;
        int keyCode = mapping[0];
        boolean needShift = mapping[1] == 1;
        int meta = (needShift || shift ? KeyEvent.META_SHIFT_ON : 0)
                | (mCtrlArmed ? KeyEvent.META_CTRL_ON : 0)
                | (mAltArmed ? KeyEvent.META_ALT_ON : 0);
        dispatch(keyCode, meta);
        consumeModifiers();
    }

    private void tapKey(int keyCode) {
        int meta = (mCtrlArmed ? KeyEvent.META_CTRL_ON : 0)
                | (mAltArmed ? KeyEvent.META_ALT_ON : 0);
        dispatch(keyCode, meta);
        consumeModifiers();
    }

    private void dispatch(int keyCode, int meta) {
        long now = android.os.SystemClock.uptimeMillis();
        mTerminalView.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta));
        mTerminalView.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta));
        mTerminalView.requestFocus();
    }

    private int[] charToKey(char c) {
        if (c >= 'a' && c <= 'z') return new int[] { KeyEvent.keyCodeFromString("KEYCODE_" + Character.toUpperCase(c)), 0 };
        if (c >= 'A' && c <= 'Z') return new int[] { KeyEvent.keyCodeFromString("KEYCODE_" + c), 1 };
        if (c >= '0' && c <= '9') return new int[] { KeyEvent.KEYCODE_0 + (c - '0'), 0 };
        switch (c) {
            case ' ': return new int[] { KeyEvent.KEYCODE_SPACE, 0 };
            case '/': return new int[] { KeyEvent.KEYCODE_SLASH, 0 };
            case ':': return new int[] { KeyEvent.KEYCODE_SEMICOLON, 1 };
            case ';': return new int[] { KeyEvent.KEYCODE_SEMICOLON, 0 };
            case '-': return new int[] { KeyEvent.KEYCODE_MINUS, 0 };
            case '_': return new int[] { KeyEvent.KEYCODE_MINUS, 1 };
            case '=': return new int[] { KeyEvent.KEYCODE_EQUALS, 0 };
            case '+': return new int[] { KeyEvent.KEYCODE_EQUALS, 1 };
            case '.': return new int[] { KeyEvent.KEYCODE_PERIOD, 0 };
            case ',': return new int[] { KeyEvent.KEYCODE_COMMA, 0 };
            case '\'': return new int[] { KeyEvent.KEYCODE_APOSTROPHE, 0 };
            case '"': return new int[] { KeyEvent.KEYCODE_APOSTROPHE, 1 };
            case '[': return new int[] { KeyEvent.KEYCODE_LEFT_BRACKET, 0 };
            case ']': return new int[] { KeyEvent.KEYCODE_RIGHT_BRACKET, 0 };
            case '{': return new int[] { KeyEvent.KEYCODE_LEFT_BRACKET, 1 };
            case '}': return new int[] { KeyEvent.KEYCODE_RIGHT_BRACKET, 1 };
            case '\\': return new int[] { KeyEvent.KEYCODE_BACKSLASH, 0 };
            case '|': return new int[] { KeyEvent.KEYCODE_BACKSLASH, 1 };
            case '`': return new int[] { KeyEvent.KEYCODE_GRAVE, 0 };
            case '~': return new int[] { KeyEvent.KEYCODE_GRAVE, 1 };
            case '!': return new int[] { KeyEvent.KEYCODE_1, 1 };
            case '@': return new int[] { KeyEvent.KEYCODE_2, 1 };
            case '#': return new int[] { KeyEvent.KEYCODE_3, 1 };
            case '$': return new int[] { KeyEvent.KEYCODE_4, 1 };
            case '%': return new int[] { KeyEvent.KEYCODE_5, 1 };
            case '^': return new int[] { KeyEvent.KEYCODE_6, 1 };
            case '&': return new int[] { KeyEvent.KEYCODE_7, 1 };
            case '*': return new int[] { KeyEvent.KEYCODE_8, 1 };
            case '(': return new int[] { KeyEvent.KEYCODE_9, 1 };
            case ')': return new int[] { KeyEvent.KEYCODE_0, 1 };
            case '<': return new int[] { KeyEvent.KEYCODE_COMMA, 1 };
            case '>': return new int[] { KeyEvent.KEYCODE_PERIOD, 1 };
            case '?': return new int[] { KeyEvent.KEYCODE_SLASH, 1 };
            default: return null;
        }
    }

    private void consumeModifiers() {
        mCtrlArmed = false;
        mAltArmed = false;
        refreshModifiers();
    }

    // ---------------------------------------------------------------- TerminalViewClient

    @Override public float onScale(float scale) { return scale; }
    @Override public void onSingleTapUp(MotionEvent e) {}
    @Override public boolean shouldBackButtonBeMappedToEscape() { return true; }
    @Override public boolean shouldEnforceCharBasedInput() { return false; }
    @Override public boolean shouldUseCtrlSpaceWorkaround() { return false; }
    @Override public boolean isTerminalViewSelected() { return true; }
    @Override public void copyModeChanged(boolean copyMode) {}
    @Override public boolean onKeyDown(int keyCode, KeyEvent e, TerminalSession session) { return false; }
    @Override public boolean onKeyUp(int keyCode, KeyEvent e) { return false; }
    @Override public boolean onLongPress(MotionEvent event) { return false; }
    @Override public boolean readControlKey() { return mCtrlArmed; }
    @Override public boolean readAltKey() { return mAltArmed; }
    @Override public boolean readShiftKey() { return mShiftOn; }
    @Override public boolean readFnKey() { return false; }
    @Override public boolean onCodePoint(int codePoint, boolean ctrlDown, TerminalSession session) {
        consumeModifiers();
        return false;
    }
    @Override public void onEmulatorSet() {}
    @Override public void logError(String tag, String message) { Log.e(tag, message); }
    @Override public void logWarn(String tag, String message) { Log.w(tag, message); }
    @Override public void logInfo(String tag, String message) { Log.i(tag, message); }
    @Override public void logDebug(String tag, String message) { Log.d(tag, message); }
    @Override public void logVerbose(String tag, String message) { Log.v(tag, message); }
    @Override public void logStackTraceWithMessage(String tag, String message, Exception e) { Log.e(tag, message, e); }
    @Override public void logStackTrace(String tag, Exception e) { Log.e(tag, "", e); }

    // ---------------------------------------------------------------- TerminalSessionClient

    @Override public void onTextChanged(TerminalSession changedSession) { mTerminalView.onScreenUpdated(); }
    @Override public void onTitleChanged(TerminalSession changedSession) {}
    @Override public void onSessionFinished(TerminalSession finishedSession) {
        runOnUiThread(() -> mStatus.setText("  Neovim exited (status " + finishedSession.getExitStatus() + ") · reopen to restart"));
    }
    @Override public void onCopyTextToClipboard(TerminalSession session, String text) {}
    @Override public void onPasteTextFromClipboard(TerminalSession session) {}
    @Override public void onBell(TerminalSession session) {}
    @Override public void onColorsChanged(TerminalSession session) {}
    @Override public void onTerminalCursorStateChange(boolean state) {}
    @Override public Integer getTerminalCursorStyle() { return null; }

    @Override
    protected void onDestroy() {
        if (mSession != null) mSession.finishIfRunning();
        super.onDestroy();
    }
}
