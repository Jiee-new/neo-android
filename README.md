# Neo Android 

Standalone Neovim + LazyVim (minimal, offline, Android-tuned) APK with in-app
keybar, full QWERTY/Vim keyboard, one-tap macros (`SAVE`, `WQ`, `UNDO`, …),
GUI settings, optional system keyboard, and swipe-from-left file manager.

## Device support
- Universal Android: **API 24+ (Android 7.0+)**, **arm64-v8a** (standard 64-bit Android).
- Tested on: OPPO CPH2239 (A54 5G), Android 11 (API 30), 720x1600.
- Neovim 0.13.0 (Termux aarch64 build), LuaJIT 2.1, tree-sitter parsers bundled.
- LazyVim 16.0.3 core + `lazy.nvim`, `tokyonight.nvim`, `which-key.nvim`,
  `indent-blankline.nvim` — all offline, no network required.

## Build & install
```bash
./scripts/fetch-runtime.sh       # Termux neovim + deps -> app/src/main/assets/usr
./scripts/fetch-plugins.sh       # offline Lua plugins -> app/src/main/assets/lazyvim
./scripts/prepare-native-libs.sh # .so + nvim ELF -> app/src/main/jniLibs/arm64-v8a
./build.sh                       # aapt2 + javac + d8 + apksigner -> build/neo-android.apk
adb install -r build/neo-android.apk
```
Requires Android SDK platform 30 + build-tools 35.0.0 at `~/Android/Sdk`.
No Gradle / NDK needed.

## Why nativeLibraryDir?
Some Android skins (e.g. ColorOS) block `exec()` of files inside app-private
`files/` (`EACCES`). Shipping Neovim ELF and its shared libraries as standard
APK native libraries is portable across Android 7+ devices. Therefore `libnvim_core.so` (Neovim ELF) and all
`lib*.so` dependencies are shipped as APK native libraries and executed from
`getApplicationInfo().nativeLibraryDir`. Runtime data (`share/nvim/runtime`,
config, LazyVim plugins) stays in `files/usr/`. `libtermux.so` provides the
`forkpty` JNI (`com.termux.terminal.JNI`) extracted from Termux 0.118.3.

## Layout
- `app/src/main/java/com/wiji/nvimdroid/MainActivity.java` — UI, extraction, env,
  keybar, action macros, in-app keyboard, file drawer.
- `app/src/main/java/com/wiji/nvimdroid/SettingsActivity.java`, `Prefs.java` —
  GUI settings (font size, wrap, numbers, colorscheme, system keyboard toggle,
  keybar/shortcut visibility) persisted to `SharedPreferences` + `neo_settings.lua`.
- Swipe from the left edge opens a file drawer (app home + `/sdcard`) to open
  files directly in Neovim.
- Modern dark UI with icon chips and rounded keycaps.
- `app/src/main/java/com/termux/{terminal,view}` — Termux terminal emulator
  (Apache-2.0, from termux-app v0.118.3), `com.termux.view.R` patched to ours.
- `app/src/main/assets/nvim` — Android-tuned LazyVim config (`init.lua`,
  `lua/config/{options,keymaps,autocmds}.lua`, `lua/lazy.lua` shim).
- `libs/libtermux.so` — PTY JNI helper (Apache-2.0).
- `HANDOFF.md` — detailed debugging notes / next steps.
