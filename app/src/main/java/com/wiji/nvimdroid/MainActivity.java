package com.wiji.nvimdroid;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.system.Os;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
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
import java.util.Arrays;
import java.util.Comparator;

/** Standalone Neovim + LazyVim (Android) with GUI settings, file drawer, keybar & in-app keyboard. */
public class MainActivity extends Activity
        implements TerminalSessionClient, TerminalViewClient {

    private static final String TAG = "NeoAndroid";
    private static final String ASSET_VERSION = "v6";

    static final int C_BG = Color.rgb(11, 11, 14);
    static final int C_SURFACE = Color.rgb(28, 28, 34);
    static final int C_KEY = Color.rgb(38, 38, 46);
    static final int C_BORDER = Color.rgb(56, 56, 66);
    static final int C_FG = Color.rgb(238, 238, 242);
    static final int C_MUTE = Color.rgb(145, 145, 158);
    static final int C_ACCENT = Color.rgb(215, 25, 33);

    private TerminalView mTerminalView;
    private TerminalSession mSession;
    private TextView mStatus;
    private LinearLayout mKeyboard;
    private HorizontalScrollView mKeyBarScroll;
    private LinearLayout mActionBar;
    private boolean mKeyboardVisible;

    // File manager drawer (swipe from left edge)
    private View mDim;
    private LinearLayout mDrawer;
    private TextView mDrawerPath;
    private ListView mFileList;
    private File mDrawerDir;
    private ArrayList<String> mEntries;
    private boolean mDrawerOpen;
    private boolean mTrackingSwipe;
    private float mSwipeStartX, mSwipeStartY;

    // One-shot modifiers from keybar / in-app keyboard
    private boolean mCtrlArmed;
    private boolean mAltArmed;
    private boolean mShiftOn;
    private boolean mSymbols;

    private int mFontPx;
    private float mDensity;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.rgb(18, 18, 18));
        mDensity = getResources().getDisplayMetrics().density;
        mFontPx = Math.round(Prefs.fontSize(this) * mDensity);

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        setContentView(frame);

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setBackgroundColor(Color.BLACK);
        frame.addView(main, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        main.addView(buildHeader(mDensity), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mTerminalView = new TerminalView(this, null);
        mTerminalView.setFocusable(true);
        mTerminalView.setFocusableInTouchMode(true);
        mTerminalView.setTerminalViewClient(this);
        mTerminalView.setTextSize(mFontPx);
        mTerminalView.setTypeface(Typeface.MONOSPACE);
        mTerminalView.setBackgroundColor(Color.BLACK);
        mTerminalView.setKeepScreenOn(true);
        main.addView(mTerminalView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        mActionBar = buildActionBar(mDensity);
        main.addView(mActionBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mKeyBarScroll = buildKeyBar(mDensity);
        main.addView(mKeyBarScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mKeyboard = buildKeyboard(mDensity);
        mKeyboard.setVisibility(View.GONE);
        main.addView(mKeyboard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Drawer overlay: dim + left panel
        mDim = new View(this);
        mDim.setBackgroundColor(Color.argb(150, 0, 0, 0));
        mDim.setVisibility(View.GONE);
        mDim.setOnClickListener(v -> closeDrawer());
        frame.addView(mDim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mDrawer = buildDrawer(mDensity);
        mDrawer.setVisibility(View.GONE);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                Math.round(getResources().getDisplayMetrics().widthPixels * 0.86f),
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
        frame.addView(mDrawer, dlp);

        applyPrefs();
        requestStoragePermission();
        new Thread(this::startNeovim, "neo-android-init").start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyPrefs();
    }

    private View buildHeader(float d) {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setBackgroundColor(C_BG);
        h.setPadding(Math.round(10 * d), Math.round(7 * d), Math.round(10 * d), Math.round(7 * d));

        TextView badge = new TextView(this);
        badge.setText("N");
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(15);
        badge.setGravity(Gravity.CENTER);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setBackground(rounded(C_ACCENT, 0, d, 10));
        int sz = Math.round(34 * d);
        h.addView(badge, new LinearLayout.LayoutParams(sz, sz));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Math.round(10 * d), 0, 0, 0);
        TextView title = new TextView(this);
        title.setText("NEO ANDROID");
        title.setTextColor(C_FG);
        title.setTextSize(12);
        title.setLetterSpacing(0.12f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(title);
        mStatus = new TextView(this);
        mStatus.setText("preparing Neovim…");
        mStatus.setTextColor(C_MUTE);
        mStatus.setTextSize(10);
        mStatus.setOnClickListener(v -> openSettings());
        texts.addView(mStatus);
        h.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        h.addView(iconButton("◧", d, v -> openDrawer()));
        h.addView(iconButton("⚙", d, v -> openSettings()),
                new LinearLayout.LayoutParams(Math.round(34 * d), Math.round(34 * d)));
        return h;
    }

    private TextView iconButton(String icon, float d, View.OnClickListener cb) {
        TextView t = new TextView(this);
        t.setText(icon);
        t.setTextColor(C_FG);
        t.setTextSize(16);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rounded(C_SURFACE, C_BORDER, d, 10));
        int sz = Math.round(34 * d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        lp.leftMargin = Math.round(6 * d);
        t.setLayoutParams(lp);
        t.setOnClickListener(cb);
        return t;
    }

    static GradientDrawable rounded(int fill, int stroke, float d, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(radiusDp * d);
        if (stroke != 0) g.setStroke(Math.max(1, Math.round(d)), stroke);
        return g;
    }

    private void openSettings() {
        closeDrawer();
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private void applyPrefs() {
        mFontPx = Math.round(Prefs.fontSize(this) * mDensity);
        mTerminalView.setTextSize(mFontPx);
        mActionBar.setVisibility(Prefs.showActions(this) ? View.VISIBLE : View.GONE);
        mKeyBarScroll.setVisibility(Prefs.showKeybar(this) ? View.VISIBLE : View.GONE);
        Prefs.writeLuaSettings(this);

        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (Prefs.systemKeyboard(this)) {
            mKeyboardVisible = false;
            mKeyboard.setVisibility(View.GONE);
            mTerminalView.requestFocus();
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            imm.showSoftInput(mTerminalView, InputMethodManager.SHOW_FORCED);
        } else {
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            imm.hideSoftInputFromWindow(mTerminalView.getWindowToken(), 0);
        }
    }

    private void requestStoragePermission() {
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, 42);
        }
    }

    // ---------------------------------------------------------------- swipe from left -> file drawer

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        float x = ev.getX(), y = ev.getY();
        float edge = 110 * mDensity, thresh = 70 * mDensity;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!mDrawerOpen && x < edge) {
                    mTrackingSwipe = true;
                    mSwipeStartX = x;
                    mSwipeStartY = y;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (mTrackingSwipe && x - mSwipeStartX > thresh
                        && Math.abs(y - mSwipeStartY) < 140 * mDensity) {
                    mTrackingSwipe = false;
                    openDrawer();
                    return true;
                }
                if (mDrawerOpen && x > mDrawer.getWidth() && mSwipeStartX - x > thresh) {
                    closeDrawer();
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mTrackingSwipe = false;
                break;
        }
        return super.dispatchTouchEvent(ev);
    }

    private LinearLayout buildDrawer(float d) {
        LinearLayout drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setBackgroundColor(Color.rgb(18, 18, 22));
        drawer.setPadding(Math.round(12 * d), Math.round(12 * d), Math.round(12 * d), Math.round(12 * d));

        TextView head = new TextView(this);
        head.setText("FILES  ·  swipe left or tap × to close");
        head.setTextColor(Color.rgb(160, 160, 160));
        head.setTextSize(11);
        head.setPadding(Math.round(4 * d), Math.round(4 * d), 0, Math.round(8 * d));
        drawer.addView(head);

        mDrawerPath = new TextView(this);
        mDrawerPath.setTextColor(Color.rgb(235, 235, 235));
        mDrawerPath.setTextSize(13);
        mDrawerPath.setPadding(Math.round(4 * d), Math.round(4 * d), 0, Math.round(8 * d));
        drawer.addView(mDrawerPath);

        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setPadding(0, 0, 0, Math.round(8 * d));
        tools.addView(drawerButton("× CLOSE", d, v -> closeDrawer()),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tools.addView(drawerButton("↑ UP", d, v -> navigateDrawer(
                mDrawerDir.getParentFile() != null ? mDrawerDir.getParentFile() : mDrawerDir)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tools.addView(drawerButton("HOME", d, v -> navigateDrawer(new File(getFilesDir(), "home"))),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tools.addView(drawerButton("SDCARD", d, v -> navigateDrawer(
                new File("/storage/emulated/0"))),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        drawer.addView(tools, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mFileList = new ListView(this);
        mFileList.setBackgroundColor(Color.rgb(22, 22, 26));
        mFileList.setDividerHeight(1);
        mFileList.setOnItemClickListener((parent, view, pos, id) -> {
            String entry = mEntries.get(pos);
            if ("..".equals(entry)) {
                if (mDrawerDir.getParentFile() != null) navigateDrawer(mDrawerDir.getParentFile());
                return;
            }
            File f = new File(mDrawerDir, entry);
            if (f.isDirectory()) navigateDrawer(f);
            else {
                closeDrawer();
                openInNeovim(f);
            }
        });
        drawer.addView(mFileList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return drawer;
    }

    private TextView drawerButton(String label, float d, View.OnClickListener cb) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(10);
        b.setTextColor(C_FG);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(C_KEY, C_BORDER, d, 8));
        b.setPadding(Math.round(2 * d), Math.round(8 * d), Math.round(2 * d), Math.round(8 * d));
        b.setSingleLine(true);
        b.setOnClickListener(cb);
        return b;
    }

    private void openDrawer() {
        mDrawerOpen = true;
        File start = new File(getFilesDir(), "home");
        if (start.exists()) navigateDrawer(start);
        mDrawer.setVisibility(View.VISIBLE);
        mDim.setVisibility(View.VISIBLE);
    }

    private void closeDrawer() {
        mDrawerOpen = false;
        mDrawer.setVisibility(View.GONE);
        mDim.setVisibility(View.GONE);
    }

    private void navigateDrawer(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        mDrawerDir = dir;
        mDrawerPath.setText(dir.getAbsolutePath());
        mEntries = new ArrayList<>();
        if (dir.getParentFile() != null) mEntries.add("..");
        File[] kids = dir.listFiles();
        if (kids != null) {
            Arrays.sort(kids, Comparator.comparingInt((File f) -> f.isDirectory() ? 0 : 1)
                    .thenComparing(f -> f.getName().toLowerCase()));
            for (File f : kids) {
                if (f.getName().startsWith(".") && !dir.getAbsolutePath().contains("/.config")) continue;
                mEntries.add(f.getName() + (f.isDirectory() ? "/" : ""));
            }
        }
        mFileList.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, mEntries));
    }

    private void openInNeovim(File f) {
        String path = f.getAbsolutePath().replace(" ", "\\ ");
        macro("e " + path);
        Toast.makeText(this, "Opening " + f.getName(), Toast.LENGTH_SHORT).show();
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
        Prefs.writeLuaSettings(this);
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

    private void launchSession() {
        File root = getFilesDir();
        String prefix = new File(root, "usr").getAbsolutePath();
        String nativeDir = getApplicationInfo().nativeLibraryDir;
        String[] env = {
                "TERM=xterm-256color",
                "COLORTERM=truecolor",
                "HOME=" + new File(root, "home").getAbsolutePath(),
                "PREFIX=" + prefix,
                "TMPDIR=" + new File(root, "tmp").getAbsolutePath(),
                "XDG_CONFIG_HOME=" + new File(root, "home/.config").getAbsolutePath(),
                "XDG_DATA_HOME=" + new File(root, "home/.local/share").getAbsolutePath(),
                "XDG_STATE_HOME=" + new File(root, "home/.local/state").getAbsolutePath(),
                "XDG_CACHE_HOME=" + new File(root, "home/.cache").getAbsolutePath(),
                "LANG=en_US.UTF-8",
                "PATH=" + prefix + "/bin:/system/bin:/system/xbin",
                "LD_LIBRARY_PATH=" + nativeDir + ":" + prefix + "/lib",
                "LD_PRELOAD=" + nativeDir + "/libluajit-5.1.so",
                "VIMRUNTIME=" + prefix + "/share/nvim/runtime",
                "NO_AT_BRIDGE=1",
        };
        try {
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
            mStatus.setText("LazyVim · offline · tap for settings");
        } catch (Exception e) {
            Log.e(TAG, "launch failed", e);
            mStatus.setText("  Launch failed: " + e.getMessage());
            Toast.makeText(this, "Launch failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ---------------------------------------------------------------- shortcut grid (2 rows x 6)

    private LinearLayout buildActionBar(float d) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(C_BG);
        String[][] rows = {
                { "⤓|SAVE", "✕|WQ", "↶|UNDO", "↷|REDO", "⌫|DD", "❐|YY" },
                { "➤|P", "▤|EXPL", "⌕|FIND", "»|NEXT", "✦|LAZY", "⚙|SETT" }
        };
        for (String[] row : rows) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setPadding(Math.round(6 * d), Math.round(3 * d), Math.round(6 * d), Math.round(3 * d));
            for (String spec : row) {
                String[] kv = spec.split("\\|");
                View chip = actionChip(kv[0], kv[1], d, v -> onAction(kv[1]));
                r.addView(chip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            bar.addView(r, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return bar;
    }

    private View actionChip(String icon, String label, float d, View.OnClickListener cb) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setBackground(rounded(C_SURFACE, C_BORDER, d, 10));
        c.setPadding(Math.round(2 * d), Math.round(5 * d), Math.round(2 * d), Math.round(5 * d));
        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextColor(C_ACCENT);
        ic.setTextSize(14);
        ic.setGravity(Gravity.CENTER);
        c.addView(ic);
        TextView lb = new TextView(this);
        lb.setText(label);
        lb.setTextColor(C_FG);
        lb.setTextSize(9);
        lb.setLetterSpacing(0.06f);
        lb.setGravity(Gravity.CENTER);
        c.addView(lb);
        c.setOnClickListener(cb);
        return c;
    }

    private void onAction(String a) {
        if ("SETT".equals(a)) { openSettings(); return; }
        switch (a) {
            case "SAVE":   macro("w"); break;
            case "WQ":     macro("wq"); break;
            case "LAZY":   macro("Lazy"); break;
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

    // ---------------------------------------------------------------- keybar

    private HorizontalScrollView buildKeyBar(float d) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setBackgroundColor(C_BG);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Math.round(8 * d), Math.round(5 * d), Math.round(8 * d), Math.round(5 * d));
        String[][] keys = {
                { "⌨", "KBD" }, { "⎋", "ESC" }, { "^", "CTRL" }, { "⌥", "ALT" },
                { "⇥", "TAB" }, { "↑", "↑" }, { "↓", "↓" }, { "←", "←" }, { "→", "→" },
                { "/", "/" }, { ":", ":" }, { "•", "LEADER" }, { "−", "-" }, { "+", "+" }
        };
        for (String[] k : keys) {
            TextView b = keyCap(k[0], d, false);
            b.setOnClickListener(v -> onBarKey(k[1]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Math.round(4 * d);
            bar.addView(b, lp);
        }
        scroll.addView(bar);
        return scroll;
    }

    private void onBarKey(String label) {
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
            case "-":    setFontSize(Prefs.fontSize(this) - 1); break;
            case "+":    setFontSize(Prefs.fontSize(this) + 1); break;
            case "KBD":
                if (Prefs.systemKeyboard(this)) {
                    Toast.makeText(this, "Using system keyboard · change in settings", Toast.LENGTH_SHORT).show();
                    return;
                }
                mKeyboardVisible = !mKeyboardVisible;
                mKeyboard.setVisibility(mKeyboardVisible ? View.VISIBLE : View.GONE);
                break;
        }
    }

    private void setFontSize(int sp) {
        sp = Math.max(8, Math.min(24, sp));
        Prefs.get(this).edit().putInt(Prefs.FONT_SIZE, sp).apply();
        applyPrefs();
    }

    private TextView keyCap(String label, float d, boolean wide) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(wide ? 13 : 12);
        b.setTextColor(C_FG);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(C_KEY, C_BORDER, d, 9));
        b.setPadding(Math.round((wide ? 8 : 10) * d), Math.round(9 * d),
                Math.round((wide ? 8 : 10) * d), Math.round(9 * d));
        b.setMinWidth(Math.round((wide ? 30 : 34) * d));
        b.setSingleLine(true);
        return b;
    }

    private void refreshModifiers() {
        if (mKeyBarScroll == null) return;
        LinearLayout bar = (LinearLayout) mKeyBarScroll.getChildAt(0);
        for (int i = 0; i < bar.getChildCount(); i++) {
            View v = bar.getChildAt(i);
            if (!(v instanceof TextView)) continue;
            String t = ((TextView) v).getText().toString();
            if ("^".equals(t)) v.setBackground(rounded(mCtrlArmed ? C_ACCENT : C_KEY, C_BORDER, mDensity, 9));
            if ("⌥".equals(t)) v.setBackground(rounded(mAltArmed ? C_ACCENT : C_KEY, C_BORDER, mDensity, 9));
        }
    }

    // ---------------------------------------------------------------- in-app keyboard

    private LinearLayout buildKeyboard(float d) {
        LinearLayout kb = new LinearLayout(this);
        kb.setOrientation(LinearLayout.VERTICAL);
        kb.setBackgroundColor(C_BG);
        kb.setPadding(Math.round(4 * d), Math.round(4 * d), Math.round(4 * d), Math.round(10 * d));

        kb.addView(keyRow(new String[] { "q","w","e","r","t","y","u","i","o","p" }, d));
        kb.addView(keyRow(new String[] { "a","s","d","f","g","h","j","k","l","'" }, d));
        kb.addView(keyRow(new String[] { "SHIFT","z","x","c","v","b","n","m",",",".","BS" }, d));
        kb.addView(keyRow(new String[] { "SYM","CTRL","ALT","SPACE","ENTER","ESC" }, d));
        return kb;
    }

    private LinearLayout keyRow(String[] keys, float d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_HORIZONTAL);
        row.setPadding(Math.round(2 * d), Math.round(3 * d), Math.round(2 * d), Math.round(3 * d));
        for (String k : keys) {
            TextView b = keyCap(k, d, k.length() > 1);
            b.setOnClickListener(v -> onKeyboardKey(k));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = Math.round(2 * d);
            lp.rightMargin = Math.round(2 * d);
            row.addView(b, lp);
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
        int meta = (mapping[1] == 1 || shift ? KeyEvent.META_SHIFT_ON : 0)
                | (mCtrlArmed ? KeyEvent.META_CTRL_ON : 0)
                | (mAltArmed ? KeyEvent.META_ALT_ON : 0);
        dispatch(mapping[0], meta);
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
    @Override public void onSingleTapUp(MotionEvent e) {
        if (Prefs.systemKeyboard(this)) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            mTerminalView.requestFocus();
            imm.showSoftInput(mTerminalView, InputMethodManager.SHOW_FORCED);
        }
    }
    @Override public boolean shouldBackButtonBeMappedToEscape() { return true; }
    @Override public boolean shouldEnforceCharBasedInput() { return Prefs.systemKeyboard(this); }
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
