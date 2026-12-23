# HANDOFF — neo-android (2026-12-23)

## Yang sudah jalan
- APK `build/neo-android.apk` (~31 MB, signed debug) **ter-install di HP**
  (`com.wiji.nvimdroid`), Neovim 0.13.0 + LazyVim 16.0.3 core + Tokyonight
  **berhasil jalan offline**. Universal Android API 24+ arm64-v8a; **tested on**
  OPPO CPH2239 (A54 5G), Android 11.
- Terminal emulator: source `termux-app v0.118.3` (`terminal-emulator` +
  `terminal-view`), PTY via `libs/libtermux.so`.
- In-app keyboard QWERTY 10 kolom + SHIFT/SYM/CTRL/ALT/SPACE/ENTER/ESC/BS,
  keybar (`KBD ESC CTRL ALT TAB ↑ ↓ ← → / : LEADER - +`),
  action bar (`SAVE WQ UNDO REDO DD YY P EXPL FIND NEXT VSPLIT`).
- `SAVE` sudah diuji end-to-end: mengetik di keyboard in-app → tap SAVE →
  `ESC : w Enter` → file `files/home/notes.lua` tertulis di disk.
- Startup membuka `notes.lua` (di `files/home/`), tanpa error treesitter.

## Jebakan penting (sudah diatasi — JANGAN diulang)
1. **ColorOS memblokir `exec()` dari `files/` aplikasi** (`EACCES`, log
   `OPLUS_KEVENT_RECORD`). Solusi: Neovim ELF & semua `lib*.so` dikirim sebagai
   native libs APK (`lib/arm64-v8a/libnvim_core.so`, `libluajit-5.1.so`, dst)
   lalu di-exec dari `getApplicationInfo().nativeLibraryDir`. `scripts/prepare-native-libs.sh`
   harus selalu menyertakan `libs/libtermux.so` (pernah terhapus oleh `rm -f *.so`).
2. **`adb install -r` incremental install sering tidak meng-update native libs.**
   Bila ada perubahan di `jniLibs/`, lakukan `adb uninstall com.wiji.nvimdroid`
   lalu `adb install build/neo-android.apk` (atau `pm install -r /data/local/tmp/neo.apk`).
3. **Symlink `nativeLibraryDir` berubah tiap install** → `refreshSymlinks()`
   dipanggil tiap launch, dan `share/nvim/runtime/parser` sengaja tetap menunjuk
   ke `files/usr/lib/tree_sitter` (isi symlink parser → `nativeLibraryDir/libtree-sitter-*.so`).
4. **Jangan copy assets 50 MB / config di UI thread** → ColorOS freeze (S-Bg).
   `ensureRuntime()` + `refreshConfig()` jalan di thread background.
5. **Module mapping Lua:** `lua/lazy.lua` shim memuat
   `usr/share/nvimdroid/lazyvim/plugins/lazy.nvim/lua/init.lua`; symlink
   `lua/lazy -> .` dan `LazyVim/lua/lazyvim -> .` dibuat di `refreshConfig()`.
6. `XDG_CONFIG_HOME` = `files/home/.config` → config di-copy ke
   `files/home/.config/nvim` (bukan `files/config/nvim`).
7. `android:extractNativeLibs="true"` + `zipalign -p` + `zip -0` untuk `lib/`.

## Yang belum selesai / berikutnya
- [x] `:Lazy` dashboard terverifikasi via tombol `LAZY`: **5 plugins loaded**
      (`indent-blankline.nvim`, `lazy.nvim`, `LazyVim`, `tokyonight.nvim`,
      `which-key.nvim`), total ~254 ms, offline. (`require("lazy.view.commands").setup()`
      wajib dipanggil di `init.lua` agar `:Lazy` terdaftar.)
- [ ] Uji shortcut action bar lainnya: `WQ`, `UNDO`, `REDO`, `DD`, `YY`, `P`,
      `EXPL`, `FIND`, `NEXT` (bar bisa di-scroll ke kanan).
- [ ] Uji `which-key`, `indent-blankline`, Ctrl+key dari keybar, SYM layer,
      dan tombol `-`/`+` (font size).
- [x] GUI Settings (`SettingsActivity` + `Prefs.java`): font size, wrap,
      line numbers, colorscheme, **use system keyboard**, show keybar/shortcuts.
      Lua bridge: `files/home/.config/nvim/lua/neo_settings.lua` (dibaca `init.lua`).
- [x] Swipe dari tepi kiri (x < 110dp, hindari zona back gesture sistem
      x < ~60px) → file manager drawer (`HOME` / `SDCARD` / `UP` / `CLOSE`),
      tap file → `:e <path>`.
- [x] Izin `/sdcard` (`READ/WRITE_EXTERNAL_STORAGE` + runtime request +
      `requestLegacyExternalStorage="true"`) sudah aktif & teruji listing SDCARD.
- [x] **Fix keyboard sistem**: `TerminalView.setFocusableInTouchMode(true)` +
      `shouldEnforceCharBasedInput()` = `Prefs.systemKeyboard()` (mengubah
      `EditorInfo.inputType` dari `TYPE_NULL` ke char-based) + `showSoftInput(SHOW_FORCED)`.
      Hacker's Keyboard muncul & input masuk ke Neovim (verified).
- [x] UI modern + ikon: header badge "N" + tombol ◧/⚙, shortcut chip 2×6
      berikon, keycap rounded, switch merah/abu di settings.
- [ ] Uji sisa shortcut (`WQ`, `UNDO`, `REDO`, `DD`, `YY`, `P`, `EXPL`, `FIND`,
      `NEXT`) satu per satu.
- [ ] Simpan file terakhir dibuka (SharedPreferences) & tombol `NEW`/`SAVE AS`.
- [ ] Pertimbangkan `android:requestLegacyExternalStorage="true"` (targetSdk 30).
- [ ] **Commit & push ke GitHub**: remote `origin` =
      `https://github.com/Jiee-new/neo-android.git` (kosong, belum ada token;
      `gh auth status` → not logged in). Setelah auth, `git push -u origin main`.

## Verifikasi cepat
```bash
cd /home/wiji/Projects/nvimdroid
./build.sh
adb uninstall com.wiji.nvimdroid && adb install build/neo-android.apk
adb shell am force-stop com.wiji.nvimdroid
adb shell am start -n com.wiji.nvimdroid/.MainActivity
# bila langsung ke home (ColorOS freeze), ulangi am start sekali
sleep 10; adb exec-out screencap -p > /tmp/opencode/screen.png
adb logcat -b crash -d -t 50
```
