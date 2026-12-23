package com.wiji.nvimdroid;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Shared preferences + Lua config bridge for the GUI settings screen. */
final class Prefs {
    static final String NAME = "neo";

    static final String FONT_SIZE = "font_size";
    static final String SYSTEM_KEYBOARD = "system_keyboard";
    static final String SHOW_KEYBAR = "show_keybar";
    static final String SHOW_ACTIONS = "show_actions";
    static final String THEME = "theme";
    static final String WRAP = "wrap";
    static final String NUMBERS = "numbers";

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static int fontSize(Context c) { return get(c).getInt(FONT_SIZE, 12); }
    static boolean systemKeyboard(Context c) { return get(c).getBoolean(SYSTEM_KEYBOARD, false); }
    static boolean showKeybar(Context c) { return get(c).getBoolean(SHOW_KEYBAR, true); }
    static boolean showActions(Context c) { return get(c).getBoolean(SHOW_ACTIONS, true); }
    static String theme(Context c) { return get(c).getString(THEME, "tokyonight-night"); }
    static boolean wrap(Context c) { return get(c).getBoolean(WRAP, true); }
    static boolean numbers(Context c) { return get(c).getBoolean(NUMBERS, true); }

    /** Write ~/.config/nvim/lua/neo_settings.lua consumed by init.lua on startup. */
    static void writeLuaSettings(Context c) {
        File dir = new File(new File(c.getFilesDir(), "home/.config/nvim"), "lua");
        dir.mkdirs();
        String lua = "return {\n"
                + "  theme = \"" + theme(c).replace("\"", "") + "\",\n"
                + "  wrap = " + wrap(c) + ",\n"
                + "  numbers = " + numbers(c) + ",\n"
                + "}\n";
        try (FileOutputStream out = new FileOutputStream(new File(dir, "neo_settings.lua"))) {
            out.write(lua.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            android.util.Log.e("NeoAndroid", "neo_settings.lua", e);
        }
    }
}
