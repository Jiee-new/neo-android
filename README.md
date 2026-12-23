# Neo Android (`com.wiji.nvimdroid`)

Standalone Neovim + LazyVim (minimal, offline, Android-tuned) APK with in-app
keybar, full QWERTY/Vim keyboard, and one-tap macros (`SAVE`, `WQ`, `UNDO`, …).

## Status
- Target device: OPPO CPH2239, Android 11 (API 30), arm64-v8a, 720x1600.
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
ColorOS blocks `exec()` of files inside app-private `files/` (`EACCES`,
`OPLUS_KEVENT_RECORD`). Therefore `libnvim_core.so` (Neovim ELF) and all
`lib*.so` dependencies are shipped as APK native libraries and executed from
`getApplicationInfo().nativeLibraryDir`. Runtime data (`share/nvim/runtime`,
config, LazyVim plugins) stays in `files/usr/`. `libtermux.so` provides the
`forkpty` JNI (`com.termux.terminal.JNI`) extracted from Termux 0.118.3.

## Layout
- `app/src/main/java/com/wiji/nvimdroid/MainActivity.java` — UI, extraction, env,
  keybar, action macros, in-app keyboard.
- `app/src/main/java/com/termux/{terminal,view}` — Termux terminal emulator
  (Apache-2.0, from termux-app v0.118.3), `com.termux.view.R` patched to ours.
- `app/src/main/assets/nvim` — Android-tuned LazyVim config (`init.lua`,
  `lua/config/{options,keymaps,autocmds}.lua`, `lua/lazy.lua` shim).
- `libs/libtermux.so` — PTY JNI helper (Apache-2.0).
- `HANDOFF.md` — detailed debugging notes / next steps.
