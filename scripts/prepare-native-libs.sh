#!/usr/bin/env bash
# Copy all shared libraries from assets/usr/lib into jniLibs/arm64-v8a with lib*.so names
# so Android extracts them to nativeLibraryDir (executable on ColorOS).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/app/src/main/assets/usr/lib"
DST="$ROOT/app/src/main/jniLibs/arm64-v8a"
mkdir -p "$DST"
rm -f "$DST"/*.so

while IFS= read -r -d '' f; do
  base=$(basename "$f")
  case "$base" in
    lib*.so*) ;;
    *) continue ;;
  esac
  canon="${base%%.so.*}"
  [[ "$canon" == *.so ]] || canon="${canon}.so"
  if [ -e "$DST/$canon" ]; then
    echo "SKIP duplicate: $base -> $canon"
  else
    cp "$f" "$DST/$canon"
    chmod 644 "$DST/$canon"
    echo "$base -> $canon"
  fi
done < <(find "$SRC" -maxdepth 1 -type f -print0 | sort -z)

# Neovim main ELF as a native library (executed from nativeLibraryDir)
cp "$ROOT/app/src/main/assets/usr/libexec/nvim/nvim" "$DST/libnvim_core.so"
chmod 644 "$DST/libnvim_core.so"
echo "nvim -> libnvim_core.so"

# PTY JNI helper extracted from com.termux 0.118.3 (Apache-2.0), JNI symbols com.termux.terminal.JNI
cp "$ROOT/libs/libtermux.so" "$DST/libtermux.so"
chmod 644 "$DST/libtermux.so"
echo "termux PTY JNI -> libtermux.so"
ls -lh "$DST" | tail -5
